import {translate as translateGlobal} from '@/locales'
import {createTaskStream} from '@/hooks/use-task-stream'
import {fetchUserTaskDetailOnce, isUserTaskTerminal, resolveUserTaskTerminalOutcome} from '@/hooks/use-task-sse-follow'
import {userStoryboardGenerateVideoPromptImage, userStoryboardGenerateVideoWithPrompt} from '@/utils/business-api'
import {isNavigationOrSuspendBatchMessage} from '@/utils/task-sse-silent-disconnect'
import {resolveStoryboardVideoPromptTerminalResult} from '@/utils/storyboard-video-prompt-terminal'
import {resumeStoryboardPromptGenerateTask} from '@/utils/storyboard-prompt-generate-flow'
import {confirmTaskResumeWithBilling} from '@/utils/task-resume-billing'
import {extractChainChildTaskIds, extractChainChildTaskIdsFromTaskDetail} from '@/utils/task-chain-child'
import {buildVideoBatchScopePreserveOnContextSwitch} from '@/utils/storyboard-image-batch-restore-gate'
import {parseServerStoryboardId} from '@/hooks/use-storyboard-workbench-mutations'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import type {CreationLiveGenScopeCtx} from '@/hooks/use-creation-live-gen-scope-guard'
import type {StoryboardPanel} from '@/types/creation'
import type {StoryboardGenerateVideoWithPromptRequest} from '@/types/business-api'
import {
    parseVideoBatchTaskId as parseTaskId,
    type StoryboardVideoBatchState,
    type StoryboardVideoPromptFollowResult,
    videoBatchBizErr as bizErr
} from '@/utils/storyboard-video-batch-shared'
import type {StoryboardVideoBatchCore} from '@/utils/storyboard-video-batch-follow-core'
import {createStoryboardVideoBatchSubmitFields} from './storyboard-video-batch-submit-fields'
import {pickOngoingStoryboardVideoPromptBatchTask} from './storyboard-video-prompt-task-picker'

export type StoryboardVideoBatchPromptFollow = ReturnType<typeof createStoryboardVideoBatchPromptFollow>

