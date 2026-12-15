import {applyCreationStoreScopeLiveGenFromRoute} from '@/hooks/use-creation-store-hydration'
import {parseServerStoryboardId} from '@/hooks/use-storyboard-workbench-mutations'
import {fetchUserTaskDetailOnce, normalizeTaskStatus} from '@/hooks/use-task-sse-follow'
import type {StoryboardPanel, StoryboardVideoPanel} from '@/types/creation'
import type {UserTaskRow} from '@/types/business-api'
import {
    shouldKeepVideoBatchLoadingAfterFollowMessage,
    shouldRestoreImageBatchSse
} from '@/utils/storyboard-image-batch-restore-gate'
import {hasPersistedStoryboardVideoBatchGenWork} from '@/utils/storyboard-list-bootstrap'
import type {StoryboardVideoBatchCore} from '@/utils/storyboard-video-batch-follow-core'
import type {StoryboardVideoBatchPromptFollow} from '@/utils/storyboard-video-batch-prompt-follow'
import {restoreStoryboardVideoPersistedFallback} from '@/utils/storyboard-video-batch-restore-persisted'
import {restoreStoryboardVideoPromptTarget} from '@/utils/storyboard-video-batch-restore-prompt'
import {resolveVideoBatchRestoreFollowTarget} from '@/utils/storyboard-video-batch-restore-target'
import {
    isOngoingVideoBatchUserTaskStatus,
    parseVideoBatchTaskId as parseTaskId,
    resolveModalVideoRestoreEntriesForTaskId,
    type StoryboardVideoBatchState
} from '@/utils/storyboard-video-batch-shared'
import type {StoryboardVideoBatchVideoFollow} from '@/utils/storyboard-video-batch-video-follow'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {beginFlowTaskListQuietWindow, endFlowTaskListQuietWindow} from '@/utils/user-task-list-flow-once'

export type StoryboardVideoBatchRestore = ReturnType<typeof createStoryboardVideoBatchRestore>

