'use client'

import {useTranslation} from '@/locales'
import {message} from 'antd'
import {buildModalTaskOverlayKey} from '@/hooks/use-modal-task-scope'
import {isStoryboardVideoTaskOngoing} from '@/hooks/use-storyboard-video-generate-task'
import type {AsyncPromptApplyTicket} from '@/utils/async-prompt-apply-guard'
import {
    userStoryboardGenerateVideoPrompt,
    userStoryboardGenerateVideoPromptGrid,
    userStoryboardGenerateVideoPromptImage
} from '@/utils/business-api'
import {resolveStoryboardGenConfigLlmFields, STORYBOARD_GEN_CONFIG_SCENE_CODES} from '@/utils/project-gen-config'
import {
    awaitStoryboardPromptGenerateTask,
    fetchStoryboardPromptPlainWithRetry,
    resumeStoryboardPromptGenerateTask,
    sanitizeStoryboardPromptModelCode
} from '@/utils/storyboard-prompt-generate-flow'
import {confirmTaskResumeWithBilling} from '@/utils/task-resume-billing'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {isLegacyCancelledTaskMessage} from '@/utils/steps/legacy-zh'
import type {VideoModalCtx, VideoModalPromptFlowsApi, VideoPromptGenTaskKind} from './types'
import type {Mirrored} from './use-mirrored'

