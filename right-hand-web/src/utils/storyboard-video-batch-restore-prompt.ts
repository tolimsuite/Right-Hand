import type {StoryboardPanel, StoryboardVideoPanel} from '@/types/creation'
import {shouldKeepVideoBatchLoadingAfterFollowMessage} from '@/utils/storyboard-image-batch-restore-gate'
import type {StoryboardVideoBatchCore} from '@/utils/storyboard-video-batch-follow-core'
import type {StoryboardVideoBatchPromptFollow} from '@/utils/storyboard-video-batch-prompt-follow'
import type {StoryboardVideoBatchState} from '@/utils/storyboard-video-batch-shared'
import type {StoryboardVideoBatchVideoFollow} from '@/utils/storyboard-video-batch-video-follow'
import {excludeCoveredStoryboardIds} from '@/utils/storyboard-video-chain-failure'

interface RestoreSharedInput {
    state: StoryboardVideoBatchState
    core: StoryboardVideoBatchCore
    promptFollow: StoryboardVideoBatchPromptFollow
    videoFollow: StoryboardVideoBatchVideoFollow
    ctx: { projectId: number; episodeId: number }
    gen: number
    liveScriptPanels: StoryboardPanel[]
    liveVideoPanels: StoryboardVideoPanel[]
    pairs: ReturnType<StoryboardVideoBatchCore['collectPairs']>
    storyboardIds: number[]
    safeOnPanelsUpdate: (panels: StoryboardVideoPanel[]) => void
    scopeAtEntry: ReturnType<StoryboardVideoBatchCore['captureScope']>
}

interface RestorePromptTargetInput extends RestoreSharedInput {
    ongoingPromptId: number
}

