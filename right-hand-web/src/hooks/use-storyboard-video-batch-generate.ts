'use client'


import { useState } from 'react'
import { parseServerStoryboardId } from '@/hooks/use-storyboard-workbench-mutations'
import { shouldKeepVideoBatchLoadingAfterFollowMessage } from '@/utils/storyboard-image-batch-restore-gate'
import { excludeCoveredStoryboardIds } from '@/utils/storyboard-video-chain-failure'
import { createAsyncIdleBarrier } from '@/utils/async-idle-barrier'
import type { StoryboardPanel, StoryboardVideoPanel } from '@/types/creation'
import {
  applyStoryboardVideoPanelUiFromStore,
  panelHasStoryboardVideo,
  type StoryboardVideoBatchState
} from '@/utils/storyboard-video-batch-shared'
import { createStoryboardVideoBatchCore } from '@/utils/storyboard-video-batch-follow-core'
import { createStoryboardVideoBatchPromptFollow } from '@/utils/storyboard-video-batch-prompt-follow'
import { createStoryboardVideoBatchVideoFollow } from '@/utils/storyboard-video-batch-video-follow'
import { createStoryboardVideoBatchRestore } from '@/utils/storyboard-video-batch-restore'
import { createStoryboardVideoBatchGlobalTasks } from '@/utils/storyboard-video-batch-global-tasks'

export {
  applyStoryboardVideoPanelUiFromStore,
  applyStoryboardVideoImmediatePanelLoadingRestore,
  getActiveVideoBatchTargetIds
} from '@/utils/storyboard-video-batch-shared'

export { applyStoryboardVideoPanelUiFromStore as applyStoryboardVideoPanelErrorsFromStore } from '@/utils/storyboard-video-batch-shared'

export const activeStoryboardVideoModalRestoreFollowIds = new Set<number>()

export const activeStoryboardVideoModalOwnedFollowIds = new Set<number>()

export function isStoryboardVideoModalRestoreFollowing(storyboardId: number): boolean {
  const sid = Number(storyboardId)
  if (!Number.isFinite(sid) || sid <= 0) return false
  return activeStoryboardVideoModalRestoreFollowIds.has(sid)
}

export function isStoryboardVideoModalOwnedFollow(storyboardId: number): boolean {
  const sid = Number(storyboardId)
  if (!Number.isFinite(sid) || sid <= 0) return false
  return activeStoryboardVideoModalOwnedFollowIds.has(sid)
}

