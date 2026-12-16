import {translate as translateGlobal} from '@/locales'
import {captureCreationLiveGenScope, matchesCreationLiveGenScope} from '@/hooks/use-creation-live-gen-scope-guard'
import {getRouteLikeSnapshot} from '@/hooks/use-route-like'
import {fetchUserTaskDetailOnce, isTerminalTaskStatus, normalizeTaskStatus} from '@/hooks/use-task-sse-follow'
import {useCreationStore} from '@/stores/canvas/creation'
import type {StoryboardPanel} from '@/types/creation'
import type {UserTaskRow} from '@/types/business-api'
import {stripStoryboardScriptSkeletonPanels} from '@/utils/storyboard-panel-map'
import {
    applyStoryboardScriptFailedOutcome,
    applyStoryboardScriptPartialFailedOutcome,
    applyStoryboardScriptSuccessOutcome,
    isOngoingStoryboardScriptTaskStatus,
    parseStoryboardScriptTaskId as parseTaskId,
    pickOngoingStoryboardScriptTask,
    refreshStoryboardScriptPanelsFromApi as refreshPanelsFromApi,
    safeParseResultData
} from '@/utils/storyboard-script-batch-track'
import {includesLocalizedText} from '@/utils/localized-text-match'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {
    formatPartialFailedMessage,
    isUserTaskStatusPartialFailed,
    parseTaskPartialFailedData
} from '@/utils/task-partial-failed'
import {
    beginFlowTaskListQuietWindow,
    endFlowTaskListQuietWindow,
    fetchFlowUserTaskList,
    filterUserTaskRowsForEpisode
} from '@/utils/user-task-list-flow-once'

export interface StoryboardScriptRestoreRuntime {
    getStore: () => ReturnType<typeof useCreationStore.getState>
    getRestoreSessionInFlight: () => Promise<void> | null
    setRestoreSessionInFlight: (pending: Promise<void> | null) => void
    nextResumeFollowGeneration: () => number
    getResumeFollowGeneration: () => number
    hasCurrentFollow: () => boolean
    activeTaskId: {value: number | null}
    isTaskFollowPaused: (taskId: number) => boolean
    followExistingTask: (
        taskId: number,
        currentPanels: StoryboardPanel[],
        options?: {progressTotalHint?: number; startDetail?: import('@/types/business-api').UserTaskDetailData | null}
    ) => Promise<{ok: boolean; panels: StoryboardPanel[]; message?: string}>
    syncActiveTaskIdToStore: (taskId: number | null) => void
    getStopRequested: () => boolean
}