export function createStoryboardVideoBatchPromptFollow(
    state: StoryboardVideoBatchState,
    core: StoryboardVideoBatchCore
) {
    const {getStore} = core
    const {buildVideoPromptSubmitFields, buildVideoGenSubmitFields} = createStoryboardVideoBatchSubmitFields(
        state,
        core
    )

    async function trackPromptTaskUntilDone(
        taskId: number,
        stream: ReturnType<typeof createTaskStream>
    ): Promise<StoryboardVideoPromptFollowResult> {
        if (!Number.isFinite(taskId) || taskId <= 0) {
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.storyboard.video.batch.prompt.follow.1865e4e0')
            }
        }

        const streamGen = state.resumeFollowGeneration
        try {
            const res = await stream.done
            if (state.stopRequested) {
                return {
                    ok: false,
                    message: translateGlobal(
                        'components.supporting.utils.storyboard.video.batch.prompt.follow.1658ca94'
                    )
                }
            }
            if (res.type === 'cancelled') {
                return {
                    ok: false,
                    message:
                        res.message ||
                        translateGlobal('components.supporting.utils.storyboard.video.batch.prompt.follow.44e60ec3')
                }
            }
            if (res.type === 'error') {
                const errMsg =
                    res.errorMessage ||
                    translateGlobal('components.supporting.utils.storyboard.video.batch.prompt.follow.50033c0b')
                if (isNavigationOrSuspendBatchMessage(errMsg)) {
                    return {
                        ok: false,
                        message: translateGlobal(
                            'components.supporting.utils.storyboard.video.batch.prompt.follow.bfdaaaa7'
                        )
                    }
                }
                return {ok: false, message: errMsg}
            }
            if (res.type === 'partial_failed') {
                return resolveStoryboardVideoPromptTerminalResult(taskId, 'partial_failed', res.data)
            }
            return resolveStoryboardVideoPromptTerminalResult(taskId, 'succeeded', res.data)
        } catch {
            if (state.stopRequested) {
                return {
                    ok: false,
                    message: translateGlobal(
                        'components.supporting.utils.storyboard.video.batch.prompt.follow.1658ca94'
                    )
                }
            }
            if (streamGen !== state.resumeFollowGeneration) {
                return {
                    ok: false,
                    message: translateGlobal(
                        'components.supporting.utils.storyboard.video.batch.prompt.follow.bfdaaaa7'
                    )
                }
            }
            const resolved = await resolveUserTaskTerminalOutcome(taskId)
            if (resolved.kind === 'succeeded') {
                return resolveStoryboardVideoPromptTerminalResult(taskId, 'succeeded', resolved.detail?.resultData)
            }
            if (resolved.kind === 'partial_failed') {
                return resolveStoryboardVideoPromptTerminalResult(taskId, 'partial_failed', resolved.detail?.resultData)
            }
            if (resolved.kind === 'cancelled') {
                return {
                    ok: false,
                    message:
                        resolved.message ||
                        translateGlobal('components.supporting.utils.storyboard.video.batch.prompt.follow.44e60ec3')
                }
            }
            if (resolved.kind === 'failed') {
                return {
                    ok: false,
                    message:
                        resolved.errorMessage ||
                        translateGlobal('components.supporting.utils.storyboard.video.batch.prompt.follow.50033c0b')
                }
            }
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.storyboard.video.batch.prompt.follow.bfdaaaa7')
            }
        } finally {
            core.closePromptStream()
        }
    }

    async function resolveChainChildTaskIdsForPromptTask(taskId: number, seed?: number[]): Promise<number[]> {
        if (seed?.length) return [...new Set(seed)]
        const fromDetail = extractChainChildTaskIdsFromTaskDetail(await fetchUserTaskDetailOnce(taskId))
        if (fromDetail.length) return fromDetail
        try {
            const stream = createTaskStream(taskId)
            const raced = await Promise.race([
                stream.done.then((res) => ({kind: 'sse' as const, res})),
                new Promise<{kind: 'timeout'}>((resolve) => setTimeout(() => resolve({kind: 'timeout'}), 10000))
            ])
            try {
                stream.close()
            } catch {}
            if (raced.kind === 'sse' && (raced.res.type === 'complete' || raced.res.type === 'partial_failed')) {
                return extractChainChildTaskIds(raced.res.data)
            }
        } catch {}
        return []
    }

    async function followPromptTaskOwned(
        taskId: number,
        storyboardIds: number[],
        options?: {progressTotalHint?: number}
    ): Promise<StoryboardVideoPromptFollowResult> {
        state.stopRequested = false
        const routeCtx = core.captureScope()
        core.beginBatchSseFollow()
        core.syncActivePromptTaskIdToStore(taskId)
        getStore().setGeneratingStoryboardVideo(true)
        getStore().setStoryboardVideoBatchError(null)
        try {
            const progressTotal = Math.max(
                options?.progressTotalHint ?? 0,
                getStore().storyboardVideoBatchProgress.total || 0,
                storyboardIds.length,
                1
            )
            if (!getStore().storyboardVideoBatchProgress.total) {
                getStore().setStoryboardVideoBatchProgress(0, progressTotal)
            }
            await core.seedProgressFromTaskDetail(taskId, progressTotal)

            let outcome: StoryboardVideoPromptFollowResult
            const resolved = await resolveUserTaskTerminalOutcome(taskId)
            if (resolved.kind === 'succeeded') {
                outcome = resolveStoryboardVideoPromptTerminalResult(taskId, 'succeeded', resolved.detail?.resultData)
            } else if (resolved.kind === 'partial_failed') {
                outcome = resolveStoryboardVideoPromptTerminalResult(
                    taskId,
                    'partial_failed',
                    resolved.detail?.resultData
                )
            } else if (resolved.kind === 'cancelled') {
                outcome = {
                    ok: false,
                    message:
                        resolved.message ||
                        translateGlobal('components.supporting.utils.storyboard.video.batch.prompt.follow.44e60ec3')
                }
            } else if (resolved.kind === 'failed') {
                outcome = {
                    ok: false,
                    message:
                        resolved.errorMessage ||
                        translateGlobal('components.supporting.utils.storyboard.video.batch.prompt.follow.50033c0b')
                }
            } else {
                const stream = createTaskStream(taskId)
                state.promptStreamCloser = () => {
                    try {
                        stream.close()
                    } catch {}
                }
                const stopWatchProgress = stream.subscribeProgress((p) => {
                    if (!p || !core.matchesScope(routeCtx)) return
                    core.applySseProgress(p)
                })

                outcome = await trackPromptTaskUntilDone(taskId, stream)
                stopWatchProgress()
            }
            if (!outcome.chainFailed && (outcome.ok || outcome.partial) && !outcome.chainChildTaskIds?.length) {
                outcome = {
                    ...outcome,
                    chainChildTaskIds: await resolveChainChildTaskIdsForPromptTask(taskId, outcome.chainChildTaskIds)
                }
            }

            if (!core.matchesScope(routeCtx)) {
                getStore().mergeStep4PlusLiveGenForScopeKey(
                    routeCtx.scopeKey,
                    buildVideoBatchScopePreserveOnContextSwitch({
                        promptTaskId: taskId,
                        videoTaskId: getStore().storyboardVideoBatchActiveVideoTaskId
                    })
                )
                return {
                    ok: false,
                    message: translateGlobal(
                        'components.supporting.utils.storyboard.video.batch.prompt.follow.b06df085'
                    )
                }
            }

            if (!outcome.partial) {
                core.syncActivePromptTaskIdToStore(null)
            }

            return outcome
        } finally {
            core.endBatchSseFollow()
        }
    }

    async function followPromptTask(
        taskId: number,
        storyboardIds: number[],
        options?: {progressTotalHint?: number}
    ): Promise<StoryboardVideoPromptFollowResult> {
        while (state.promptFollowOwner) {
            if (state.promptFollowOwner.taskId === taskId) return state.promptFollowOwner.promise
            try {
                await state.promptFollowOwner.promise
            } catch {}
        }

        const promise = followPromptTaskOwned(taskId, storyboardIds, options)
        const owner = {taskId, promise}
        state.promptFollowOwner = owner
        try {
            return await promise
        } finally {
            if (state.promptFollowOwner === owner) state.promptFollowOwner = null
            state.followIdleBarrier.notifyStateChange()
        }
    }

    async function submitSingleVideoPrompt(storyboardId: number): Promise<{
        ok: boolean
        message?: string
        taskId?: number
    }> {
        const ctx = await resolveStoryScriptSaveContext(getStore(), core.getRoute())
        if (!ctx) {
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.storyboard.video.batch.prompt.follow.7465eb32')
            }
        }

        let submitted: Awaited<ReturnType<typeof userStoryboardGenerateVideoPromptImage>>
        try {
            submitted = await userStoryboardGenerateVideoPromptImage({
                projectId: ctx.projectId,
                episodeId: ctx.episodeId,
                storyboardIds: [storyboardId],
                ...(await buildVideoPromptSubmitFields(ctx.projectId))
            })
        } catch (e: unknown) {
            return {ok: false, message: bizErr(e)}
        }

        const taskId = parseTaskId(submitted.taskId)
        if (!taskId) {
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.storyboard.video.batch.prompt.follow.d8affc76')
            }
        }

        if (typeof window !== 'undefined' && !getStore().isGeneratingStoryboardVideo) {
            window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
        }
        return {ok: true, taskId}
    }

    async function submitVideoWithPromptBatch(options: {
        storyboardIds?: number[]
        overwrite?: boolean
        genDurationSeconds?: number | null
        expectedScope?: CreationLiveGenScopeCtx
        expectedGeneration?: number
    }): Promise<{ok: boolean; taskId?: number; message?: string; totalShots?: number}> {
        const submitBody = await buildVideoWithPromptSubmitBody(options)
        if (!submitBody) {
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.storyboard.video.batch.prompt.follow.7465eb32')
            }
        }
        if (
            options.expectedScope &&
            core.isVideoBatchOperationInterrupted(
                options.expectedScope,
                options.expectedGeneration ?? state.resumeFollowGeneration
            )
        ) {
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.storyboard.video.batch.prompt.follow.b06df085')
            }
        }

        try {
            const submitted = await userStoryboardGenerateVideoWithPrompt(submitBody)
            const taskId = parseTaskId(submitted.taskId)
            if (!taskId) {
                return {
                    ok: false,
                    message: translateGlobal(
                        'components.supporting.utils.storyboard.video.batch.prompt.follow.d8affc76'
                    )
                }
            }
            if (typeof window !== 'undefined' && !getStore().isGeneratingStoryboardVideo) {
                window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
            }
            return {
                ok: true,
                taskId,
                totalShots:
                    Number(submitted.totalShots) > 0
                        ? Number(submitted.totalShots)
                        : (options.storyboardIds?.length ?? 0)
            }
        } catch (e: unknown) {
            return {ok: false, message: bizErr(e)}
        }
    }

    async function buildVideoWithPromptSubmitBody(options: {
        storyboardIds?: number[]
        overwrite?: boolean
        genDurationSeconds?: number | null
        manualVideoModelPick?: boolean
    }): Promise<StoryboardGenerateVideoWithPromptRequest | null> {
        const ctx = await resolveStoryScriptSaveContext(getStore(), core.getRoute())
        if (!ctx) return null
        const promptFields = await buildVideoPromptSubmitFields(ctx.projectId)
        return {
            projectId: ctx.projectId,
            episodeId: ctx.episodeId,
            ...(options.storyboardIds?.length ? {storyboardIds: [...options.storyboardIds]} : {}),
            ...(options.overwrite != null ? {overwrite: options.overwrite} : {}),
            ...promptFields,
            ...buildVideoGenSubmitFields({
                genDurationSeconds: options.genDurationSeconds,
                manualVideoModelPick: options.manualVideoModelPick
            })
        }
    }

    async function runBatchVideoPrompt(overwrite: boolean): Promise<{
        ok: boolean
        partial?: boolean
        chainFailed?: boolean
        taskId?: number
        message?: string
        chainChildTaskIds?: number[]
    }> {
        state.stopRequested = false
        const scopeAtEntry = core.captureScope()
        const generationAtEntry = state.resumeFollowGeneration
        const ctx = await resolveStoryScriptSaveContext(getStore(), core.getRoute())
        if (!ctx) {
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.storyboard.video.batch.prompt.follow.7465eb32')
            }
        }
        if (core.isVideoBatchOperationInterrupted(scopeAtEntry, generationAtEntry)) {
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.storyboard.video.batch.prompt.follow.b06df085')
            }
        }

        const submitOutcome = await submitVideoWithPromptBatch({
            overwrite,
            expectedScope: scopeAtEntry,
            expectedGeneration: generationAtEntry
        })
        if (core.isVideoBatchOperationInterrupted(scopeAtEntry, generationAtEntry)) {
            if (submitOutcome.taskId) {
                core.keepVideoBatchLoadingForScope(scopeAtEntry, {promptTaskId: submitOutcome.taskId})
            }
            return {
                ok: false,
                taskId: submitOutcome.taskId,
                message: translateGlobal('components.supporting.utils.storyboard.video.batch.prompt.follow.b06df085')
            }
        }
        if (!submitOutcome.ok || !submitOutcome.taskId) {
            return {
                ok: false,
                message:
                    submitOutcome.message ||
                    translateGlobal('components.supporting.utils.storyboard.video.batch.prompt.follow.50033c0b')
            }
        }

        const storyboardIds = (getStore().formData.storyboardScript.panels as StoryboardPanel[])
            .map((p) => parseServerStoryboardId(p.id))
            .filter((id): id is number => id != null)

        const progressTotal =
            Number(submitOutcome.totalShots) > 0 ? Number(submitOutcome.totalShots) : storyboardIds.length

        let outcome = await followPromptTask(submitOutcome.taskId, storyboardIds, {
            progressTotalHint: progressTotal
        })

        if (state.stopRequested) {
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.storyboard.video.batch.prompt.follow.1658ca94')
            }
        }

        if (!outcome.ok) {
            if (outcome.chainFailed && outcome.chainChildTaskIds?.length) {
                return {
                    ok: true,
                    chainFailed: true,
                    taskId: outcome.taskId,
                    message: outcome.message,
                    chainChildTaskIds: outcome.chainChildTaskIds
                }
            }
            if (outcome.partial && outcome.taskId) {
                const partialWarning =
                    outcome.message ||
                    translateGlobal('components.supporting.utils.storyboard.video.batch.prompt.follow.94a3b1b3')
                const shouldResume = await confirmTaskResumeWithBilling(outcome.taskId, {
                    title: translateGlobal('components.supporting.utils.storyboard.video.batch.prompt.follow.94a3b1b3'),
                    content: partialWarning,
                    okText: translateGlobal(
                        'components.supporting.utils.storyboard.video.batch.prompt.follow.b089f1f0'
                    ),
                    cancelText: translateGlobal(
                        'components.supporting.utils.storyboard.video.batch.prompt.follow.b2669337'
                    )
                })
                if (shouldResume) {
                    const resumeOutcome = await resumeStoryboardPromptGenerateTask(outcome.taskId, 'video')
                    if (resumeOutcome.ok === false) {
                        getStore().setStoryboardVideoBatchError(resumeOutcome.errorMessage)
                        return {ok: false, message: resumeOutcome.errorMessage}
                    }
                    outcome = await followPromptTask(outcome.taskId, storyboardIds, {
                        progressTotalHint: progressTotal
                    })
                } else {
                    core.syncActivePromptTaskIdToStore(outcome.taskId)
                    return {
                        ok: true,
                        partial: true,
                        taskId: outcome.taskId,
                        message: partialWarning,
                        chainChildTaskIds: outcome.chainChildTaskIds
                    }
                }
            } else {
                return {
                    ok: false,
                    ...(outcome.chainFailed ? {chainFailed: true} : {}),
                    message:
                        outcome.message ||
                        translateGlobal('components.supporting.utils.storyboard.video.batch.prompt.follow.50033c0b')
                }
            }
        }

        return {
            ok: true,
            taskId: submitOutcome.taskId,
            chainChildTaskIds: outcome.chainChildTaskIds
        }
    }

    async function isPromptBatchTaskTerminal(taskId: number): Promise<boolean> {
        return isUserTaskTerminal(taskId)
    }

    return {
        followPromptTask,
        submitSingleVideoPrompt,
        submitVideoWithPromptBatch,
        buildVideoWithPromptSubmitBody,
        runBatchVideoPrompt,
        pickOngoingVideoPromptBatchTask: pickOngoingStoryboardVideoPromptBatchTask,
        isPromptBatchTaskTerminal
    }
}
