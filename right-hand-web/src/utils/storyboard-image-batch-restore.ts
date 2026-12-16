import {translate as translateGlobal} from '@/locales'
import {captureCreationLiveGenScope, matchesCreationLiveGenScope} from '@/hooks/use-creation-live-gen-scope-guard'
import {resolveCurrentStep4LiveGenScopeBlobs} from '@/hooks/use-creation-store-hydration'
import {getRouteLikeSnapshot} from '@/hooks/use-route-like'
import {parseServerStoryboardId} from '@/hooks/use-storyboard-workbench-mutations'
import {
    fetchUserTaskDetailOnce,
    isTerminalTaskStatus,
    isUserTaskTerminal,
    normalizeTaskStatus,
    resolveUserTaskTerminalOutcome
} from '@/hooks/use-task-sse-follow'
import type {StoryboardPanel} from '@/types/creation'
import type {UserTaskRow} from '@/types/business-api'
import type {StoryboardImageBatchCore} from '@/utils/storyboard-image-batch-follow-core'
import type {StoryboardImageBatchPromptFollow} from '@/utils/storyboard-image-batch-prompt-follow'
import {
    resolveImageBatchLoadingTargetIds,
    shouldRestoreImageBatchSse
} from '@/utils/storyboard-image-batch-restore-gate'
import {
    isOngoingImageBatchTaskStatus,
    parseImageBatchTaskId as parseTaskId,
    type StoryboardImageBatchState,
    type StoryboardPromptBatchFollowResult
} from '@/utils/storyboard-image-batch-shared'
import {hasPersistedStoryboardImageBatchGenWork} from '@/utils/storyboard-list-bootstrap'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {shouldKeepImageBatchLoadingAfterFollowMessage} from '@/utils/task-sse-silent-disconnect'
import {beginFlowTaskListQuietWindow, endFlowTaskListQuietWindow} from '@/utils/user-task-list-flow-once'

