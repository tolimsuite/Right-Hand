import {translate as translateGlobal} from '@/locales'
import {createTaskStream, type TaskStreamResult} from '@/hooks/use-task-stream'
import {getRouteLikeSnapshot} from '@/hooks/use-route-like'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {userStoryboardGenerateImage} from '@/utils/business-api'
import {resolveProjectGenImageSubmitFields, STORYBOARD_GEN_CONFIG_SCENE_CODES} from '@/utils/project-gen-config'
import {fetchUserTaskDetailOnce, resolveUserTaskTerminalOutcome} from '@/hooks/use-task-sse-follow'
import {resumeStoryboardPromptGenerateTask} from '@/utils/storyboard-prompt-generate-flow'
import {confirmTaskResumeWithBilling} from '@/utils/task-resume-billing'
import {extractChainChildTaskIds, extractChainChildTaskIdsFromTaskDetail} from '@/utils/task-chain-child'
import {captureCreationLiveGenScope, matchesCreationLiveGenScope} from '@/hooks/use-creation-live-gen-scope-guard'
import {
    buildImageBatchScopePreserveOnContextSwitch,
    resolveImageBatchLoadingTargetIds,
    shouldClearNonTargetImageBatchPanelStatus
} from '@/utils/storyboard-image-batch-restore-gate'
import {getTaskBackgroundRunningMessage, isNavigationOrSuspendBatchMessage} from '@/utils/task-sse-silent-disconnect'
import {
    imageBatchBizErr as bizErr,
    imageBatchSleep as sleep,
    normalizeStoryboardBatchTargetIds,
    parseImageBatchTaskId as parseTaskId,
    type StoryboardImageBatchState,
    type StoryboardPromptBatchFollowResult
} from '@/utils/storyboard-image-batch-shared'
import type {StoryboardImageBatchCore} from '@/utils/storyboard-image-batch-follow-core'
import type {StoryboardPanel} from '@/types/creation'
import {createStoryboardImageGenerateFollow} from '@/utils/storyboard-image-generate-follow'
import {pickOngoingStoryboardImagePromptBatchTask} from '@/utils/storyboard-image-prompt-task-picker'
import {submitStoryboardImageWithPromptBatch} from '@/utils/storyboard-image-batch-submit'

