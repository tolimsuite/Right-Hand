import {translate as translateGlobal} from '@/locales'
import {followStoryboardVideoGenerateTask} from '@/hooks/use-storyboard-video-generate-task'
import {fetchUserTaskDetailOnce} from '@/hooks/use-task-sse-follow'
import type {StoryboardVideoPanel} from '@/types/creation'
import type {UserTaskRow} from '@/types/business-api'
import {
    buildVideoBatchScopePreserveOnContextSwitch,
    shouldKeepVideoBatchLoadingAfterFollowMessage
} from '@/utils/storyboard-image-batch-restore-gate'
import type {ProjectEpisodeContext} from '@/utils/storyboard-record-batch'
import type {StoryboardVideoBatchCore} from '@/utils/storyboard-video-batch-follow-core'
import {
    extractStoryboardIdsFromTaskSnapshot,
    isOngoingVideoBatchUserTaskStatus,
    isStoryboardVideoGenerateTaskType,
    normalizeStoryboardVideoBatchTargetIds,
    parseVideoBatchTaskId as parseTaskId,
    type StoryboardVideoBatchState,
    type StoryboardVideoGenerateFollowResult,
    type StoryboardVideoPair,
    videoBatchSleep as sleep
} from '@/utils/storyboard-video-batch-shared'
import {createStoryboardVideoTaskOwnershipOps} from '@/utils/storyboard-video-task-ownership-ops'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {
    formatPartialFailedMessage,
    parseTaskPartialFailedData,
    parseVideoBatchSuccessItems,
    resolveVideoBatchFailedStoryboardIds
} from '@/utils/task-partial-failed'

export type StoryboardVideoBatchVideoFollow = ReturnType<typeof createStoryboardVideoBatchVideoFollow>