export function useVideoModalPromptFlows(ctx: VideoModalCtx): void {
    const translate = useTranslation()

    async function fetchStoryboardImageToVideoPromptAfterGenerate(storyboardId: number): Promise<string> {
        return fetchStoryboardPromptPlainWithRetry(storyboardId, 'videoPromptImage')
    }

    async function fetchStoryboardMultiVideoPromptAfterGenerate(storyboardId: number): Promise<string> {
        return fetchStoryboardPromptPlainWithRetry(storyboardId, 'videoPrompt')
    }

    function resolveVideoPromptModelCode(): string {
        return sanitizeStoryboardPromptModelCode(ctx.store().storyboardVideoGenerateSettings.videoPromptModelCode)
    }

    async function resolveImageVideoPromptSubmitFields() {
        const saveCtx = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
        const manualAgent = ctx.resolveImageVideoPromptAgentCode()
        const manualModel = resolveVideoPromptModelCode()
        const manualPick = Boolean(manualAgent || manualModel)
        return resolveStoryboardGenConfigLlmFields(
            saveCtx?.projectId ?? null,
            STORYBOARD_GEN_CONFIG_SCENE_CODES.videoPromptImage,
            manualPick,
            manualAgent,
            manualModel
        )
    }

    async function resolveGridVideoPromptSubmitFields() {
        const saveCtx = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
        const manualAgent = ctx.resolveGridVideoPromptAgentCode()
        const manualModel = resolveVideoPromptModelCode()
        const manualPick = Boolean(manualAgent || manualModel)
        return resolveStoryboardGenConfigLlmFields(
            saveCtx?.projectId ?? null,
            STORYBOARD_GEN_CONFIG_SCENE_CODES.videoPromptGrid,
            manualPick,
            manualAgent,
            manualModel
        )
    }

    async function resolveMultiVideoPromptSubmitFields() {
        const saveCtx = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
        const manualAgent = ctx.resolveMultiVideoPromptAgentCode()
        const manualModel = resolveVideoPromptModelCode()
        const manualPick = Boolean(manualAgent || manualModel)
        return resolveStoryboardGenConfigLlmFields(
            saveCtx?.projectId ?? null,
            STORYBOARD_GEN_CONFIG_SCENE_CODES.videoPrompt,
            manualPick,
            manualAgent,
            manualModel
        )
    }

    function resolveVideoPromptGenUiRefs(taskKind: VideoPromptGenTaskKind): {
        targetKey: Mirrored<string>
        isGenerating: Mirrored<boolean>
    } {
        if (taskKind === 'multi-video-prompt-gen') {
            return {
                targetKey: ctx.multiParamPromptGenerateTargetKey,
                isGenerating: ctx.isGeneratingMultiParamPrompt
            }
        }
        return {
            targetKey: ctx.videoPromptGenerateTargetKey,
            isGenerating: ctx.isGeneratingVideoPrompt
        }
    }

    async function restoreStoryboardVideoPromptGenerateIfNeeded(sceneIdx: number) {
        const storyboardId = Number(ctx.props().scenes[sceneIdx]?.storyboardId)
        if (!Number.isFinite(storyboardId) || storyboardId <= 0) return
        if (ctx.activeStoryboardPromptFollowStoryboardIds.has(storyboardId)) return

        const persisted = ctx.store().getStoryboardVideoPromptGenTask(storyboardId)
        const taskId = persisted?.taskId ?? null
        if (!taskId) return

        const taskKind: VideoPromptGenTaskKind = persisted?.taskKind ?? 'video-prompt-gen'
        const promptChannel = taskKind === 'multi-video-prompt-gen' ? 'multiParam' : 'imageToVideo'
        const promptApplyTicket = ctx.beginVideoPromptApply(promptChannel, storyboardId)
        const ui = resolveVideoPromptGenUiRefs(taskKind)

        const gen = ++ctx.resumeStoryboardVideoPromptFollowGen.current
        const ongoing = await isStoryboardVideoTaskOngoing(taskId)
        if (gen !== ctx.resumeStoryboardVideoPromptFollowGen.current) return

        if (!ongoing) {
            ctx.store().clearStoryboardVideoPromptGenTask(storyboardId)
            return
        }

        ui.targetKey.set(buildModalTaskOverlayKey(ctx.overlayKeyParts(sceneIdx, taskKind)))
        ui.isGenerating.set(true)
        ctx.activeStoryboardPromptFollowStoryboardIds.add(storyboardId)
        ctx.activeStoryboardPromptFollowTaskIds.add(taskId)
        let keepPendingUi = false

        try {
            let taskOutcome = await awaitStoryboardPromptGenerateTask(taskId)
            if (gen !== ctx.resumeStoryboardVideoPromptFollowGen.current) {
                keepPendingUi = true
                return
            }
            if (taskOutcome.ok === false) {
                keepPendingUi = 'deferred' in taskOutcome && !!taskOutcome.deferred
                return
            }

            if (taskOutcome.ok && 'partial' in taskOutcome && taskOutcome.partial) {
                const partialWarning = taskOutcome.partialWarning
                const shouldResume = await confirmTaskResumeWithBilling(taskId, {
                    title: translate('components.steps.edit.storyboard.video.use.video.modal.prompt.flows.071a7c0d'),
                    content: partialWarning,
                    okText: translate('components.steps.edit.storyboard.video.use.video.modal.prompt.flows.b089f1f0'),
                    cancelText: translate(
                        'components.steps.edit.storyboard.video.use.video.modal.prompt.flows.5fe2f31b'
                    )
                })
                if (shouldResume) {
                    taskOutcome = await resumeStoryboardPromptGenerateTask(taskId, 'video')
                    if (taskOutcome.ok === false && 'deferred' in taskOutcome && taskOutcome.deferred) {
                        keepPendingUi = true
                        return
                    }
                }
            }

            if (taskOutcome.ok !== false && sceneIdx === ctx.currentSceneIndex.get()) {
                const prompt =
                    taskKind === 'multi-video-prompt-gen'
                        ? await fetchStoryboardMultiVideoPromptAfterGenerate(storyboardId)
                        : await fetchStoryboardImageToVideoPromptAfterGenerate(storyboardId)
                if (prompt) {
                    let applied = false
                    if (taskKind === 'multi-video-prompt-gen') {
                        applied = await ctx.applyMultiParamPromptFromApi(prompt, promptApplyTicket)
                    } else {
                        applied = await ctx.applyVideoPromptFromApi(prompt, promptApplyTicket)
                    }
                    if (applied) {
                        await ctx.refreshRecommendedDurationAfterPromptGenerate(storyboardId)
                    }
                }
            }
        } catch {
        } finally {
            ctx.activeStoryboardPromptFollowStoryboardIds.delete(storyboardId)
            ctx.activeStoryboardPromptFollowTaskIds.delete(taskId)
            if (
                !keepPendingUi &&
                ui.targetKey.get() === buildModalTaskOverlayKey(ctx.overlayKeyParts(sceneIdx, taskKind))
            ) {
                ui.targetKey.set('')
            }
            if (!keepPendingUi) {
                ui.isGenerating.set(false)
                ctx.store().clearStoryboardVideoPromptGenTask(storyboardId)
            }
            if (typeof window !== 'undefined') {
                window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
            }
        }
    }

    async function runStoryboardVideoPromptGenerateFlow(opts: {
        sceneIdx: number
        taskKind: VideoPromptGenTaskKind
        loadingMessage: string
        successMessage: string
        isGenerating: Mirrored<boolean>
        targetKey: Mirrored<string>
        submit: (
            saveCtx: {projectId: number; episodeId: number},
            storyboardId: number
        ) => Promise<{
            taskId?: number
        }>
        fetchPromptAfterGenerate: (storyboardId: number) => Promise<string>
        applyPrompt: (plain: string, ticket: AsyncPromptApplyTicket) => Promise<boolean>
    }) {
        if (ctx.isStoryboardVideoPromptGeneratingForScene(opts.sceneIdx)) return

        const storyboardId = ctx.currentStoryboardId()
        if (!storyboardId) {
            message.warning(translate('components.steps.edit.storyboard.video.use.video.modal.prompt.flows.2804f7b2'))
            return
        }
        const promptChannel = opts.taskKind === 'multi-video-prompt-gen' ? 'multiParam' : 'imageToVideo'
        const promptApplyTicket = ctx.beginVideoPromptApply(promptChannel, storyboardId)

        opts.targetKey.set(buildModalTaskOverlayKey(ctx.overlayKeyParts(opts.sceneIdx, opts.taskKind)))
        opts.isGenerating.set(true)
        ctx.activeStoryboardPromptFollowStoryboardIds.add(storyboardId)
        ctx.resumeStoryboardVideoFollowGen.current++
        const hideLoading = message.loading(opts.loadingMessage, 0)
        let followedTaskId: number | null = null
        let keepPendingUi = false

        try {
            const saveCtx = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
            if (!saveCtx) {
                message.warning(
                    translate('components.steps.edit.storyboard.video.use.video.modal.prompt.flows.7465eb32')
                )
                return
            }

            const submitted = await opts.submit(saveCtx, storyboardId)
            const taskId = Number(submitted.taskId)
            if (!Number.isFinite(taskId) || taskId <= 0) {
                message.error(translate('components.steps.edit.storyboard.video.use.video.modal.prompt.flows.d8affc76'))
                return
            }

            followedTaskId = taskId
            ctx.activeStoryboardPromptFollowTaskIds.add(taskId)
            ctx.store().setStoryboardVideoPromptGenTask(storyboardId, {
                taskId,
                sceneIdx: opts.sceneIdx,
                taskKind: opts.taskKind
            })
            if (typeof window !== 'undefined') {
                window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
            }

            let taskOutcome = await awaitStoryboardPromptGenerateTask(taskId)
            if (taskOutcome.ok === false) {
                if ('deferred' in taskOutcome && taskOutcome.deferred) {
                    keepPendingUi = true
                    return
                }
                const errMsg = taskOutcome.errorMessage
                if (isLegacyCancelledTaskMessage(errMsg)) {
                    message.warning(errMsg)
                } else {
                    message.error(errMsg)
                }
                return
            }
            if (taskOutcome.ok && 'partial' in taskOutcome && taskOutcome.partial) {
                const partialWarning = taskOutcome.partialWarning
                message.warning(partialWarning)
                const shouldResume = await confirmTaskResumeWithBilling(taskId, {
                    title: translate('components.steps.edit.storyboard.video.use.video.modal.prompt.flows.071a7c0d'),
                    content: partialWarning,
                    okText: translate('components.steps.edit.storyboard.video.use.video.modal.prompt.flows.b089f1f0'),
                    cancelText: translate(
                        'components.steps.edit.storyboard.video.use.video.modal.prompt.flows.5fe2f31b'
                    )
                })
                if (shouldResume) {
                    taskOutcome = await resumeStoryboardPromptGenerateTask(taskId, 'video')
                    if (taskOutcome.ok === false) {
                        if ('deferred' in taskOutcome && taskOutcome.deferred) {
                            keepPendingUi = true
                            return
                        }
                        message.error(taskOutcome.errorMessage)
                        return
                    }
                    if (taskOutcome.ok && 'partial' in taskOutcome && taskOutcome.partial) {
                        message.warning(taskOutcome.partialWarning)
                    }
                }
            }

            const prompt = await opts.fetchPromptAfterGenerate(storyboardId)
            if (!prompt) {
                message.warning(
                    translate('components.steps.edit.storyboard.video.use.video.modal.prompt.flows.2aea48c9')
                )
                return
            }

            const applied = await opts.applyPrompt(prompt, promptApplyTicket)
            if (!applied) {
                message.warning(
                    translate('components.steps.edit.storyboard.video.use.video.modal.prompt.flows.195dcbc9')
                )
                return
            }
            if (opts.sceneIdx === ctx.currentSceneIndex.get()) {
                await ctx.refreshRecommendedDurationAfterPromptGenerate(storyboardId)
            }
            message.success(opts.successMessage)
        } catch (e: unknown) {
            message.error(ctx.storyboardVideoBizErr(e))
        } finally {
            if (followedTaskId != null) {
                ctx.activeStoryboardPromptFollowTaskIds.delete(followedTaskId)
            }
            ctx.activeStoryboardPromptFollowStoryboardIds.delete(storyboardId)
            ctx.resumeStoryboardVideoFollowGen.current++
            hideLoading()
            if (!keepPendingUi) {
                opts.isGenerating.set(false)
                opts.targetKey.set('')
                ctx.store().clearStoryboardVideoPromptGenTask(storyboardId)
            }
            if (typeof window !== 'undefined') {
                window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
            }
        }
    }

    async function handleImageToVideoGeneratePrompt() {
        const sceneIdx = ctx.currentSceneIndex.get()
        if (ctx.leftActiveTab.get() === 'gridVideo') {
            await runStoryboardVideoPromptGenerateFlow({
                sceneIdx,
                taskKind: 'grid-video-prompt-gen',
                loadingMessage: translate(
                    'components.steps.edit.storyboard.video.use.video.modal.prompt.flows.c227743c'
                ),
                successMessage: translate(
                    'components.steps.edit.storyboard.video.use.video.modal.prompt.flows.3018c7fa'
                ),
                isGenerating: ctx.isGeneratingVideoPrompt,
                targetKey: ctx.videoPromptGenerateTargetKey,
                submit: async (saveCtx, storyboardId) => {
                    const llmFields = await resolveGridVideoPromptSubmitFields()
                    return userStoryboardGenerateVideoPromptGrid({
                        projectId: saveCtx.projectId,
                        episodeId: saveCtx.episodeId,
                        storyboardIds: [storyboardId],
                        ...llmFields
                    })
                },
                fetchPromptAfterGenerate: fetchStoryboardImageToVideoPromptAfterGenerate,
                applyPrompt: ctx.applyVideoPromptFromApi
            })
            return
        }
        await runStoryboardVideoPromptGenerateFlow({
            sceneIdx,
            taskKind: 'video-prompt-gen',
            loadingMessage: translate('components.steps.edit.storyboard.video.use.video.modal.prompt.flows.38bd6204'),
            successMessage: translate('components.steps.edit.storyboard.video.use.video.modal.prompt.flows.2ea4f287'),
            isGenerating: ctx.isGeneratingVideoPrompt,
            targetKey: ctx.videoPromptGenerateTargetKey,
            submit: async (saveCtx, storyboardId) => {
                const llmFields = await resolveImageVideoPromptSubmitFields()
                return userStoryboardGenerateVideoPromptImage({
                    projectId: saveCtx.projectId,
                    episodeId: saveCtx.episodeId,
                    storyboardIds: [storyboardId],
                    ...llmFields
                })
            },
            fetchPromptAfterGenerate: fetchStoryboardImageToVideoPromptAfterGenerate,
            applyPrompt: ctx.applyVideoPromptFromApi
        })
    }

    async function handleMultiParamGeneratePrompt() {
        const sceneIdx = ctx.currentSceneIndex.get()
        await runStoryboardVideoPromptGenerateFlow({
            sceneIdx,
            taskKind: 'multi-video-prompt-gen',
            loadingMessage: translate('components.steps.edit.storyboard.video.use.video.modal.prompt.flows.c8c631b1'),
            successMessage: translate('components.steps.edit.storyboard.video.use.video.modal.prompt.flows.a773490f'),
            isGenerating: ctx.isGeneratingMultiParamPrompt,
            targetKey: ctx.multiParamPromptGenerateTargetKey,
            submit: async (saveCtx, storyboardId) => {
                const llmFields = await resolveMultiVideoPromptSubmitFields()
                return userStoryboardGenerateVideoPrompt({
                    projectId: saveCtx.projectId,
                    episodeId: saveCtx.episodeId,
                    storyboardIds: [storyboardId],
                    ...llmFields
                })
            },
            fetchPromptAfterGenerate: fetchStoryboardMultiVideoPromptAfterGenerate,
            applyPrompt: ctx.applyMultiParamPromptFromApi
        })
    }

    const api: VideoModalPromptFlowsApi = {
        restoreStoryboardVideoPromptGenerateIfNeeded,
        handleImageToVideoGeneratePrompt,
        handleMultiParamGeneratePrompt
    }
    Object.assign(ctx, api)
}