export function createStoryboardVideoBatchRestore(
    state: StoryboardVideoBatchState,
    core: StoryboardVideoBatchCore,
    promptFollow: StoryboardVideoBatchPromptFollow,
    videoFollow: StoryboardVideoBatchVideoFollow
) {
    const {getStore} = core

    async function restoreOngoingBatchIfNeeded(
        scriptPanels: StoryboardPanel[],
        videoPanels: StoryboardVideoPanel[],
        onPanelsUpdate: (panels: StoryboardVideoPanel[]) => void,
        options?: { discoverServerTasks?: boolean }
    ): Promise<void> {
        if (typeof window === 'undefined') return

        const safeOnPanelsUpdate = (next: StoryboardVideoPanel[]) => {
            core.emitVideoPanelsUpdateSafe(onPanelsUpdate, next, videoPanels)
        }

        applyCreationStoreScopeLiveGenFromRoute(getStore(), core.getRoute())
        core.applyImmediatePanelLoadingRestore(scriptPanels, videoPanels, {skipScopeHydrate: true})
        const synced = core.syncPanelsGeneratingUi(
            core.readLatestScriptPanels(scriptPanels),
            core.readLatestVideoPanels(videoPanels)
        )
        if (synced) safeOnPanelsUpdate(synced)

        const hasServerStoryboardIds = core
            .readLatestScriptPanels(scriptPanels)
            .some((panel) => parseServerStoryboardId(panel.id) != null)
        const hasRestoreIntent = shouldRestoreImageBatchSse({
            isGenerating:
                Boolean(getStore().isGeneratingStoryboardVideo) ||
                hasPersistedStoryboardVideoBatchGenWork(getStore(), core.getRoute()),
            following: false,
            hasServerStoryboardIds,
            hasActiveTaskId:
                parseTaskId(getStore().storyboardVideoBatchActivePromptTaskId) != null ||
                parseTaskId(getStore().storyboardVideoBatchActiveVideoTaskId) != null
        })
        if (!hasRestoreIntent && !options?.discoverServerTasks) return

        if (core.isVideoBatchFollowBusy()) return

        const scopeAtEntry = core.captureScope()
        if (state.restoreSessionInFlight) {
            return state.restoreSessionInFlight
        }

        const run = async () => {
            state.batchRunInFlight = true
            let quietProjectId: number | null = null
            try {
                applyCreationStoreScopeLiveGenFromRoute(getStore(), core.getRoute())

                const ctx = await resolveStoryScriptSaveContext(getStore(), core.getRoute())
                if (!ctx) return

                const gen = ++state.resumeFollowGeneration

                const preferredPromptId = getStore().storyboardVideoBatchActivePromptTaskId
                let preferredVideoIdEarly = getStore().storyboardVideoBatchActiveVideoTaskId
                let hasActiveTaskId =
                    parseTaskId(preferredPromptId) != null || parseTaskId(preferredVideoIdEarly) != null
                let hasPersistedBatchState =
                    getStore().isGeneratingStoryboardVideo ||
                    hasActiveTaskId ||
                    hasPersistedStoryboardVideoBatchGenWork(getStore(), core.getRoute())

                let pendingVideoTasksEarly = videoFollow.getPendingModalVideoTaskEntries()

                let tasks: UserTaskRow[] = []
                let taskListOk = true
                quietProjectId = ctx.projectId
                beginFlowTaskListQuietWindow(ctx.projectId)
                try {
                    tasks = await core.fetchProjectTaskListCached(ctx.projectId)
                } catch {
                    tasks = []
                    taskListOk = false
                }
                if (gen !== state.resumeFollowGeneration) return

                let liveScriptPanels = core.readLatestScriptPanels(scriptPanels)
                let liveVideoPanels = core.readLatestVideoPanels(videoPanels)
                let pairs = core.collectPairs(liveScriptPanels, liveVideoPanels)
                let storyboardIds = pairs.map((p) => p.storyboardId)

                if (taskListOk) {
                    await videoFollow.reconcileOngoingVideoGenerationTasks(tasks, pairs, scopeAtEntry)
                    if (gen !== state.resumeFollowGeneration || !core.matchesScope(scopeAtEntry)) return
                    preferredVideoIdEarly = getStore().storyboardVideoBatchActiveVideoTaskId
                    hasActiveTaskId =
                        parseTaskId(preferredPromptId) != null || parseTaskId(preferredVideoIdEarly) != null
                    hasPersistedBatchState =
                        getStore().isGeneratingStoryboardVideo ||
                        hasActiveTaskId ||
                        hasPersistedStoryboardVideoBatchGenWork(getStore(), core.getRoute())
                    pendingVideoTasksEarly = videoFollow.getPendingModalVideoTaskEntries()
                }

                const listOngoingVideoId = parseTaskId(
                    videoFollow.pickOngoingVideoGenerateTask(tasks, preferredVideoIdEarly)?.id
                )
                const listOngoingPromptId = parseTaskId(
                    promptFollow.pickOngoingVideoPromptBatchTask(tasks, preferredPromptId)?.id
                )

                const prefVideo = parseTaskId(preferredVideoIdEarly)
                let storeVideoTaskTrusted = false
                if (prefVideo != null) {
                    try {
                        const detail = await fetchUserTaskDetailOnce(prefVideo)
                        const st = normalizeTaskStatus(detail?.status ?? '')
                        storeVideoTaskTrusted =
                            Boolean(detail && isOngoingVideoBatchUserTaskStatus(st)) ||
                            (!detail && getStore().isGeneratingStoryboardVideo) ||
                            (Boolean(detail) && getStore().isGeneratingStoryboardVideo)
                    } catch {
                        storeVideoTaskTrusted =
                            getStore().isGeneratingStoryboardVideo || listOngoingVideoId == null
                    }
                }

                const prefPrompt = parseTaskId(preferredPromptId)
                let storePromptTaskTrusted = false
                if (prefPrompt != null) {
                    try {
                        const detail = await fetchUserTaskDetailOnce(prefPrompt)
                        storePromptTaskTrusted =
                            Boolean(detail) || getStore().isGeneratingStoryboardVideo || hasPersistedBatchState
                    } catch {
                        storePromptTaskTrusted =
                            getStore().isGeneratingStoryboardVideo || hasPersistedBatchState
                    }
                }
                if (gen !== state.resumeFollowGeneration) return

                const followTarget = resolveVideoBatchRestoreFollowTarget({
                    listOngoingVideoTaskId: listOngoingVideoId,
                    listOngoingPromptTaskId: listOngoingPromptId,
                    storeVideoTaskId: prefVideo,
                    storePromptTaskId: prefPrompt,
                    storeVideoTaskTrusted,
                    storePromptTaskTrusted
                })

                if (
                    !storyboardIds.length &&
                    !followTarget &&
                    !options?.discoverServerTasks &&
                    !shouldRestoreImageBatchSse({
                        isGenerating: Boolean(hasPersistedBatchState),
                        following: false,
                        hasActiveTaskId: hasActiveTaskId || hasPersistedBatchState
                    })
                ) {
                    return
                }

                if (followTarget?.kind === 'video') {
                    const ongoingVideoId = followTarget.taskId
                    if (!videoFollow.shouldRestoreAsListBatchVideoTask(ongoingVideoId)) {
                        const entries = resolveModalVideoRestoreEntriesForTaskId(
                            ongoingVideoId,
                            pairs,
                            getStore(),
                            core.getRoute()
                        )
                        if (entries.length) {
                            return
                        }
                    }
                    if (getStore().storyboardVideoBatchActiveVideoTaskId !== ongoingVideoId) {
                        core.syncActiveVideoTaskIdToStore(ongoingVideoId)
                    }
                    if (!getStore().isGeneratingStoryboardVideo) {
                        getStore().setGeneratingStoryboardVideo(true)
                        getStore().setStoryboardVideoBatchError(null)
                    }
                    liveScriptPanels = core.readLatestScriptPanels(liveScriptPanels)
                    liveVideoPanels = core.readLatestVideoPanels(liveVideoPanels)
                    pairs = core.collectPairs(liveScriptPanels, liveVideoPanels)
                    storyboardIds = pairs.map((p) => p.storyboardId)
                    core.applyImmediatePanelLoadingRestore(liveScriptPanels, liveVideoPanels, {
                        skipScopeHydrate: true
                    })
                    const working = core.applyPanelsGeneratingToLocal(liveVideoPanels, liveScriptPanels, true)
                    safeOnPanelsUpdate(working)
                    const batchTargetIds = core.getActiveBatchTargetIds()
                    const restorePairs =
                        batchTargetIds.length > 0
                            ? pairs.filter((p) => batchTargetIds.includes(p.storyboardId))
                            : pairs
                    const videoFollowOutcome = await videoFollow.followOngoingVideoGenerateTask(
                        ongoingVideoId,
                        restorePairs,
                        safeOnPanelsUpdate,
                        working.length ? working : liveVideoPanels
                    )
                    if (gen !== state.resumeFollowGeneration) {
                        core.keepVideoBatchLoadingForScope(scopeAtEntry, {videoTaskId: ongoingVideoId})
                        return
                    }
                    if (
                        !videoFollowOutcome.ok &&
                        shouldKeepVideoBatchLoadingAfterFollowMessage(videoFollowOutcome.message)
                    ) {
                        core.keepVideoBatchLoadingForScope(scopeAtEntry, {videoTaskId: ongoingVideoId})
                        return
                    }
                    if (!core.matchesScope(scopeAtEntry)) {
                        core.keepVideoBatchLoadingForScope(scopeAtEntry, {videoTaskId: ongoingVideoId})
                        return
                    }
                    if (!videoFollowOutcome.ok) {
                        core.abortVideoBatchUi(batchTargetIds.length ? batchTargetIds : storyboardIds)
                        return
                    }
                    core.finishVideoBatchUi(batchTargetIds.length ? batchTargetIds : storyboardIds)
                    return
                }

                const ongoingPromptId: number | null =
                    followTarget?.kind === 'prompt' ? followTarget.taskId : null

                if (ongoingPromptId != null) {
                    return restoreStoryboardVideoPromptTarget({
                        state,
                        core,
                        promptFollow,
                        videoFollow,
                        ctx,
                        gen,
                        ongoingPromptId,
                        liveScriptPanels,
                        liveVideoPanels,
                        pairs,
                        storyboardIds,
                        safeOnPanelsUpdate,
                        scopeAtEntry
                    })
                }

                const preferredVideoId = getStore().storyboardVideoBatchActiveVideoTaskId
                let ongoingVideoId: number | null = null
                const fallbackPrefVideo = parseTaskId(preferredVideoId)
                if (fallbackPrefVideo != null) {
                    try {
                        const detail = await fetchUserTaskDetailOnce(fallbackPrefVideo)
                        if (detail || getStore().isGeneratingStoryboardVideo) {
                            ongoingVideoId = fallbackPrefVideo
                        }
                    } catch {
                        if (getStore().isGeneratingStoryboardVideo) ongoingVideoId = fallbackPrefVideo
                    }
                }
                if (ongoingVideoId == null) {
                    const ongoingVideoTask = videoFollow.pickOngoingVideoGenerateTask(tasks, preferredVideoId)
                    ongoingVideoId = core.resolvePersistedTaskIdWhenListMiss(
                        parseTaskId(ongoingVideoTask?.id),
                        preferredVideoId,
                        taskListOk
                    )
                }

                if (ongoingVideoId != null) {
                    if (gen !== state.resumeFollowGeneration) return

                    liveScriptPanels = core.readLatestScriptPanels(liveScriptPanels)
                    liveVideoPanels = core.readLatestVideoPanels(liveVideoPanels)
                    pairs = core.collectPairs(liveScriptPanels, liveVideoPanels)
                    storyboardIds = pairs.map((p) => p.storyboardId)

                    if (!videoFollow.shouldRestoreAsListBatchVideoTask(ongoingVideoId)) {
                        const entries = resolveModalVideoRestoreEntriesForTaskId(
                            ongoingVideoId,
                            pairs,
                            getStore(),
                            core.getRoute()
                        )
                        if (!entries.length) return
                        return
                    }

                    if (getStore().storyboardVideoBatchActiveVideoTaskId !== ongoingVideoId) {
                        core.syncActiveVideoTaskIdToStore(ongoingVideoId)
                    }
                    if (!getStore().isGeneratingStoryboardVideo) {
                        getStore().setGeneratingStoryboardVideo(true)
                        getStore().setStoryboardVideoBatchError(null)
                    }
                    core.applyImmediatePanelLoadingRestore(liveScriptPanels, liveVideoPanels, {
                        skipScopeHydrate: true
                    })
                    const working = core.applyPanelsGeneratingToLocal(liveVideoPanels, liveScriptPanels, true)
                    safeOnPanelsUpdate(working)
                    const batchTargetIds = core.getActiveBatchTargetIds()
                    const restorePairs =
                        batchTargetIds.length > 0
                            ? pairs.filter((p) => batchTargetIds.includes(p.storyboardId))
                            : pairs
                    const videoFollowOutcome = await videoFollow.followOngoingVideoGenerateTask(
                        ongoingVideoId,
                        restorePairs,
                        safeOnPanelsUpdate,
                        working.length ? working : liveVideoPanels
                    )
                    if (gen !== state.resumeFollowGeneration) {
                        core.keepVideoBatchLoadingForScope(scopeAtEntry, {
                            promptTaskId: getStore().storyboardVideoBatchActivePromptTaskId,
                            videoTaskId: ongoingVideoId
                        })
                        return
                    }
                    if (
                        !videoFollowOutcome.ok &&
                        shouldKeepVideoBatchLoadingAfterFollowMessage(videoFollowOutcome.message)
                    ) {
                        core.keepVideoBatchLoadingForScope(scopeAtEntry, {
                            promptTaskId: getStore().storyboardVideoBatchActivePromptTaskId,
                            videoTaskId: ongoingVideoId
                        })
                        return
                    }
                    if (!core.matchesScope(scopeAtEntry)) {
                        core.keepVideoBatchLoadingForScope(scopeAtEntry, {
                            promptTaskId: getStore().storyboardVideoBatchActivePromptTaskId,
                            videoTaskId: ongoingVideoId
                        })
                        return
                    }
                    if (!videoFollowOutcome.ok) {
                        core.abortVideoBatchUi(batchTargetIds.length ? batchTargetIds : storyboardIds)
                        return
                    }
                    core.finishVideoBatchUi(batchTargetIds.length ? batchTargetIds : storyboardIds)
                    return
                }

                return restoreStoryboardVideoPersistedFallback({
                    state,
                    core,
                    promptFollow,
                    videoFollow,
                    ctx,
                    gen,
                    taskListOk,
                    pendingVideoTasksEarly,
                    liveScriptPanels,
                    liveVideoPanels,
                    pairs,
                    storyboardIds,
                    safeOnPanelsUpdate,
                    scopeAtEntry
                })
            } finally {
                if (quietProjectId != null) endFlowTaskListQuietWindow(quietProjectId)
                state.batchRunInFlight = false
                state.followIdleBarrier.notifyStateChange()
            }
        }

        const pending = run()
        const owner = pending.finally(() => {
            state.restoreSessionInFlight = null
        })
        state.restoreSessionInFlight = owner
        return owner
    }

    return {
        restoreOngoingBatchIfNeeded
    }
}