export function createStoryboardVideoBatchVideoFollow(
    state: StoryboardVideoBatchState,
    core: StoryboardVideoBatchCore
) {
    const {getStore} = core

    function pickOngoingVideoGenerateTask(tasks: UserTaskRow[], preferredTaskId?: number | null): UserTaskRow | null {
        const ongoing = tasks
            .filter(
                (t) =>
                    t &&
                    isStoryboardVideoGenerateTaskType(t.taskType) &&
                    isOngoingVideoBatchUserTaskStatus(t.status) &&
                    !isPersistedModalVideoGenerateTaskId(Number(t.id))
            )
            .sort((a, b) => Number(b.id || 0) - Number(a.id || 0))

        if (!ongoing.length) return null

        const pref = parseTaskId(preferredTaskId)
        if (pref != null) {
            const hit = ongoing.find((t) => Number(t.id) === pref)
            if (hit) return hit
        }
        return ongoing[0] ?? null
    }

    async function resolveOngoingVideoGenerateTaskId(
        ctx: ProjectEpisodeContext,
        preferredVideoId?: number | null
    ): Promise<number | null> {
        const pref = parseTaskId(preferredVideoId ?? getStore().storyboardVideoBatchActiveVideoTaskId)
        let tasks: UserTaskRow[]
        let taskListOk = true
        try {
            tasks = await core.fetchProjectTaskListCached(ctx.projectId)
        } catch {
            tasks = []
            taskListOk = false
        }
        const listHit = pickOngoingVideoGenerateTask(tasks, pref)
        return core.resolvePersistedTaskIdWhenListMiss(parseTaskId(listHit?.id), pref, taskListOk)
    }

    async function followOngoingVideoGenerateTaskOwned(
        taskId: number,
        pairs: StoryboardVideoPair[],
        onPanelsUpdate: (panels: StoryboardVideoPanel[]) => void,
        workingPanels: StoryboardVideoPanel[],
        options?: {targetStoryboardIds?: number[]; deferBatchFinalize?: boolean}
    ): Promise<StoryboardVideoGenerateFollowResult> {
        const routeCtx = core.captureScope()
        const storyboardIds = pairs.map((p) => p.storyboardId)
        const hasExplicitTargetIds = Array.isArray(options?.targetStoryboardIds)
        const explicitTargetIds = normalizeStoryboardVideoBatchTargetIds(options?.targetStoryboardIds)
        const activeBatchTargetIds = core.getActiveBatchTargetIds()
        const targetIds = hasExplicitTargetIds
            ? explicitTargetIds
            : activeBatchTargetIds.length
              ? activeBatchTargetIds
              : storyboardIds
        const videoTotal = targetIds.length || storyboardIds.length

        getStore().setGeneratingStoryboardVideo(true)
        core.markPanelsGenerating(targetIds)
        core.syncActiveVideoTaskIdToStore(taskId)
        if (!getStore().storyboardVideoBatchProgress.total) {
            getStore().setStoryboardVideoBatchProgress(0, videoTotal)
        }
        let acceptsProgressRefresh = true
        core.beginBatchSseFollow()
        try {
            await core.seedProgressFromTaskDetail(taskId, videoTotal)

            let working = core.applyPanelsGeneratingToLocal(
                workingPanels,
                pairs.map((p) => p.script),
                true
            )
            onPanelsUpdate(working)

            let lastRefreshStepIndex = -1
            let latestProgressRefreshSequence = 0
            const result = await followStoryboardVideoGenerateTask({
                taskId,
                onProgress: (p) => {
                    if (!core.matchesScope(routeCtx)) return
                    core.applySseProgress({
                        ...p,
                        progress: typeof p.progress === 'number' ? p.progress : p.percent,
                        stepTotal: typeof p.stepTotal === 'number' ? p.stepTotal : videoTotal
                    })
                    const stepIndex = typeof p.stepIndex === 'number' ? Number(p.stepIndex) : null
                    if (stepIndex != null && stepIndex > lastRefreshStepIndex) {
                        lastRefreshStepIndex = stepIndex
                        const refreshSequence = ++latestProgressRefreshSequence
                        void core
                            .refreshPanelsVideosForPairs(pairs, working, {
                                onlyUpToStepIndex: stepIndex,
                                batchTargetIds: targetIds
                            })
                            .then((next) => {
                                if (
                                    !acceptsProgressRefresh ||
                                    refreshSequence !== latestProgressRefreshSequence ||
                                    !core.matchesScope(routeCtx)
                                ) {
                                    return
                                }
                                working = next
                                onPanelsUpdate(next)
                            })
                            .catch(() => {})
                    }
                }
            })
            acceptsProgressRefresh = false

            if (!core.matchesScope(routeCtx)) {
                getStore().mergeStep4PlusLiveGenForScopeKey(
                    routeCtx.scopeKey,
                    buildVideoBatchScopePreserveOnContextSwitch({
                        promptTaskId: getStore().storyboardVideoBatchActivePromptTaskId,
                        videoTaskId: taskId
                    })
                )
                return {
                    ok: false,
                    message: translateGlobal('components.supporting.utils.storyboard.video.batch.video.follow.b06df085')
                }
            }

            if (!result.ok) {
                const failMsg =
                    'errorMessage' in result
                        ? result.errorMessage ||
                          translateGlobal('components.supporting.utils.storyboard.video.batch.video.follow.574ce1f3')
                        : translateGlobal('components.supporting.utils.storyboard.video.batch.video.follow.574ce1f3')
                if (shouldKeepVideoBatchLoadingAfterFollowMessage(failMsg)) {
                    core.keepVideoBatchLoadingForScope(routeCtx, {
                        promptTaskId: getStore().storyboardVideoBatchActivePromptTaskId,
                        videoTaskId: taskId
                    })
                    return {ok: false, message: failMsg}
                }
                core.syncActiveVideoTaskIdToStore(null)
                core.persistBatchTargetPanelErrors(pairs, failMsg, targetIds)
                working = core.applyBatchFailureToLocalPanels(
                    working,
                    pairs.map((p) => p.script),
                    targetIds,
                    failMsg
                )
                onPanelsUpdate(working)
                if (!options?.deferBatchFinalize) core.abortVideoBatchUi(targetIds)
                return {
                    ok: false,
                    message: failMsg
                }
            }

            core.syncActiveVideoTaskIdToStore(null)

            const terminalItems = parseVideoBatchSuccessItems(result.data)
            const failedStoryboardIds = resolveVideoBatchFailedStoryboardIds(result.data, targetIds, terminalItems)

            if (terminalItems.length) {
                working = core.applyVideoBatchTerminalItemsToPanels(working, pairs, terminalItems)
                onPanelsUpdate(working)
                const ctx = await resolveStoryScriptSaveContext(getStore(), core.getRoute())
                if (ctx) {
                    await core.setFinalVideosFromTerminalItems(ctx, terminalItems)
                }
            }

            working = await core.refreshPanelsAfterVideoBatch(
                pairs,
                working,
                failedStoryboardIds.size ? failedStoryboardIds : undefined,
                targetIds
            )
            onPanelsUpdate(working)
            getStore().setStoryboardVideoBatchProgress(videoTotal, videoTotal)
            return {
                ok: true,
                ...(result.partial
                    ? {
                          partial: true,
                          message: formatPartialFailedMessage(
                              parseTaskPartialFailedData(result.data),
                              translateGlobal(
                                  'components.supporting.utils.storyboard.video.batch.video.follow.3af0b424'
                              ),
                              translateGlobal(
                                  'components.supporting.utils.storyboard.video.batch.video.follow.8a7a6cac'
                              )
                          )
                      }
                    : {})
            }
        } finally {
            acceptsProgressRefresh = false
            core.endBatchSseFollow()
        }
    }

    async function followOngoingVideoGenerateTask(
        taskId: number,
        pairs: StoryboardVideoPair[],
        onPanelsUpdate: (panels: StoryboardVideoPanel[]) => void,
        workingPanels: StoryboardVideoPanel[],
        options?: {targetStoryboardIds?: number[]; deferBatchFinalize?: boolean}
    ): Promise<StoryboardVideoGenerateFollowResult> {
        while (state.videoFollowOwner) {
            if (state.videoFollowOwner.taskId === taskId) return state.videoFollowOwner.promise
            try {
                await state.videoFollowOwner.promise
            } catch {}
        }

        const promise = followOngoingVideoGenerateTaskOwned(taskId, pairs, onPanelsUpdate, workingPanels, options)
        const owner = {taskId, promise}
        state.videoFollowOwner = owner
        try {
            return await promise
        } finally {
            if (state.videoFollowOwner === owner) state.videoFollowOwner = null
            state.followIdleBarrier.notifyStateChange()
        }
    }

    const {
        isBatchVideoGenerateTaskId,
        isPersistedModalVideoGenerateTaskId,
        shouldRestoreAsListBatchVideoTask,
        getPendingModalVideoTaskEntries,
        reconcileOngoingVideoGenerationTasks
    } = createStoryboardVideoTaskOwnershipOps(state, core)

    async function followVideoGenerateAfterPrompt(
        pairs: StoryboardVideoPair[],
        onPanelsUpdate?: (panels: StoryboardVideoPanel[]) => void,
        workingPanels?: StoryboardVideoPanel[],
        chainChildTaskIds?: number[],
        options?: {chainSubmissionFailed?: boolean}
    ): Promise<{
        ok: boolean
        partial?: boolean
        taskId?: number
        message?: string
        failedStoryboardIds?: Set<number>
        coveredStoryboardIds?: Set<number>
    }> {
        const scopeAtEntry = core.captureScope()
        const generationAtEntry = state.resumeFollowGeneration
        const preferredVideoTaskIdAtEntry = getStore().storyboardVideoBatchActiveVideoTaskId
        const storyboardIds = pairs.map((p) => p.storyboardId)
        if (!storyboardIds.length) {
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.storyboard.video.batch.video.follow.ec954d41')
            }
        }

        const ctx = await resolveStoryScriptSaveContext(getStore(), core.getRoute())
        if (!ctx) {
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.storyboard.video.batch.video.follow.404f67c8')
            }
        }
        if (core.isVideoBatchOperationInterrupted(scopeAtEntry, generationAtEntry)) {
            core.keepVideoBatchLoadingForScope(scopeAtEntry)
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.storyboard.video.batch.video.follow.b06df085')
            }
        }

        if (state.stopRequested) {
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.storyboard.video.batch.video.follow.1658ca94')
            }
        }

        core.setVideoBatchTargetIds(storyboardIds)
        core.markPanelsGenerating(storyboardIds)

        const preferredChildIds = [
            ...new Set((chainChildTaskIds || []).map((id) => Number(id)).filter((id) => Number.isFinite(id) && id > 0))
        ]

        let working = workingPanels
            ? [...workingPanels]
            : core.applyPanelsGeneratingToLocal(
                  (getStore().formData.storyboardVideo.panels as StoryboardVideoPanel[]) || [],
                  pairs.map((p) => p.script),
                  true
              )
        onPanelsUpdate?.(working)
        const updateWorkingPanels = (next: StoryboardVideoPanel[]) => {
            working = next
            onPanelsUpdate?.(next)
        }

        if (preferredChildIds.length) {
            let lastTaskId: number | undefined
            let anyPartial = false
            let partialMessage: string | undefined
            const coveredStoryboardIds = new Set<number>()
            for (const childId of preferredChildIds) {
                if (state.stopRequested) {
                    return {
                        ok: false,
                        message: translateGlobal(
                            'components.supporting.utils.storyboard.video.batch.video.follow.1658ca94'
                        ),
                        taskId: lastTaskId
                    }
                }
                const childDetail = await fetchUserTaskDetailOnce(childId).catch(() => null)
                let childTargetIds = extractStoryboardIdsFromTaskSnapshot(childDetail?.inputSnapshot)
                const childPairs = childTargetIds.length
                    ? pairs.filter((pair) => childTargetIds.includes(pair.storyboardId))
                    : pairs
                const outcome = await followOngoingVideoGenerateTask(
                    childId,
                    childPairs,
                    updateWorkingPanels,
                    working,
                    {
                        ...(childTargetIds.length ? {targetStoryboardIds: childTargetIds} : {}),
                        deferBatchFinalize: options?.chainSubmissionFailed === true
                    }
                )
                if (!childTargetIds.length) {
                    const terminalDetail = await fetchUserTaskDetailOnce(childId).catch(() => null)
                    childTargetIds = extractStoryboardIdsFromTaskSnapshot(terminalDetail?.inputSnapshot)
                }
                for (const storyboardId of childTargetIds) coveredStoryboardIds.add(storyboardId)
                if (core.isVideoBatchOperationInterrupted(scopeAtEntry, generationAtEntry)) {
                    core.keepVideoBatchLoadingForScope(scopeAtEntry, {videoTaskId: childId})
                    return {
                        ok: false,
                        message: translateGlobal(
                            'components.supporting.utils.storyboard.video.batch.video.follow.b06df085'
                        ),
                        taskId: childId
                    }
                }
                lastTaskId = childId
                if (!outcome.ok) {
                    if (options?.chainSubmissionFailed) {
                        anyPartial = true
                        continue
                    }
                    return {
                        ok: false,
                        message: outcome.message,
                        taskId: childId,
                        coveredStoryboardIds
                    }
                }
                if (outcome.partial) {
                    anyPartial = true
                    partialMessage ||= outcome.message
                }
            }
            return {
                ok: true,
                taskId: lastTaskId,
                coveredStoryboardIds,
                ...(anyPartial
                    ? {
                          partial: true,
                          message:
                              partialMessage ||
                              translateGlobal(
                                  'components.supporting.utils.storyboard.video.batch.video.follow.d8633101'
                              )
                      }
                    : {})
            }
        }

        let ongoingVideoId = await resolveOngoingVideoGenerateTaskId(ctx, preferredVideoTaskIdAtEntry)
        if (ongoingVideoId == null) {
            for (let attempt = 0; attempt < 4 && ongoingVideoId == null; attempt++) {
                if (attempt > 0) await sleep(800)
                if (core.isVideoBatchOperationInterrupted(scopeAtEntry, generationAtEntry)) {
                    core.keepVideoBatchLoadingForScope(scopeAtEntry)
                    return {
                        ok: false,
                        message: translateGlobal(
                            'components.supporting.utils.storyboard.video.batch.video.follow.b06df085'
                        )
                    }
                }
                ongoingVideoId = await resolveOngoingVideoGenerateTaskId(ctx, preferredVideoTaskIdAtEntry)
            }
        }

        if (core.isVideoBatchOperationInterrupted(scopeAtEntry, generationAtEntry)) {
            core.keepVideoBatchLoadingForScope(scopeAtEntry)
            return {
                ok: false,
                message: translateGlobal('components.supporting.utils.storyboard.video.batch.video.follow.b06df085')
            }
        }

        if (ongoingVideoId != null) {
            const outcome = await followOngoingVideoGenerateTask(ongoingVideoId, pairs, updateWorkingPanels, working)
            if (core.isVideoBatchOperationInterrupted(scopeAtEntry, generationAtEntry)) {
                core.keepVideoBatchLoadingForScope(scopeAtEntry, {videoTaskId: ongoingVideoId})
                return {
                    ok: false,
                    message: translateGlobal('components.supporting.utils.storyboard.video.batch.video.follow.b06df085')
                }
            }
            return outcome.ok
                ? {
                      ok: true,
                      taskId: ongoingVideoId,
                      ...(outcome.partial ? {partial: true, message: outcome.message} : {})
                  }
                : {ok: false, message: outcome.message}
        }

        return {
            ok: false,
            message: translateGlobal('components.supporting.utils.storyboard.video.batch.video.follow.6edf0686')
        }
    }

    return {
        pickOngoingVideoGenerateTask,
        resolveOngoingVideoGenerateTaskId,
        followOngoingVideoGenerateTask,
        isBatchVideoGenerateTaskId,
        isPersistedModalVideoGenerateTaskId,
        shouldRestoreAsListBatchVideoTask,
        getPendingModalVideoTaskEntries,
        reconcileOngoingVideoGenerationTasks,
        followVideoGenerateAfterPrompt
    }
}
