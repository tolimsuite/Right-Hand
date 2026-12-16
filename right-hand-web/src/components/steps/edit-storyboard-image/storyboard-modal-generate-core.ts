'use client'

import {type Locale, translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import {EDIT_ASSET_PROMPT_MAX_CHARS} from '@/utils/html-plain'
import {resolveModelPromptCharacterLimit} from '@/utils/model-capability'
import {captureCreationLiveGenScope, matchesCreationLiveGenScope} from '@/hooks/use-creation-live-gen-scope-guard'
import {findStoryboardImageGenTaskInScopes} from '@/hooks/use-creation-store-hydration'
import {buildModalTaskOverlayKey} from '@/hooks/use-modal-task-scope'
import {
    followStoryboardImageGenerateTask,
    runStoryboardImageGenerateTask
} from '@/hooks/use-storyboard-image-generate-task'
import {modalGenSessionScopeFromScopeKey} from '@/utils/modal-gen-session-scope'
import {clearModalImageGenSession, persistModalImageGenSession} from '@/utils/storyboard-image-modal-gen-session'
import {activeStoryboardImageModalGenFollowIds} from '@/utils/storyboard-image-modal-owned-follow'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {formatTaskSseLiveText, formatTaskSseLiveTextWithCounts} from '@/utils/task-sse-progress-text'
import type {EditStoryboardImageModalCtx} from './types'
import {storyboardImageBindingsFromHtml} from '@/utils/storyboard-image-bindings'
import {invalidateUserStoryboardDetailCache} from '@/utils/storyboard-detail-once'
import {buildStoryboardModalGenerateRequest} from './storyboard-modal-generate-request'
import {registerStoryboardImageBindings} from './storyboard-reference-images'

const activeStoryboardImageFollowStoryboardIds = activeStoryboardImageModalGenFollowIds

export function createStoryboardModalGenerateCore(ctx: EditStoryboardImageModalCtx, locale: Locale) {
    const showStoryboardGenerateOverlay = () => {
        const sceneIdx = ctx.currentSceneIndex.get()
        const sid = ctx.currentStoryboardId()
        if (sid != null && ctx.isDialogueGenerationInProgress(sid)) return false

        if (ctx.isModalStoryboardImageUiActive(sid, sceneIdx)) return true

        const creationStore = ctx.store()
        if (
            creationStore.isGeneratingStoryboardImageBatch &&
            sid != null &&
            ctx.isStoryboardPanelImageGenerating(sid) &&
            !findStoryboardImageGenTaskInScopes(creationStore, sid, ctx.route())
        ) {
            return true
        }

        return false
    }

    const showCanvasImageGenMask = () => {
        const sid = ctx.currentStoryboardId()
        if (sid != null && (ctx.isDialogueGenerationInProgress(sid) || ctx.isModalOverlayGenerationInProgress(sid))) {
            return false
        }
        return showStoryboardGenerateOverlay()
    }

    const sceneImageGenMaskText = () => {
        const sid = ctx.currentStoryboardId()
        if (sid != null && ctx.isDialogueGenerationInProgress(sid)) {
            return (
                ctx.upscaleProgressText.get() ||
                translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.generate.core.93784d5a')
            )
        }
        if (sid != null && ctx.isModalOverlayGenerationInProgress(sid)) {
            const session = ctx.readSessionForScene(ctx.currentSceneIndex.get())
            const overlayKind = ctx.resolveCanvasOverlayTaskKind(ctx.getModalImageGenTask(sid), session?.tab)
            return (
                ctx.upscaleProgressText.get() ||
                (overlayKind
                    ? ctx.canvasOverlayDefaultProgressText(overlayKind)
                    : translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.generate.core.74db13ec'))
            )
        }
        return storyboardGenerateOverlayText()
    }

    const showStoryboardGenerateButtonLoading = () => showStoryboardGenerateOverlay()

    const storyboardGenerateOverlayText = () => {
        const sid = ctx.currentStoryboardId()
        const creationStore = ctx.store()
        if (creationStore.isGeneratingStoryboardImageBatch && ctx.isStoryboardPanelImageGenerating(sid)) {
            return formatTaskSseLiveTextWithCounts(
                creationStore.storyboardImageBatchProgress,
                translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.generate.core.42209d06')
            )
        }
        const persisted = sid != null ? findStoryboardImageGenTaskInScopes(creationStore, sid, ctx.route()) : null
        const fromStore = formatTaskSseLiveText(persisted || {}, '')
        if (fromStore) return fromStore
        return formatTaskSseLiveText(
            {message: ctx.storyboardGenerateProgressText.get()},
            ctx.storyboardGenerateProgressText.get() ||
                translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.generate.core.e010c7d7')
        )
    }

    const handleStartGenerate = async () => {
        if (showStoryboardGenerateButtonLoading()) return

        const promptPlain = ctx.storyboardPromptPlainText().trim()
        if (!promptPlain) {
            message.warning(
                translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.generate.core.adfc0f9b')
            )
            return
        }
        const promptMaxLength = resolveModelPromptCharacterLimit(
            ctx.selectedRawModel(),
            promptPlain,
            EDIT_ASSET_PROMPT_MAX_CHARS
        )
        if (promptPlain.length > promptMaxLength) {
            message.warning(
                translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.generate.core.37ea26ad', {
                    p0: promptMaxLength.toLocaleString(locale)
                })
            )
            return
        }
        if (!ctx.currentStoryboardId()) {
            message.warning(
                translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.generate.core.0c691b92')
            )
            return
        }

        const modelCode = String(ctx.selectedModel()?.id || '').trim()
        if (!modelCode) {
            message.warning(
                translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.generate.core.54b28f63')
            )
            return
        }

        const quality = String(ctx.generationSettings.get().quality || '').trim()
        const size = quality ? quality.toUpperCase() : ''
        const aspectRatio = String(ctx.generationSettings.get().aspectRatio || '').trim() || '16:9'
        const count = Math.max(1, Math.min(8, Number(ctx.generationSettings.get().count) || 1))
        const creationStore = ctx.store()
        const agentCode = String(
            creationStore.storyboardStylistGenerateSettings?.agentId || creationStore.storyboardStylistAgent?.id || ''
        ).trim()

        const sceneIdx = ctx.currentSceneIndex.get()
        const beforeCount = (ctx.props().scenes[sceneIdx]?.images || []).length

        const submitBody = buildStoryboardModalGenerateRequest({
            storyboardIds: [ctx.currentStoryboardId()!],
            ...(agentCode ? {agentCode} : {}),
            imagePrompt: promptPlain,
            imageReferences: storyboardImageBindingsFromHtml(ctx.storyboardPrompt.get()),
            modelName: modelCode,
            aspectRatio,
            size: size || undefined,
            count
        })

        await runStoryboardImageGenerateForScene(sceneIdx, {
            submitBody,
            beforeCount,
            progressSubmitText: translateGlobal(
                'components.steps.edit.storyboard.image.storyboard.modal.generate.core.a28f601e'
            )
        })
    }

    async function runStoryboardImageGenerateForScene(
        sceneIdx: number,
        opts: {
            submitBody?: Parameters<typeof runStoryboardImageGenerateTask>[0]['body']
            resumeTaskId?: number
            resumeRecordId?: number | null
            beforeCount?: number
            progressSubmitText?: string
            silentComplete?: boolean
        }
    ) {
        const storyboardId = Number(ctx.props().scenes[sceneIdx]?.storyboardId)
        if (!Number.isFinite(storyboardId) || storyboardId <= 0) return
        if (!opts.submitBody) {
            const session = ctx.readSessionForScene(sceneIdx)
            const task = ctx.getModalImageGenTask(storyboardId)
            if (
                ctx.isDialogueModalTask(task) ||
                ctx.isCanvasOverlayModalTask(task) ||
                session?.tab === 'dialogue' ||
                ctx.isModalOverlaySessionTab(session?.tab)
            ) {
                return
            }
        }

        const taskScope = captureCreationLiveGenScope()
        const taskSessionScope = modalGenSessionScopeFromScopeKey(taskScope.scopeKey)

        const overlayParts = ctx.overlayKeyParts(sceneIdx, -1, 'storyboard-gen')
        ctx.storyboardGenerateTargetKey.set(buildModalTaskOverlayKey(overlayParts))
        ctx.isGeneratingStoryboardImage.set(true)
        if (opts.resumeTaskId) {
            const persisted = findStoryboardImageGenTaskInScopes(ctx.store(), storyboardId, ctx.route())
            const batchLive = formatTaskSseLiveTextWithCounts(
                ctx.store().storyboardImageBatchProgress,
                translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.generate.core.42209d06')
            )
            const singleLive = formatTaskSseLiveText(persisted || {}, '')
            ctx.storyboardGenerateProgressText.set(
                singleLive ||
                    (ctx.store().isGeneratingStoryboardImageBatch ? batchLive : '') ||
                    translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.generate.core.e010c7d7')
            )
        } else {
            ctx.storyboardGenerateProgressText.set(
                opts.progressSubmitText ||
                    translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.generate.core.e010c7d7')
            )
        }
        persistModalImageGenSession(storyboardId, sceneIdx, taskScope.scopeKey, {tab: 'generate'}, taskSessionScope)
        ctx.ensureGeneratingPlaceholderImage(sceneIdx)

        const beforeCount = opts.beforeCount
        let keepPendingUi = false

        const onProgress = (p: {successCount?: number; totalCount?: number; stepTitle?: string; message?: string}) => {
            if (!matchesCreationLiveGenScope(taskScope)) return
            const live = String(p.message || p.stepTitle || '').trim()
            if (live) {
                ctx.storyboardGenerateProgressText.set(live)
                const task = findStoryboardImageGenTaskInScopes(ctx.store(), storyboardId, ctx.route())
                if (task?.taskId) {
                    ctx.store().setStoryboardImageGenTask(
                        storyboardId,
                        {
                            taskId: task.taskId,
                            sceneIdx,
                            kind: 'storyboard',
                            message: p.message,
                            stepTitle: p.stepTitle
                        },
                        taskScope.scopeKey
                    )
                }
            } else if (p.successCount != null && p.totalCount != null) {
                ctx.storyboardGenerateProgressText.set(
                    translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.generate.core.02399d2f', {
                        p0: p.successCount ?? '',
                        p1: p.totalCount ?? ''
                    })
                )
            }
        }

        activeStoryboardImageFollowStoryboardIds.add(storyboardId)

        try {
            const projectEpisode = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
            if (!matchesCreationLiveGenScope(taskScope)) {
                ctx.store().clearStoryboardImageGenTask(storyboardId, taskScope.scopeKey)
                clearModalImageGenSession(taskSessionScope)
                return
            }

            let result: Awaited<ReturnType<typeof runStoryboardImageGenerateTask>>

            if (opts.resumeTaskId) {
                result = await followStoryboardImageGenerateTask({
                    taskId: opts.resumeTaskId,
                    storyboardId,
                    recordId: opts.resumeRecordId ?? null,
                    projectEpisode,
                    onProgress
                })
            } else if (opts.submitBody) {
                let body = opts.submitBody
                if (
                    projectEpisode &&
                    body.imageReferences?.some((reference) => !reference.imageId && reference.sourceUrl)
                ) {
                    const isCurrent = () =>
                        matchesCreationLiveGenScope(taskScope) &&
                        ctx.props().open &&
                        ctx.currentStoryboardId() === storyboardId
                    ctx.storyboardGenerateProgressText.set(
                        translateGlobal(
                            'components.steps.edit.storyboard.image.storyboard.modal.generate.core.e93aaee0'
                        )
                    )
                    const imageReferences = await registerStoryboardImageBindings(
                        projectEpisode,
                        body.imageReferences,
                        isCurrent
                    )
                    if (!isCurrent()) {
                        ctx.clearModalStoryboardImageLoadingUi(storyboardId, sceneIdx)
                        return
                    }
                    body = {...body, imageReferences}
                }
                result = await runStoryboardImageGenerateTask({
                    body,
                    projectEpisode,
                    onSubmitted: ({taskId}) => {
                        invalidateUserStoryboardDetailCache(storyboardId)
                        ctx.store().setStoryboardImageGenTask(
                            storyboardId,
                            {taskId, sceneIdx, kind: 'storyboard'},
                            taskScope.scopeKey
                        )
                        ctx.syncModalImageGenSessionTaskId(
                            storyboardId,
                            sceneIdx,
                            taskId,
                            {tab: 'generate'},
                            taskSessionScope,
                            taskScope.scopeKey
                        )
                        ctx.suspendLateModalImageFollowIfScopeChanged(taskId, taskScope)
                    },
                    onProgress
                })
            } else {
                return
            }

            if (!result.ok && 'deferred' in result && result.deferred) {
                keepPendingUi = true
                return
            }

            if (!matchesCreationLiveGenScope(taskScope)) {
                ctx.store().clearStoryboardImageGenTask(storyboardId, taskScope.scopeKey)
                clearModalImageGenSession(taskSessionScope)
                return
            }
            ctx.clearModalStoryboardImageLoadingUi(storyboardId, sceneIdx)
            if (!result.ok) {
                if (!opts.silentComplete) {
                    message.error(
                        'errorMessage' in result
                            ? result.errorMessage ||
                                  translateGlobal(
                                      'components.steps.edit.storyboard.image.storyboard.modal.generate.core.55d79574'
                                  )
                            : translateGlobal(
                                  'components.steps.edit.storyboard.image.storyboard.modal.generate.core.55d79574'
                              )
                    )
                }
                await ctx.refreshSceneRecordsAfterTask(storyboardId, {})
                return
            }

            await ctx.refreshSceneRecordsAfterTask(storyboardId, result, beforeCount)
            if (!opts.silentComplete && matchesCreationLiveGenScope(taskScope))
                message.success(
                    translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.generate.core.a3bd71bc')
                )
        } catch (e: unknown) {
            if (!matchesCreationLiveGenScope(taskScope)) {
                ctx.store().clearStoryboardImageGenTask(storyboardId, taskScope.scopeKey)
                clearModalImageGenSession(taskSessionScope)
                return
            }
            if (!opts.silentComplete) {
                const err = e as {msg?: string; message?: string}
                message.error(
                    String(
                        err?.msg ||
                            err?.message ||
                            translateGlobal(
                                'components.steps.edit.storyboard.image.storyboard.modal.generate.core.55d79574'
                            )
                    )
                )
            }
            ctx.clearModalStoryboardImageLoadingUi(storyboardId, sceneIdx)
            await ctx.refreshSceneRecordsAfterTask(storyboardId, {})
        } finally {
            activeStoryboardImageFollowStoryboardIds.delete(storyboardId)
            if (!keepPendingUi && !activeStoryboardImageFollowStoryboardIds.size) {
                ctx.isGeneratingStoryboardImage.set(false)
            }
        }
    }

    return {
        handleStartGenerate,
        runStoryboardImageGenerateForScene,
        sceneImageGenMaskText,
        showCanvasImageGenMask,
        showStoryboardGenerateButtonLoading,
        showStoryboardGenerateOverlay,
        storyboardGenerateOverlayText
    }
}