export async function restoreOngoingGenerationIfNeeded(
    runtime: StoryboardScriptRestoreRuntime,
    currentPanels: StoryboardPanel[],
    onPanelsUpdate: (panels: StoryboardPanel[]) => void,
    onShowGeneratingSkeleton: () => void
): Promise<void> {
    if (typeof window === 'undefined') return
    if (runtime.getRestoreSessionInFlight()) {
        await runtime.getRestoreSessionInFlight()
        return
    }

    const pending = (async () => {
        const routeSnap = getRouteLikeSnapshot()
        const routeCtx = captureCreationLiveGenScope()
        const ctx = await resolveStoryScriptSaveContext(runtime.getStore(), routeSnap)
        if (!ctx || !matchesCreationLiveGenScope(routeCtx) || runtime.hasCurrentFollow()) return

        const gen = runtime.nextResumeFollowGeneration()
        const isCurrent = () => gen === runtime.getResumeFollowGeneration() && matchesCreationLiveGenScope(routeCtx)
        beginFlowTaskListQuietWindow(ctx.projectId)
        try {
            let tasks: UserTaskRow[] = []
            let taskListOk = true
            try {
                tasks = filterUserTaskRowsForEpisode(
                    await fetchFlowUserTaskList(ctx.projectId, {intent: 'read'}),
                    ctx.episodeId
                )
            } catch {
                tasks = []
                taskListOk = false
            }
            if (!isCurrent() || runtime.hasCurrentFollow()) return

            const preferredId = runtime.getStore().storyboardScriptActiveTaskId
            const ongoingTask = pickOngoingStoryboardScriptTask(tasks, preferredId)
            const ongoingId = parseTaskId(ongoingTask?.id)

            const prefId = parseTaskId(preferredId)
            if (prefId && !runtime.isTaskFollowPaused(prefId) && runtime.activeTaskId.value !== prefId) {
                const prefTask = tasks.find((t) => Number(t.id) === prefId)
                if (prefTask && isUserTaskStatusPartialFailed(prefTask.status)) {
                    let panels = currentPanels
                    try {
                        panels = await refreshPanelsFromApi(isCurrent)
                    } catch {}
                    if (gen !== runtime.getResumeFollowGeneration()) return
                    if (!matchesCreationLiveGenScope(routeCtx)) return
                    onPanelsUpdate(panels)
                    runtime.syncActiveTaskIdToStore(prefId)
                    const parsed = parseTaskPartialFailedData(
                        prefTask.resultData ? safeParseResultData(prefTask.resultData) : null
                    )
                    applyStoryboardScriptPartialFailedOutcome(
                        prefId,
                        formatPartialFailedMessage(
                            parsed,
                            prefTask.errorMessage ||
                                translateGlobal(
                                    'components.supporting.hooks.storyboard.script.generation.restore.622836f1'
                                )
                        ),
                        parsed,
                        panels
                    )
                    return
                }
            }

            if (ongoingId && !runtime.isTaskFollowPaused(ongoingId)) {
                if (!runtime.getStore().isGeneratingStoryboard) {
                    runtime.getStore().setStoryboardGenerating(true)
                    runtime.getStore().setStoryboardError(null)
                }
                if (!stripStoryboardScriptSkeletonPanels(currentPanels).length) {
                    onShowGeneratingSkeleton()
                }

                const result = await runtime.followExistingTask(ongoingId, currentPanels, {
                    progressTotalHint: Number((ongoingTask as {totalBatches?: number})?.totalBatches) || undefined
                })
                if (gen !== runtime.getResumeFollowGeneration()) return
                if (!matchesCreationLiveGenScope(routeCtx)) return

                onPanelsUpdate(result.panels)
                if (result.ok) {
                    applyStoryboardScriptSuccessOutcome()
                } else if (!runtime.getStopRequested()) {
                    if (
                        includesLocalizedText(
                            result.message,
                            'components.supporting.hooks.storyboard.script.generation.restore.partial_success'
                        ) ||
                        includesLocalizedText(
                            result.message,
                            'components.supporting.hooks.storyboard.script.generation.restore.continuation_running'
                        )
                    ) {
                    } else if (
                        includesLocalizedText(
                            result.message,
                            'components.supporting.hooks.storyboard.script.generation.restore.background_running'
                        )
                    ) {
                    } else {
                        applyStoryboardScriptFailedOutcome(
                            result.message ||
                                translateGlobal(
                                    'components.supporting.hooks.storyboard.script.generation.restore.4ca22df3'
                                ),
                            result.panels
                        )
                    }
                }

                return
            }

            if (prefId && !runtime.isTaskFollowPaused(prefId)) {
                const detail = await fetchUserTaskDetailOnce(prefId)
                if (gen !== runtime.getResumeFollowGeneration()) return
                if (!matchesCreationLiveGenScope(routeCtx)) return
                const detailStatus = normalizeTaskStatus(detail?.status)

                if (
                    detail &&
                    (isOngoingStoryboardScriptTaskStatus(detailStatus) || isTerminalTaskStatus(detailStatus))
                ) {
                    if (!runtime.getStore().isGeneratingStoryboard) {
                        runtime.getStore().setStoryboardGenerating(true)
                        runtime.getStore().setStoryboardError(null)
                    }
                    if (!stripStoryboardScriptSkeletonPanels(currentPanels).length) {
                        onShowGeneratingSkeleton()
                    }
                    const result = await runtime.followExistingTask(prefId, currentPanels, {startDetail: detail})
                    if (gen !== runtime.getResumeFollowGeneration()) return
                    if (!matchesCreationLiveGenScope(routeCtx)) return
                    onPanelsUpdate(result.panels)
                    if (result.ok) {
                        applyStoryboardScriptSuccessOutcome()
                    } else if (!runtime.getStopRequested()) {
                        if (
                            includesLocalizedText(
                                result.message,
                                'components.supporting.hooks.storyboard.script.generation.restore.partial_success'
                            ) ||
                            includesLocalizedText(
                                result.message,
                                'components.supporting.hooks.storyboard.script.generation.restore.continuation_running'
                            )
                        ) {
                        } else if (
                            includesLocalizedText(
                                result.message,
                                'components.supporting.hooks.storyboard.script.generation.restore.background_running'
                            )
                        ) {
                        } else {
                            applyStoryboardScriptFailedOutcome(
                                result.message ||
                                    translateGlobal(
                                        'components.supporting.hooks.storyboard.script.generation.restore.4ca22df3'
                                    ),
                                result.panels
                            )
                        }
                    }
                    return
                }
            }

            if (!taskListOk) return

            if (runtime.getStore().isGeneratingStoryboard || preferredId) {
                if (matchesCreationLiveGenScope(routeCtx)) {
                    if (runtime.getStore().isGeneratingStoryboard && !prefId && !ongoingId) {
                        return
                    }
                    runtime.getStore().stopStoryboardGeneration()
                }
            }
        } finally {
            endFlowTaskListQuietWindow(ctx.projectId)
        }
    })()

    runtime.setRestoreSessionInFlight(pending)
    try {
        await pending
    } finally {
        if (runtime.getRestoreSessionInFlight() === pending) runtime.setRestoreSessionInFlight(null)
    }
}