export async function restoreStoryboardVideoPromptTarget(
    input: RestorePromptTargetInput
): Promise<void> {
    const {
        state,
        core,
        promptFollow,
        videoFollow,
        ctx,
        gen,
        ongoingPromptId,
        safeOnPanelsUpdate,
        scopeAtEntry
    } = input
    const {getStore} = core
    let {
        liveScriptPanels,
        liveVideoPanels,
        pairs,
        storyboardIds
    } = input

    if (gen !== state.resumeFollowGeneration) return
    if (!getStore().isGeneratingStoryboardVideo) {
        getStore().setGeneratingStoryboardVideo(true)
        getStore().setStoryboardVideoBatchError(null)
    }

    const batchTargetIds = core.getActiveBatchTargetIds()

    const promptAlreadyTerminal = await promptFollow.isPromptBatchTaskTerminal(
        ongoingPromptId
    )
    const promptTargets = batchTargetIds.length ? batchTargetIds : storyboardIds
    const promptOutcome = await promptFollow.followPromptTask(ongoingPromptId, promptTargets)
    if (gen !== state.resumeFollowGeneration) {
        core.keepVideoBatchLoadingForScope(scopeAtEntry, {
            promptTaskId: ongoingPromptId,
            videoTaskId: getStore().storyboardVideoBatchActiveVideoTaskId
        })
        return
    }

    if (
        !promptOutcome.ok &&
        !promptOutcome.partial &&
        !promptOutcome.chainChildTaskIds?.length
    ) {
        if (shouldKeepVideoBatchLoadingAfterFollowMessage(promptOutcome.message)) {
            core.keepVideoBatchLoadingForScope(scopeAtEntry, {
                promptTaskId: ongoingPromptId,
                videoTaskId: getStore().storyboardVideoBatchActiveVideoTaskId
            })
            return
        }
        if (promptOutcome.chainFailed) {
            liveScriptPanels = core.readLatestScriptPanels(liveScriptPanels)
            liveVideoPanels = core.readLatestVideoPanels(liveVideoPanels)
            core.finalizePromptChainFailureUi({
                message: promptOutcome.message,
                scriptPanels: liveScriptPanels,
                videoPanels: liveVideoPanels,
                targetStoryboardIds: promptTargets,
                onPanelsUpdate: safeOnPanelsUpdate
            })
            return
        }
        core.abortVideoBatchUi(batchTargetIds.length ? batchTargetIds : storyboardIds)
        return
    }

    const ongoingVideoId = promptOutcome.chainFailed
        ? null
        : await videoFollow.resolveOngoingVideoGenerateTaskId(
            ctx,
            getStore().storyboardVideoBatchActiveVideoTaskId
        )

    if (promptAlreadyTerminal && ongoingVideoId != null) {
        core.syncActivePromptTaskIdToStore(null)
    }

    const restoreTargetIds = batchTargetIds.length ? batchTargetIds : storyboardIds
    let chainCoveredStoryboardIds: Set<number> | undefined
    if (ongoingVideoId != null) {
        liveScriptPanels = core.readLatestScriptPanels(liveScriptPanels)
        liveVideoPanels = core.readLatestVideoPanels(liveVideoPanels)
        pairs = core.collectPairs(liveScriptPanels, liveVideoPanels)
        storyboardIds = pairs.map((p) => p.storyboardId)
        const working = core.applyPanelsGeneratingToLocal(
            liveVideoPanels,
            liveScriptPanels,
            true
        )
        safeOnPanelsUpdate(working)
        const videoFollowOutcome = await videoFollow.followOngoingVideoGenerateTask(
            ongoingVideoId,
            batchTargetIds.length > 0
                ? pairs.filter((p) => batchTargetIds.includes(p.storyboardId))
                : pairs,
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
        if (!videoFollowOutcome.ok) {
            if (shouldKeepVideoBatchLoadingAfterFollowMessage(videoFollowOutcome.message)) {
                core.keepVideoBatchLoadingForScope(scopeAtEntry, {
                    promptTaskId: getStore().storyboardVideoBatchActivePromptTaskId,
                    videoTaskId: ongoingVideoId
                })
                return
            }
            if (!core.matchesScope(scopeAtEntry)) {
                core.keepVideoBatchLoadingForScope(scopeAtEntry, {videoTaskId: ongoingVideoId})
                return
            }
            core.abortVideoBatchUi(restoreTargetIds)
            return
        }
    } else if (
        promptOutcome.ok ||
        promptOutcome.partial ||
        promptOutcome.chainChildTaskIds?.length
    ) {
        liveScriptPanels = core.readLatestScriptPanels(liveScriptPanels)
        liveVideoPanels = core.readLatestVideoPanels(liveVideoPanels)
        pairs = core.collectPairs(liveScriptPanels, liveVideoPanels)
        storyboardIds = pairs.map((p) => p.storyboardId)
        const liveRestorePairs =
            batchTargetIds.length > 0
                ? pairs.filter((p) => batchTargetIds.includes(p.storyboardId))
                : pairs
        const chainIds = promptOutcome.chainChildTaskIds || []
        if (!chainIds.length && !liveRestorePairs.length) {
            core.keepVideoBatchLoadingForScope(scopeAtEntry, {
                promptTaskId: ongoingPromptId,
                videoTaskId: getStore().storyboardVideoBatchActiveVideoTaskId
            })
            return
        }
        let working = core.applyPanelsGeneratingToLocal(liveVideoPanels, liveScriptPanels, true)
        safeOnPanelsUpdate(working)
        const videoOutcome = await videoFollow.followVideoGenerateAfterPrompt(
            liveRestorePairs,
            safeOnPanelsUpdate,
            working.length ? working : liveVideoPanels,
            promptOutcome.chainChildTaskIds,
            {chainSubmissionFailed: promptOutcome.chainFailed}
        )
        chainCoveredStoryboardIds = videoOutcome.coveredStoryboardIds
        if (gen !== state.resumeFollowGeneration) {
            core.keepVideoBatchLoadingForScope(scopeAtEntry, {
                promptTaskId: ongoingPromptId,
                videoTaskId: getStore().storyboardVideoBatchActiveVideoTaskId
            })
            return
        }
        if (
            !videoOutcome.ok &&
            shouldKeepVideoBatchLoadingAfterFollowMessage(videoOutcome.message)
        ) {
            core.keepVideoBatchLoadingForScope(scopeAtEntry, {
                promptTaskId: ongoingPromptId,
                videoTaskId: getStore().storyboardVideoBatchActiveVideoTaskId
            })
            return
        }
        if (videoOutcome.ok) {
            if (promptAlreadyTerminal) {
                core.syncActivePromptTaskIdToStore(null)
            }
            working = await core.refreshPanelsAfterVideoBatch(
                liveRestorePairs,
                working.length ? working : liveVideoPanels,
                undefined,
                restoreTargetIds
            )
            safeOnPanelsUpdate(working)
        } else if (!videoOutcome.ok) {
            if (!core.matchesScope(scopeAtEntry)) {
                core.keepVideoBatchLoadingForScope(scopeAtEntry, {
                    promptTaskId: ongoingPromptId
                })
                return
            }
            core.abortVideoBatchUi(restoreTargetIds)
            return
        }
    } else {
        core.keepVideoBatchLoadingForScope(scopeAtEntry, {
            promptTaskId: ongoingPromptId,
            videoTaskId: getStore().storyboardVideoBatchActiveVideoTaskId
        })
        return
    }

    if (!core.matchesScope(scopeAtEntry)) {
        core.keepVideoBatchLoadingForScope(scopeAtEntry, {
            promptTaskId: ongoingPromptId,
            videoTaskId: getStore().storyboardVideoBatchActiveVideoTaskId
        })
        return
    }

    if (promptOutcome.chainFailed) {
        liveScriptPanels = core.readLatestScriptPanels(liveScriptPanels)
        liveVideoPanels = core.readLatestVideoPanels(liveVideoPanels)
        core.finalizePromptChainFailureUi({
            message: promptOutcome.message,
            scriptPanels: liveScriptPanels,
            videoPanels: liveVideoPanels,
            targetStoryboardIds: excludeCoveredStoryboardIds(
                restoreTargetIds,
                chainCoveredStoryboardIds
            ),
            onPanelsUpdate: safeOnPanelsUpdate
        })
        return
    }

    const finishIds = restoreTargetIds.length
        ? restoreTargetIds
        : core.getActiveBatchTargetIds().length
            ? core.getActiveBatchTargetIds()
            : storyboardIds
    core.finishVideoBatchUi(finishIds)
    return
}