function createStoryboardVideoBatchGenerate() {
  const state: StoryboardVideoBatchState = {
    activePromptTaskId: { value: null },
    promptStreamCloser: null,
    stopRequested: false,
    manualPromptAgentModelPick: false,
    manualVideoModelPick: false,
    resumeFollowGeneration: 0,
    batchSseFollowInFlight: false,
    batchSseFollowDepth: 0,
    batchRunInFlight: false,
    restoreSessionInFlight: null,
    promptFollowOwner: null,
    videoFollowOwner: null,
    cachedProjectTaskList: null,
    followIdleBarrier: createAsyncIdleBarrier(() => core.isVideoBatchFollowBusy())
  }

  const core = createStoryboardVideoBatchCore(state)
  const promptFollow = createStoryboardVideoBatchPromptFollow(state, core)
  const videoFollow = createStoryboardVideoBatchVideoFollow(state, core)
  const restore = createStoryboardVideoBatchRestore(state, core, promptFollow, videoFollow)
  const globalTasks = createStoryboardVideoBatchGlobalTasks(
    state,
    core,
    promptFollow,
    videoFollow
  )
  const { getStore } = core

  async function runFullAutoGenerate(payload: {
    scriptPanels: StoryboardPanel[]
    videoPanels: StoryboardVideoPanel[]
    overwritePrompt: boolean
    manualPromptAgentModelPick?: boolean
    manualVideoModelPick?: boolean
    onPanelsUpdate: (panels: StoryboardVideoPanel[]) => void
  }): Promise<{ ok: boolean; message?: string }> {
    core.setManualPromptAgentModelPick(payload.manualPromptAgentModelPick === true)
    core.setManualVideoModelPick(payload.manualVideoModelPick === true)
    state.stopRequested = false
    const routeCtx = core.captureScope()

    const pairs = core.collectPairs(payload.scriptPanels, payload.videoPanels)
    if (!pairs.length) {
      return { ok: false, message: '分镜尚未保存到服务器，请先生成分镜脚本' }
    }

    const storyboardIds = pairs.map((p) => p.storyboardId)
    getStore().setGeneratingStoryboardVideo(true)
    getStore().setStoryboardVideoBatchError(null)
    getStore().setStoryboardVideoBatchProgress(0, storyboardIds.length)

    let working = payload.videoPanels.map((p) => ({ ...p }))

    const promptOutcome = await promptFollow.runBatchVideoPrompt(payload.overwritePrompt)
    if (!core.matchesScope(routeCtx)) {
      core.keepVideoBatchLoadingForScope(routeCtx)
      return { ok: false, message: '已切换作品，任务仍在后台进行' }
    }
    if (state.stopRequested) {
      working = working.map((p) => ({ ...p, generating: false }))
      payload.onPanelsUpdate(working)
      core.clearPanelGeneratingStatuses(storyboardIds)
      core.stopVideoBatchGeneration()
      return { ok: false, message: '已停止生成' }
    }
    if (!promptOutcome.ok) {
      if (shouldKeepVideoBatchLoadingAfterFollowMessage(promptOutcome.message)) {
        core.keepVideoBatchLoadingForScope(routeCtx, {
          promptTaskId: getStore().storyboardVideoBatchActivePromptTaskId,
          videoTaskId: getStore().storyboardVideoBatchActiveVideoTaskId
        })
        return { ok: false, message: promptOutcome.message }
      }
      if (promptOutcome.chainFailed) {
        core.finalizePromptChainFailureUi({
          message: promptOutcome.message,
          scriptPanels: payload.scriptPanels,
          videoPanels: working,
          targetStoryboardIds: storyboardIds,
          onPanelsUpdate: payload.onPanelsUpdate
        })
        return { ok: false, message: promptOutcome.message || '视频提交失败' }
      }
      working = core.applyBatchFailureToLocalPanels(
        working,
        payload.scriptPanels,
        storyboardIds,
        promptOutcome.message || '视频提示词生成失败'
      )
      core.persistBatchTargetPanelErrors(
        pairs,
        promptOutcome.message || '视频提示词生成失败',
        storyboardIds
      )
      payload.onPanelsUpdate(working)
      getStore().setStoryboardVideoBatchError(promptOutcome.message || null)
      core.abortVideoBatchUi(storyboardIds)
      return { ok: false, message: promptOutcome.message || '视频提示词生成失败' }
    }

    if (state.stopRequested) {
      working = working.map((p) => ({ ...p, generating: false }))
      payload.onPanelsUpdate(working)
      core.clearPanelGeneratingStatuses(storyboardIds)
      core.stopVideoBatchGeneration()
      return { ok: false, message: '已停止生成' }
    }
    if (!core.matchesScope(routeCtx)) {
      core.keepVideoBatchLoadingForScope(routeCtx)
      return { ok: false, message: '已切换作品，任务仍在后台进行' }
    }

    const videoOutcome = await videoFollow.followVideoGenerateAfterPrompt(
      pairs,
      payload.onPanelsUpdate,
      working,
      promptOutcome.chainChildTaskIds,
      { chainSubmissionFailed: promptOutcome.chainFailed }
    )
    if (!core.matchesScope(routeCtx)) {
      core.keepVideoBatchLoadingForScope(routeCtx)
      return { ok: false, message: '已切换作品，任务仍在后台进行' }
    }

    if (!videoOutcome.ok) {
      if (shouldKeepVideoBatchLoadingAfterFollowMessage(videoOutcome.message)) {
        core.keepVideoBatchLoadingForScope(routeCtx, {
          promptTaskId: getStore().storyboardVideoBatchActivePromptTaskId,
          videoTaskId: getStore().storyboardVideoBatchActiveVideoTaskId
        })
        return { ok: false, message: videoOutcome.message }
      }
      working = core.applyBatchFailureToLocalPanels(
        working,
        payload.scriptPanels,
        storyboardIds,
        videoOutcome.message || '视频生成失败'
      )
      core.persistBatchTargetPanelErrors(
        pairs,
        videoOutcome.message || '视频生成失败',
        storyboardIds
      )
      payload.onPanelsUpdate(working)
      getStore().setStoryboardVideoBatchError(videoOutcome.message || null)
      core.abortVideoBatchUi(storyboardIds)
      return { ok: false, message: videoOutcome.message || '视频生成失败' }
    }

    if (promptOutcome.chainFailed) {
      core.finalizePromptChainFailureUi({
        message: promptOutcome.message,
        scriptPanels: core.readLatestScriptPanels(payload.scriptPanels),
        videoPanels: core.readLatestVideoPanels(working),
        targetStoryboardIds: excludeCoveredStoryboardIds(
          storyboardIds,
          videoOutcome.coveredStoryboardIds
        ),
        onPanelsUpdate: payload.onPanelsUpdate
      })
      return { ok: false, message: promptOutcome.message || '视频提交失败' }
    }

    core.finishVideoBatchUi(storyboardIds)

    if (state.stopRequested) {
      return { ok: false, message: '已停止生成' }
    }
    if (videoOutcome.partial) {
      return { ok: false, message: videoOutcome.message || '部分分镜视频生成失败，可点击重新生成重试' }
    }
    return { ok: true }
  }

  async function regenerateSinglePanel(payload: {
    scriptPanel: StoryboardPanel
    videoPanel: StoryboardVideoPanel
    panelIndex: number
    videoPanels: StoryboardVideoPanel[]
    manualVideoModelPick?: boolean
    onPanelsUpdate: (panels: StoryboardVideoPanel[]) => void
  }): Promise<{ ok: boolean; message?: string }> {
    const storyboardId = parseServerStoryboardId(payload.scriptPanel.id)
    if (storyboardId == null) {
      return { ok: false, message: '分镜尚未保存到服务器' }
    }

    const scriptPanels =
      (getStore().formData.storyboardScript.panels as StoryboardPanel[]) || []

    return runBatchVideosOnly({
      scriptPanels,
      videoPanels: payload.videoPanels,
      manualVideoModelPick: payload.manualVideoModelPick,
      overwrite: true,
      selectedStoryboardIds: [storyboardId],
      onPanelsUpdate: payload.onPanelsUpdate
    })
  }

  async function runBatchVideosOnly(payload: {
    scriptPanels: StoryboardPanel[]
    videoPanels: StoryboardVideoPanel[]
    manualVideoModelPick?: boolean
    selectedStoryboardIds?: number[]
    overwrite?: boolean
    onPanelsUpdate: (panels: StoryboardVideoPanel[]) => void
  }): Promise<{ ok: boolean; message?: string }> {
    core.setManualVideoModelPick(payload.manualVideoModelPick === true)
    state.stopRequested = false
    const routeCtx = core.captureScope()
    const generationAtEntry = state.resumeFollowGeneration
    core.beginBatchSseFollow()
    try {
      let pairs = core.collectPairs(payload.scriptPanels, payload.videoPanels)
      if (payload.selectedStoryboardIds?.length) {
        const selectedSet = new Set(payload.selectedStoryboardIds)
        pairs = pairs.filter((p) => selectedSet.has(p.storyboardId))
      }
      if (payload.overwrite !== true) {
        pairs = pairs.filter((pair) => !pair.video || !panelHasStoryboardVideo(pair.video))
      }
      if (!pairs.length) {
        return {
          ok: false,
          message: payload.overwrite === true ? '请选择要生成的分镜' : '所选分镜均已有分镜视频'
        }
      }

      const storyboardIds = pairs.map((p) => p.storyboardId)
      core.setVideoBatchTargetIds(storyboardIds)
      getStore().setGeneratingStoryboardVideo(true)
      getStore().setStoryboardVideoBatchError(null)
      getStore().setStoryboardVideoBatchProgress(0, storyboardIds.length)
      core.markPanelsGenerating(storyboardIds)

      let working = core.applyPanelsGeneratingToLocal(
        payload.videoPanels,
        payload.scriptPanels,
        true
      )
      payload.onPanelsUpdate(working)

      if (core.isVideoBatchOperationInterrupted(routeCtx, generationAtEntry)) {
        core.keepVideoBatchLoadingForScope(routeCtx)
        return { ok: false, message: '已切换作品，任务仍在后台进行' }
      }
      if (state.stopRequested) {
        working = working.map((p) => ({ ...p, generating: false }))
        payload.onPanelsUpdate(working)
        core.clearPanelGeneratingStatuses(storyboardIds)
        core.clearVideoBatchTargetIds()
        getStore().setGeneratingStoryboardVideo(false)
        return { ok: false, message: '已停止生成' }
      }

      const submitOutcome = await promptFollow.submitVideoWithPromptBatch({
        storyboardIds,
        overwrite: payload.overwrite,
        expectedScope: routeCtx,
        expectedGeneration: generationAtEntry
      })
      if (core.isVideoBatchOperationInterrupted(routeCtx, generationAtEntry)) {
        if (submitOutcome.taskId) {
          core.keepVideoBatchLoadingForScope(routeCtx, { promptTaskId: submitOutcome.taskId })
        }
        return { ok: false, message: '已切换作品，任务仍在后台进行' }
      }
      if (!submitOutcome.ok || !submitOutcome.taskId) {
        const errMsg = submitOutcome.message || '视频生成失败'
        core.persistBatchTargetPanelErrors(pairs, errMsg, storyboardIds)
        getStore().syncStep4PlusLiveGenToCurrentScope()
        core.clearVideoBatchTargetIds()
        getStore().setGeneratingStoryboardVideo(false)
        const failedPanels = core.applyBatchFailureToLocalPanels(
          working,
          payload.scriptPanels,
          storyboardIds,
          errMsg
        )
        payload.onPanelsUpdate(failedPanels)
        getStore().setStoryboardVideoBatchError(errMsg)
        getStore().clearStoryboardVideoBatchProgress()
        return { ok: false, message: errMsg }
      }

      if (state.stopRequested) return { ok: false, message: '已停止生成' }

      const promptOutcome = await promptFollow.followPromptTask(
        submitOutcome.taskId,
        storyboardIds,
        {
          progressTotalHint: submitOutcome.totalShots || storyboardIds.length
        }
      )
      if (core.isVideoBatchOperationInterrupted(routeCtx, generationAtEntry)) {
        core.keepVideoBatchLoadingForScope(routeCtx, {
          promptTaskId: submitOutcome.taskId,
          videoTaskId: promptOutcome.chainChildTaskIds?.[0]
        })
        return { ok: false, message: '已切换作品，任务仍在后台进行' }
      }
      if (state.stopRequested) {
        working = working.map((p) => ({ ...p, generating: false }))
        payload.onPanelsUpdate(working)
        core.clearPanelGeneratingStatuses(storyboardIds)
        core.stopVideoBatchGeneration()
        return { ok: false, message: '已停止生成' }
      }
      if (!promptOutcome.ok && !promptOutcome.partial && !promptOutcome.chainChildTaskIds?.length) {
        if (shouldKeepVideoBatchLoadingAfterFollowMessage(promptOutcome.message)) {
          core.keepVideoBatchLoadingForScope(routeCtx, {
            promptTaskId: submitOutcome.taskId,
            videoTaskId: getStore().storyboardVideoBatchActiveVideoTaskId
          })
          return { ok: false, message: promptOutcome.message }
        }
        if (promptOutcome.chainFailed) {
          core.finalizePromptChainFailureUi({
            message: promptOutcome.message,
            scriptPanels: payload.scriptPanels,
            videoPanels: working,
            targetStoryboardIds: storyboardIds,
            onPanelsUpdate: payload.onPanelsUpdate
          })
          return { ok: false, message: promptOutcome.message || '视频提交失败' }
        }
        working = core.applyBatchFailureToLocalPanels(
          working,
          payload.scriptPanels,
          storyboardIds,
          promptOutcome.message || '视频提示词生成失败'
        )
        core.persistBatchTargetPanelErrors(
          pairs,
          promptOutcome.message || '视频提示词生成失败',
          storyboardIds
        )
        payload.onPanelsUpdate(working)
        getStore().setStoryboardVideoBatchError(promptOutcome.message || null)
        core.abortVideoBatchUi(storyboardIds)
        return { ok: false, message: promptOutcome.message || '视频提示词生成失败' }
      }

      const videoOutcome = await videoFollow.followVideoGenerateAfterPrompt(
        pairs,
        payload.onPanelsUpdate,
        working,
        promptOutcome.chainChildTaskIds,
        { chainSubmissionFailed: promptOutcome.chainFailed }
      )
      if (core.isVideoBatchOperationInterrupted(routeCtx, generationAtEntry)) {
        core.keepVideoBatchLoadingForScope(routeCtx, {
          promptTaskId: submitOutcome.taskId,
          videoTaskId: videoOutcome.taskId ?? promptOutcome.chainChildTaskIds?.[0]
        })
        return { ok: false, message: '已切换作品，任务仍在后台进行' }
      }

      if (!videoOutcome.ok) {
        if (shouldKeepVideoBatchLoadingAfterFollowMessage(videoOutcome.message)) {
          core.keepVideoBatchLoadingForScope(routeCtx, {
            promptTaskId: getStore().storyboardVideoBatchActivePromptTaskId,
            videoTaskId: getStore().storyboardVideoBatchActiveVideoTaskId
          })
          return { ok: false, message: videoOutcome.message }
        }
        working = core.applyBatchFailureToLocalPanels(
          working,
          payload.scriptPanels,
          storyboardIds,
          videoOutcome.message || '视频生成失败'
        )
        core.persistBatchTargetPanelErrors(
          pairs,
          videoOutcome.message || '视频生成失败',
          storyboardIds
        )
        payload.onPanelsUpdate(working)
        getStore().setStoryboardVideoBatchError(videoOutcome.message || null)
        core.abortVideoBatchUi(storyboardIds)
        return { ok: false, message: videoOutcome.message || '视频生成失败' }
      }

      if (promptOutcome.chainFailed) {
        core.finalizePromptChainFailureUi({
          message: promptOutcome.message,
          scriptPanels: core.readLatestScriptPanels(payload.scriptPanels),
          videoPanels: core.readLatestVideoPanels(working),
          targetStoryboardIds: excludeCoveredStoryboardIds(
            storyboardIds,
            videoOutcome.coveredStoryboardIds
          ),
          onPanelsUpdate: payload.onPanelsUpdate
        })
        return { ok: false, message: promptOutcome.message || '视频提交失败' }
      }

      core.finishVideoBatchUi(storyboardIds)

      if (state.stopRequested) {
        return { ok: false, message: '已停止生成' }
      }
      if (videoOutcome.partial) {
        return { ok: false, message: videoOutcome.message || '部分分镜视频生成失败，可点击重新生成重试' }
      }
      return { ok: true }
    } finally {
      core.endBatchSseFollow()
      core.notifyGlobalTasksUpdatedOnce()
    }
  }

  function isBatchFollowInFlight(): boolean {
    return core.isVideoBatchFollowBusy()
  }

  return {
    activePromptTaskId: state.activePromptTaskId,
    setManualPromptAgentModelPick: core.setManualPromptAgentModelPick,
    setManualVideoModelPick: core.setManualVideoModelPick,
    runFullAutoGenerate,
    runBatchVideosOnly,
    buildVideoWithPromptSubmitBody: promptFollow.buildVideoWithPromptSubmitBody,
    regenerateSinglePanel,
    requestStop: globalTasks.requestStop,
    restoreOngoingBatchIfNeeded: restore.restoreOngoingBatchIfNeeded,
    applyImmediatePanelLoadingRestore: core.applyImmediatePanelLoadingRestore,
    applyStoryboardVideoPanelUiFromStore,
    syncPanelsGeneratingUi: core.syncPanelsGeneratingUi,
    onGlobalStopTask: globalTasks.onGlobalStopTask,
    onGlobalTrackTask: globalTasks.onGlobalTrackTask,
    onGlobalResumeTask: globalTasks.onGlobalResumeTask,
    cancelResumeFollow: globalTasks.cancelResumeFollow,
    waitForFollowIdle: state.followIdleBarrier.waitForIdle,
    isBatchFollowInFlight
  }
}

export type StoryboardVideoBatchGenerate = ReturnType<typeof createStoryboardVideoBatchGenerate>

export function useStoryboardVideoBatchGenerate(): StoryboardVideoBatchGenerate {
  const [instance] = useState(() => createStoryboardVideoBatchGenerate())
  return instance
}