export function createStoryboardImageBatchRestore(
    state: StoryboardImageBatchState,
    core: StoryboardImageBatchCore,
    follow: StoryboardImageBatchPromptFollow
) {
    const {getStore} = core

    async function restoreOngoingBatchIfNeeded(
        currentPanels: StoryboardPanel[],
        onPanelsUpdate: (panels: StoryboardPanel[]) => void,
        options?: {discoverServerTasks?: boolean}
    ): Promise<void> {
        if (typeof window === 'undefined') return

        if (
            state.batchSseFollowInFlight ||
            state.batchRunInFlight ||
            state.followInFlight != null ||
            state.imageFollowInFlight != null
        ) {
            return
        }
        if (state.restoreSessionInFlight) {
            return state.restoreSessionInFlight
        }

        core.applyImmediatePanelLoadingRestore(currentPanels)
        const hasServerStoryboardIds = currentPanels.some((panel) => parseServerStoryboardId(panel.id) != null)
        const hasRestoreIntent = shouldRestoreImageBatchSse({
            isGenerating:
                Boolean(getStore().isGeneratingStoryboardImageBatch) ||
                hasPersistedStoryboardImageBatchGenWork(getStore(), getRouteLikeSnapshot()),
            following: false,
            hasServerStoryboardIds,
            hasActiveTaskId:
                parseTaskId(getStore().storyboardImageBatchActiveTaskId) != null ||
                parseTaskId(getStore().storyboardImageBatchActiveImageTaskId) != null
        })
        if (!hasRestoreIntent && !options?.discoverServerTasks) return

        if (
            state.batchSseFollowInFlight ||
            state.batchRunInFlight ||
            state.followInFlight != null ||
            state.imageFollowInFlight != null
        ) {
            return
        }

        const scopeAtEntry = captureCreationLiveGenScope()

        const run = async () => {
            const ctx = await resolveStoryScriptSaveContext(getStore(), getRouteLikeSnapshot())
            if (!ctx) return

            const gen = ++state.resumeFollowGeneration
            beginFlowTaskListQuietWindow(ctx.projectId)
            try {
                const storyboardIds = currentPanels
                    .map((p) => parseServerStoryboardId(p.id))
                    .filter((id): id is number => id != null)

                let tasks: UserTaskRow[] = []
                let taskListOk = true
                try {
                    tasks = await core.fetchRecentProjectTasks(ctx.projectId)
                } catch {
                    taskListOk = false
                }
                if (gen !== state.resumeFollowGeneration) return
                if (taskListOk) {
                    await core.reconcileOngoingImageGenerationTasks(tasks, currentPanels, scopeAtEntry)
                    if (gen !== state.resumeFollowGeneration || !matchesCreationLiveGenScope(scopeAtEntry)) {
                        return
                    }
                }

                const preferredId = getStore().storyboardImageBatchActiveTaskId
                const preferredImageIdEarly = getStore().storyboardImageBatchActiveImageTaskId
                const prefPromptId = parseTaskId(preferredId)
                const prefImageIdEarly = parseTaskId(preferredImageIdEarly)
                const hasActiveBatchTaskId = prefPromptId != null || prefImageIdEarly != null

                if (
                    !storyboardIds.length &&
                    !options?.discoverServerTasks &&
                    !shouldRestoreImageBatchSse({
                        isGenerating: Boolean(getStore().isGeneratingStoryboardImageBatch),
                        following: false,
                        hasActiveTaskId: hasActiveBatchTaskId
                    })
                ) {
                    return
                }

                let ongoingId: number | null = null

                if (prefPromptId) {
                    let detail = null
                    try {
                        detail = await fetchUserTaskDetailOnce(prefPromptId)
                    } catch {}
                    if (gen !== state.resumeFollowGeneration) return
                    if (
                        detail &&
                        (isOngoingImageBatchTaskStatus(normalizeTaskStatus(detail.status)) ||
                            isTerminalTaskStatus(detail.status))
                    ) {
                        ongoingId = prefPromptId
                    } else if (!detail && getStore().isGeneratingStoryboardImageBatch && prefPromptId) {
                        ongoingId = prefPromptId
                    }
                }

                if (ongoingId == null) {
                    ongoingId = parseTaskId(follow.pickOngoingImagePromptBatchTask(tasks, preferredId)?.id)
                }

                if (ongoingId == null && prefPromptId && getStore().isGeneratingStoryboardImageBatch) {
                    ongoingId = prefPromptId
                }

                if (gen !== state.resumeFollowGeneration) return

                core.applyImmediatePanelLoadingRestore(currentPanels)

                if (ongoingId != null) {
                    if (gen !== state.resumeFollowGeneration) return
                    getStore().setStoryboardImageBatchGenerating(true)
                    const restoreLoadingTargets = resolveImageBatchLoadingTargetIds(
                        core.getActiveImageBatchTargetIdsLocal(),
                        storyboardIds
                    )
                    core.ensureImageBatchLoadingUi(restoreLoadingTargets, currentPanels)

                    let promptOutcome: StoryboardPromptBatchFollowResult
                    const promptAlreadyTerminal = await isUserTaskTerminal(ongoingId)
                    if (promptAlreadyTerminal) {
                        core.syncActiveTaskIdToStore(null)
                        const resolved = await resolveUserTaskTerminalOutcome(ongoingId)
                        if (resolved.kind === 'succeeded') {
                            promptOutcome = {
                                ok: true,
                                chainChildTaskIds: await follow.resolveChainChildTaskIdsForPromptTask(ongoingId)
                            }
                        } else if (resolved.kind === 'partial_failed') {
                            promptOutcome = {
                                ok: false,
                                partial: true,
                                message: translateGlobal(
                                    'components.supporting.utils.storyboard.image.batch.restore.03922552'
                                ),
                                chainChildTaskIds: await follow.resolveChainChildTaskIdsForPromptTask(ongoingId)
                            }
                        } else if (resolved.kind === 'cancelled') {
                            promptOutcome = {
                                ok: false,
                                message:
                                    resolved.message ||
                                    translateGlobal(
                                        'components.supporting.utils.storyboard.image.batch.restore.44e60ec3'
                                    )
                            }
                        } else if (resolved.kind === 'failed') {
                            promptOutcome = {
                                ok: false,
                                message:
                                    resolved.errorMessage ||
                                    translateGlobal(
                                        'components.supporting.utils.storyboard.image.batch.restore.9529243d'
                                    )
                            }
                        } else {
                            promptOutcome = {
                                ok: false,
                                message: translateGlobal(
                                    'components.supporting.utils.storyboard.image.batch.restore.9529243d'
                                )
                            }
                        }
                    } else {
                        promptOutcome = await follow.followPromptTask(ongoingId, storyboardIds)
                    }
                    if (gen !== state.resumeFollowGeneration) {
                        core.keepLoadingAfterFollowInterrupt(scopeAtEntry, storyboardIds, currentPanels, {
                            promptTaskId: ongoingId
                        })
                        return
                    }

                    let workingPanels = currentPanels
                    let backgroundStillRunning = shouldKeepImageBatchLoadingAfterFollowMessage(promptOutcome.message)
                    if (promptOutcome.ok || promptOutcome.partial) {
                        try {
                            workingPanels = await core.refreshPanelsFromApi()
                            onPanelsUpdate(workingPanels)
                        } catch {}
                        const batchTargetIds = core.getActiveImageBatchTargetIdsLocal()
                        const imageTargets = resolveImageBatchLoadingTargetIds(
                            batchTargetIds.length
                                ? batchTargetIds
                                : core.resolveBatchImageTargets(workingPanels, storyboardIds, false),
                            storyboardIds
                        )
                        const imageOutcome = await follow.followImageGenerateAfterPrompt(
                            imageTargets,
                            storyboardIds,
                            workingPanels,
                            promptOutcome.chainChildTaskIds
                        )
                        if (gen !== state.resumeFollowGeneration) {
                            core.keepLoadingAfterFollowInterrupt(scopeAtEntry, storyboardIds, workingPanels, {
                                promptTaskId: ongoingId
                            })
                            return
                        }
                        if (imageOutcome.ok && imageOutcome.panels) {
                            workingPanels = imageOutcome.panels
                            onPanelsUpdate(workingPanels)
                        }
                        backgroundStillRunning = shouldKeepImageBatchLoadingAfterFollowMessage(imageOutcome.message)
                    }

                    if (backgroundStillRunning || !matchesCreationLiveGenScope(scopeAtEntry)) {
                        core.keepLoadingAfterFollowInterrupt(scopeAtEntry, storyboardIds, workingPanels, {
                            promptTaskId: ongoingId
                        })
                        return
                    }

                    getStore().setStoryboardImageBatchGenerating(false)
                    core.clearPanelGeneratingStatuses(storyboardIds)
                    core.clearImageBatchTargetIds()
                    return
                }

                const preferredImageId = getStore().storyboardImageBatchActiveImageTaskId
                const prefImageId = parseTaskId(preferredImageId)
                let ongoingImageId: number | null = null

                if (prefImageId) {
                    const detail = await fetchUserTaskDetailOnce(prefImageId)
                    if (gen !== state.resumeFollowGeneration) return
                    if (detail && isOngoingImageBatchTaskStatus(normalizeTaskStatus(detail.status))) {
                        ongoingImageId = prefImageId
                    } else if (detail && isTerminalTaskStatus(detail.status)) {
                        ongoingImageId = prefImageId
                    } else if (!detail && getStore().isGeneratingStoryboardImageBatch) {
                        ongoingImageId = prefImageId
                    }
                }

                if (ongoingImageId == null) {
                    if (!tasks.length && taskListOk) {
                        try {
                            tasks = await core.fetchRecentProjectTasks(ctx.projectId)
                        } catch {
                            tasks = []
                            taskListOk = false
                        }
                        if (gen !== state.resumeFollowGeneration) return
                    }
                    ongoingImageId = parseTaskId(follow.pickOngoingImageGenerateTask(tasks, preferredImageId)?.id)
                }

                if (!ongoingImageId && taskListOk && prefImageId) {
                    const detail = await fetchUserTaskDetailOnce(prefImageId)
                    if (gen !== state.resumeFollowGeneration) return
                    if (detail && isOngoingImageBatchTaskStatus(normalizeTaskStatus(detail.status))) {
                        ongoingImageId = prefImageId
                    } else if (detail && isTerminalTaskStatus(detail.status)) {
                        ongoingImageId = prefImageId
                    }
                }

                if (ongoingImageId == null && prefImageId && getStore().isGeneratingStoryboardImageBatch) {
                    ongoingImageId = prefImageId
                }

                if (ongoingImageId != null) {
                    if (gen !== state.resumeFollowGeneration) return
                    if (core.isModalOwnedStoryboardImageTaskId(ongoingImageId)) {
                        if (getStore().isGeneratingStoryboardImageBatch) {
                            getStore().setStoryboardImageBatchGenerating(false)
                        }
                        return
                    }
                    getStore().setStoryboardImageBatchGenerating(true)
                    core.applyImmediatePanelLoadingRestore(currentPanels)
                    const batchTargetIds = core.getActiveImageBatchTargetIdsLocal()
                    const imageTargets =
                        batchTargetIds.length > 0
                            ? batchTargetIds
                            : core.resolveBatchImageTargets(currentPanels, storyboardIds, false)

                    const imageAlreadyTerminal = await isUserTaskTerminal(ongoingImageId)
                    if (imageAlreadyTerminal) {
                        core.syncActiveImageTaskIdToStore(null)
                        const resolved = await resolveUserTaskTerminalOutcome(ongoingImageId)
                        if (resolved.kind === 'succeeded' || resolved.kind === 'partial_failed') {
                            const finalizedPanels = await core.finalizeBatchPanelsAfterImageGen(
                                ctx,
                                imageTargets.length ? imageTargets : storyboardIds
                            )
                            onPanelsUpdate(finalizedPanels)
                            getStore().setStoryboardImageBatchProgress(
                                imageTargets.length || storyboardIds.length,
                                imageTargets.length || storyboardIds.length
                            )
                        } else {
                            core.clearPanelGeneratingStatuses(storyboardIds)
                        }
                        getStore().setStoryboardImageBatchGenerating(false)
                        core.clearPanelGeneratingStatuses(core.getActiveImageBatchTargetIdsLocal())
                        core.clearImageBatchTargetIds()
                        return
                    }

                    const imageFollowOutcome = await follow.followOngoingImageGenerateTask(
                        ongoingImageId,
                        storyboardIds,
                        imageTargets.length ? imageTargets : storyboardIds
                    )
                    if (gen !== state.resumeFollowGeneration) {
                        core.keepLoadingAfterFollowInterrupt(scopeAtEntry, storyboardIds, currentPanels, {
                            imageTaskId: ongoingImageId
                        })
                        return
                    }
                    if (imageFollowOutcome.panels) {
                        onPanelsUpdate(imageFollowOutcome.panels)
                    }
                    if (
                        !imageFollowOutcome.ok &&
                        shouldKeepImageBatchLoadingAfterFollowMessage(imageFollowOutcome.message)
                    ) {
                        core.keepLoadingAfterFollowInterrupt(scopeAtEntry, storyboardIds, currentPanels, {
                            imageTaskId: ongoingImageId
                        })
                        return
                    }
                    if (!matchesCreationLiveGenScope(scopeAtEntry)) {
                        core.keepLoadingAfterFollowInterrupt(scopeAtEntry, storyboardIds, currentPanels, {
                            imageTaskId: ongoingImageId
                        })
                        return
                    }
                    getStore().setStoryboardImageBatchGenerating(false)
                    core.clearPanelGeneratingStatuses(core.getActiveImageBatchTargetIdsLocal())
                    core.clearImageBatchTargetIds()
                    return
                }

                const persistedGenerating = Object.entries(
                    getStore().storyboardPanelImageGenStatusByStoryboardId
                ).filter(([, st]) => st === 'generating')

                const pendingImageTasks: Array<[string, {taskId: number; sceneIdx: number}]> = []
                const seenPendingSids = new Set<string>()
                for (const {blob} of resolveCurrentStep4LiveGenScopeBlobs(getStore(), getRouteLikeSnapshot())) {
                    for (const [sidRaw, snap] of Object.entries(blob.storyboardImageGenTasksByStoryboardId || {})) {
                        if (seenPendingSids.has(sidRaw)) continue
                        seenPendingSids.add(sidRaw)
                        pendingImageTasks.push([sidRaw, snap as {taskId: number; sceneIdx: number}])
                    }
                }

                if (!persistedGenerating.length && !pendingImageTasks.length) {
                    if (getStore().isGeneratingStoryboardImageBatch) {
                        const promptTid = parseTaskId(getStore().storyboardImageBatchActiveTaskId)
                        const imageTid = parseTaskId(getStore().storyboardImageBatchActiveImageTaskId)
                        if (promptTid || imageTid) {
                            core.applyImmediatePanelLoadingRestore(currentPanels, {skipScopeHydrate: true})
                            if (promptTid) {
                                getStore().setStoryboardImageBatchGenerating(true)
                                core.ensureImageBatchLoadingUi(
                                    core.keepLoadingTargetsForStoryboards(storyboardIds),
                                    currentPanels
                                )
                                if (gen !== state.resumeFollowGeneration) return
                                await follow.followPromptTask(promptTid, storyboardIds)
                                return
                            }
                            if (imageTid && !core.isModalOwnedStoryboardImageTaskId(imageTid)) {
                                getStore().setStoryboardImageBatchGenerating(true)
                                const targets = core.keepLoadingTargetsForStoryboards(storyboardIds)
                                core.ensureImageBatchLoadingUi(targets, currentPanels)
                                if (gen !== state.resumeFollowGeneration) return
                                await follow.followOngoingImageGenerateTask(imageTid, storyboardIds, targets)
                                return
                            }
                        }
                        if (!taskListOk) {
                            core.ensureBatchPanelLoadingUi(currentPanels)
                            return
                        }
                        const flatHasBatchWork =
                            getStore().storyboardImageBatchTargetStoryboardIds.length > 0 ||
                            getStore().storyboardImageBatchActiveImageTaskId != null ||
                            state.batchRunInFlight
                        if (
                            hasPersistedStoryboardImageBatchGenWork(getStore(), getRouteLikeSnapshot()) ||
                            flatHasBatchWork
                        ) {
                            core.applyImmediatePanelLoadingRestore(currentPanels, {skipScopeHydrate: true})
                            return
                        }
                        core.stopImageBatchGeneration()
                    }
                    return
                }

                if (pendingImageTasks.length) {
                    return
                }

                if (persistedGenerating.length) {
                    core.applyImmediatePanelLoadingRestore(currentPanels, {
                        skipScopeHydrate: state.batchRunInFlight
                    })
                    return
                }
            } finally {
                endFlowTaskListQuietWindow(ctx.projectId)
            }
        }

        const pending = run()
        const owner = pending.finally(() => {
            state.restoreSessionInFlight = null
        })
        state.restoreSessionInFlight = owner
        return owner
    }

    return {restoreOngoingBatchIfNeeded}
}