export function createStoryboardImageBatchPromptFollow(
    state: StoryboardImageBatchState,
    core: StoryboardImageBatchCore
) {
    const {getStore} = core
    const {pickOngoingImageGenerateTask, resolveOngoingImageGenerateTaskId, followOngoingImageGenerateTask} =
        createStoryboardImageGenerateFollow(state, core)
    const submitImageWithPromptBatch = submitStoryboardImageWithPromptBatch

    async function trackPromptTaskUntilDone(
        taskId: number,
        stream: ReturnType<typeof createTaskStream>
    ): Promise<{ok: boolean; partial?: boolean; message?: string; chainChildTaskIds?: number[]}> {
        if (!Number.isFinite(taskId) || taskId <= 0) {
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.storyboard.image.batch.prompt.follow.1865e4e0')
            }
        }

        const streamGen = state.resumeFollowGeneration
        try {
            const res = await stream.done
            if (state.stopRequested) {
                return {
                    ok: false,
                    message: translateGlobal(
                        'components.supporting.utils.storyboard.image.batch.prompt.follow.1658ca94'
                    )
                }
            }
            if (res.type === 'cancelled') {
                return {
                    ok: false,
                    message:
                        res.message ||
                        translateGlobal('components.supporting.utils.storyboard.image.batch.prompt.follow.44e60ec3')
                }
            }
            if (res.type === 'error') {
                const errMsg =
                    res.errorMessage ||
                    translateGlobal('components.supporting.utils.storyboard.image.batch.prompt.follow.9529243d')
                if (isNavigationOrSuspendBatchMessage(errMsg)) {
                    return {ok: false, message: getTaskBackgroundRunningMessage()}
                }
                return {ok: false, message: errMsg}
            }
            if (res.type === 'partial_failed') {
                return {
                    ok: false,
                    partial: true,
                    message: translateGlobal(
                        'components.supporting.utils.storyboard.image.batch.prompt.follow.03922552'
                    ),
                    chainChildTaskIds: extractChainChildTaskIds(res.data)
                }
            }
            return {ok: true, chainChildTaskIds: extractChainChildTaskIds(res.data)}
        } catch {
            if (state.stopRequested) {
                return {
                    ok: false,
                    message: translateGlobal(
                        'components.supporting.utils.storyboard.image.batch.prompt.follow.1658ca94'
                    )
                }
            }
            if (streamGen !== state.resumeFollowGeneration) {
                return {ok: false, message: getTaskBackgroundRunningMessage()}
            }
            try {
                const terminal = await resolveUserTaskTerminalOutcome(taskId)
                if (terminal.kind === 'succeeded') {
                    return {
                        ok: true,
                        chainChildTaskIds: extractChainChildTaskIdsFromTaskDetail(terminal.detail)
                    }
                }
                if (terminal.kind === 'partial_failed') {
                    return {
                        ok: false,
                        partial: true,
                        message: translateGlobal(
                            'components.supporting.utils.storyboard.image.batch.prompt.follow.03922552'
                        ),
                        chainChildTaskIds: extractChainChildTaskIdsFromTaskDetail(terminal.detail)
                    }
                }
                if (terminal.kind === 'cancelled') {
                    return {
                        ok: false,
                        message:
                            terminal.message ||
                            translateGlobal('components.supporting.utils.storyboard.image.batch.prompt.follow.44e60ec3')
                    }
                }
                if (terminal.kind === 'failed') {
                    return {
                        ok: false,
                        message:
                            terminal.errorMessage ||
                            translateGlobal('components.supporting.utils.storyboard.image.batch.prompt.follow.9529243d')
                    }
                }
            } catch {}
            return {ok: false, message: getTaskBackgroundRunningMessage()}
        } finally {
            core.closeStream()
        }
    }

    async function resolveChainChildTaskIdsForPromptTask(taskId: number, seed?: number[]): Promise<number[]> {
        if (seed?.length) return [...new Set(seed)]
        const detail = await fetchUserTaskDetailOnce(taskId)
        const fromDetail = extractChainChildTaskIdsFromTaskDetail(detail)
        if (fromDetail.length) return fromDetail

        try {
            const stream = createTaskStream(taskId)
            const raced = await Promise.race([
                stream.done.then((res: TaskStreamResult) => ({kind: 'sse' as const, res})),
                sleep(10000).then(() => ({kind: 'timeout' as const}))
            ])
            try {
                stream.close()
            } catch {}
            if (raced.kind === 'sse') {
                if (raced.res.type === 'complete' || raced.res.type === 'partial_failed') {
                    return extractChainChildTaskIds(raced.res.data)
                }
            }
        } catch {}
        return []
    }

    async function followPromptTask(
        taskId: number,
        storyboardIds: number[],
        options?: {progressTotalHint?: number; freshSubmission?: boolean}
    ): Promise<StoryboardPromptBatchFollowResult> {
        while (state.followInFlight) {
            if (state.promptFollowTaskId === taskId) return state.followInFlight
            try {
                await state.followInFlight
            } catch {}
        }

        const run = async (): Promise<StoryboardPromptBatchFollowResult> => {
            const followGen = state.resumeFollowGeneration
            state.stopRequested = false
            const routeCtx = captureCreationLiveGenScope()
            core.beginBatchSseFollow()
            core.syncActiveTaskIdToStore(taskId)
            getStore().setStoryboardImageBatchGenerating(true)
            getStore().setStoryboardImageBatchError(null)
            core.ensureImageBatchLoadingUi(
                resolveImageBatchLoadingTargetIds(core.getActiveImageBatchTargetIdsLocal(), storyboardIds)
            )

            try {
                const progressTotal = Math.max(
                    options?.progressTotalHint ?? 0,
                    getStore().storyboardImageBatchProgress.total || 0,
                    storyboardIds.length,
                    1
                )
                if (!getStore().storyboardImageBatchProgress.total) {
                    getStore().setStoryboardImageBatchProgress(0, progressTotal)
                }
                if (!options?.freshSubmission) {
                    await core.seedProgressFromTaskDetail(taskId, progressTotal)
                }

                let outcome: {
                    ok: boolean
                    partial?: boolean
                    message?: string
                    chainChildTaskIds?: number[]
                }
                const resolved = options?.freshSubmission ? null : await resolveUserTaskTerminalOutcome(taskId)
                if (resolved?.kind === 'succeeded') {
                    outcome = {
                        ok: true,
                        chainChildTaskIds: await resolveChainChildTaskIdsForPromptTask(taskId)
                    }
                } else if (resolved?.kind === 'partial_failed') {
                    outcome = {
                        ok: false,
                        partial: true,
                        message: translateGlobal(
                            'components.supporting.utils.storyboard.image.batch.prompt.follow.03922552'
                        ),
                        chainChildTaskIds: await resolveChainChildTaskIdsForPromptTask(taskId)
                    }
                } else if (resolved?.kind === 'cancelled') {
                    outcome = {
                        ok: false,
                        message:
                            resolved.message ||
                            translateGlobal('components.supporting.utils.storyboard.image.batch.prompt.follow.44e60ec3')
                    }
                } else if (resolved?.kind === 'failed') {
                    outcome = {
                        ok: false,
                        message:
                            resolved.errorMessage ||
                            translateGlobal('components.supporting.utils.storyboard.image.batch.prompt.follow.9529243d')
                    }
                } else {
                    const stream = createTaskStream(taskId)
                    state.streamCloser = () => {
                        try {
                            stream.close()
                        } catch {}
                    }
                    const stopWatchProgress = stream.subscribeProgress((p) => {
                        if (!p || !matchesCreationLiveGenScope(routeCtx)) return
                        core.applySseProgress(p)
                    })

                    outcome = await trackPromptTaskUntilDone(taskId, stream)
                    stopWatchProgress()
                    if ((outcome.ok || outcome.partial) && !outcome.chainChildTaskIds?.length) {
                        outcome = {
                            ...outcome,
                            chainChildTaskIds: await resolveChainChildTaskIdsForPromptTask(
                                taskId,
                                outcome.chainChildTaskIds
                            )
                        }
                    }
                }

                if (followGen !== state.resumeFollowGeneration) {
                    return {
                        ok: false,
                        message: getTaskBackgroundRunningMessage()
                    }
                }

                if (typeof window !== 'undefined') {
                    window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
                }

                if (!matchesCreationLiveGenScope(routeCtx)) {
                    getStore().mergeStep4PlusLiveGenForScopeKey(
                        routeCtx.scopeKey,
                        buildImageBatchScopePreserveOnContextSwitch({
                            promptTaskId: taskId,
                            imageTaskId: getStore().storyboardImageBatchActiveImageTaskId
                        })
                    )
                    return {
                        ok: false,
                        message: translateGlobal(
                            'components.supporting.utils.storyboard.image.batch.prompt.follow.b06df085'
                        )
                    }
                }

                if (!outcome.partial) {
                    core.syncActiveTaskIdToStore(null)
                }

                return outcome
            } finally {
                core.endBatchSseFollow()
            }
        }

        const pending = run()
        state.followInFlight = pending
        state.promptFollowTaskId = taskId
        try {
            return await pending
        } finally {
            if (state.followInFlight === pending) {
                state.followInFlight = null
                state.promptFollowTaskId = null
            }
            state.followIdleBarrier.notifyStateChange()
        }
    }

    async function followImageGenerateAfterPrompt(
        targets: number[],
        storyboardIds: number[],
        panels: StoryboardPanel[],
        chainChildTaskIds?: number[]
    ): Promise<{ok: boolean; message?: string; partial?: boolean; panels?: StoryboardPanel[]}> {
        const scopeAtEntry = captureCreationLiveGenScope()
        const generationAtEntry = state.resumeFollowGeneration
        const preferredImageTaskIdAtEntry = getStore().storyboardImageBatchActiveImageTaskId
        const ctx = await resolveStoryScriptSaveContext(getStore(), getRouteLikeSnapshot())
        if (!ctx) {
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.storyboard.image.batch.prompt.follow.404f67c8'),
                panels
            }
        }
        if (core.isBatchOperationInterrupted(scopeAtEntry, generationAtEntry)) {
            core.keepLoadingAfterFollowInterrupt(scopeAtEntry, storyboardIds, panels)
            return {ok: false, message: getTaskBackgroundRunningMessage(), panels}
        }

        if (state.stopRequested) {
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.storyboard.image.batch.prompt.follow.1658ca94'),
                panels
            }
        }

        const explicitTargets = targets.filter((id) => Number.isFinite(id) && id > 0)
        const loadingTargets = resolveImageBatchLoadingTargetIds(explicitTargets, storyboardIds)
        core.ensureImageBatchLoadingUi(loadingTargets, panels)

        const preferredChildIds = normalizeStoryboardBatchTargetIds(chainChildTaskIds)
        if (preferredChildIds.length) {
            let working = panels
            let anyPartial = false
            for (const childId of preferredChildIds) {
                if (state.stopRequested) {
                    return {
                        ok: false,
                        message: translateGlobal(
                            'components.supporting.utils.storyboard.image.batch.prompt.follow.1658ca94'
                        ),
                        panels: working
                    }
                }
                const childOutcome = await followOngoingImageGenerateTask(childId, storyboardIds, loadingTargets)
                if (!childOutcome.ok) {
                    return {...childOutcome, panels: childOutcome.panels ?? working}
                }
                if (childOutcome.partial) anyPartial = true
                if (childOutcome.panels) working = childOutcome.panels
            }
            return {ok: true, partial: anyPartial, panels: working}
        }

        const ongoingImageId = await resolveOngoingImageGenerateTaskId(ctx, preferredImageTaskIdAtEntry)
        if (core.isBatchOperationInterrupted(scopeAtEntry, generationAtEntry)) {
            core.keepLoadingAfterFollowInterrupt(scopeAtEntry, storyboardIds, panels)
            return {ok: false, message: getTaskBackgroundRunningMessage(), panels}
        }
        if (ongoingImageId != null) {
            return followOngoingImageGenerateTask(ongoingImageId, storyboardIds, loadingTargets)
        }

        const refreshed = await core.refreshPanelsFromApi()
        if (core.isBatchOperationInterrupted(scopeAtEntry, generationAtEntry)) {
            core.keepLoadingAfterFollowInterrupt(scopeAtEntry, storyboardIds, panels)
            return {ok: false, message: getTaskBackgroundRunningMessage(), panels}
        }
        const stillNeed = core.resolveBatchImageTargets(
            refreshed,
            explicitTargets.length ? explicitTargets : storyboardIds,
            false
        )
        for (const sid of storyboardIds) {
            if (shouldClearNonTargetImageBatchPanelStatus(explicitTargets, sid)) {
                getStore().clearStoryboardPanelImageGenStatus(sid)
            }
        }
        if (!stillNeed.length) {
            return {ok: true, panels: refreshed}
        }

        try {
            const imageGenFields = await resolveProjectGenImageSubmitFields(
                ctx.projectId,
                STORYBOARD_GEN_CONFIG_SCENE_CODES.image
            )
            if (core.isBatchOperationInterrupted(scopeAtEntry, generationAtEntry)) {
                core.keepLoadingAfterFollowInterrupt(scopeAtEntry, storyboardIds, refreshed)
                return {ok: false, message: getTaskBackgroundRunningMessage(), panels: refreshed}
            }
            const submitted = await userStoryboardGenerateImage({
                storyboardIds: stillNeed,
                ...(imageGenFields.agentCode ? {agentCode: imageGenFields.agentCode} : {}),
                ...(imageGenFields.modelCode ? {modelName: imageGenFields.modelCode} : {}),
                ...(imageGenFields.aspectRatio ? {aspectRatio: imageGenFields.aspectRatio} : {}),
                ...(imageGenFields.resolution ? {size: imageGenFields.resolution} : {})
            })
            const fallbackTaskId = parseTaskId(submitted.taskId)
            if (core.isBatchOperationInterrupted(scopeAtEntry, generationAtEntry)) {
                core.keepLoadingAfterFollowInterrupt(scopeAtEntry, storyboardIds, refreshed, {
                    imageTaskId: fallbackTaskId
                })
                return {ok: false, message: getTaskBackgroundRunningMessage(), panels: refreshed}
            }
            if (!fallbackTaskId) {
                return {
                    ok: false,
                    panels: refreshed,
                    message: translateGlobal(
                        'components.supporting.utils.storyboard.image.batch.prompt.follow.ae12d4bf'
                    )
                }
            }
            if (typeof window !== 'undefined') {
                window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
            }
            return followOngoingImageGenerateTask(fallbackTaskId, storyboardIds, stillNeed)
        } catch (e: unknown) {
            return {
                ok: false,
                panels: refreshed,
                message:
                    bizErr(e) ||
                    translateGlobal('components.supporting.utils.storyboard.image.batch.prompt.follow.f3f8c064')
            }
        }
    }

    async function handlePromptPartialResume(
        taskId: number,
        storyboardIds: number[]
    ): Promise<{ok: boolean; partial?: boolean; message?: string}> {
        const shouldResume = await confirmTaskResumeWithBilling(taskId, {
            title: translateGlobal('components.supporting.utils.storyboard.image.batch.prompt.follow.dd1e8328'),
            content: translateGlobal('components.supporting.utils.storyboard.image.batch.prompt.follow.7394c3a4'),
            okText: translateGlobal('components.supporting.utils.storyboard.image.batch.prompt.follow.b089f1f0'),
            cancelText: translateGlobal('components.supporting.utils.storyboard.image.batch.prompt.follow.b2669337')
        })
        if (shouldResume) {
            const resumeOutcome = await resumeStoryboardPromptGenerateTask(taskId, 'image')
            if (resumeOutcome.ok === false) {
                return {ok: false, message: resumeOutcome.errorMessage}
            }
            return followPromptTask(taskId, storyboardIds)
        }
        core.syncActiveTaskIdToStore(taskId)
        return {
            ok: true,
            partial: true,
            message: translateGlobal('components.supporting.utils.storyboard.image.batch.prompt.follow.dd1e8328')
        }
    }

    return {
        followPromptTask,
        resolveChainChildTaskIdsForPromptTask,
        submitImageWithPromptBatch,
        resolveOngoingImageGenerateTaskId,
        followImageGenerateAfterPrompt,
        handlePromptPartialResume,
        pickOngoingImageGenerateTask,
        followOngoingImageGenerateTask,
        pickOngoingImagePromptBatchTask: pickOngoingStoryboardImagePromptBatchTask
    }
}

export type StoryboardImageBatchPromptFollow = ReturnType<typeof createStoryboardImageBatchPromptFollow>
