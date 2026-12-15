
import { useCreationStore } from '~/stores/creation'
import { getRouteLikeSnapshot } from '~/composables/use-route-like'
import { parseServerStoryboardId } from '~/composables/use-storyboard-workbench-mutations'
import {
  captureCreationLiveGenScope,
  matchesCreationLiveGenScope,
  type CreationLiveGenScopeCtx
} from '~/composables/use-creation-live-gen-scope-guard'
import { resolveStoryScriptSaveContext } from '~/utils/story-script-save-context'
import { userTaskDetailCached } from '~/utils/business-api'
import {
  fetchFlowUserTaskList,
  filterUserTaskRowsForEpisode
} from '~/utils/user-task-list-flow-once'
import {
  fetchProjectStoryboardRecords,
  fetchStoryboardRecordsForStoryboard,
  groupStoryboardRecordsByStoryboardId,
  type ProjectEpisodeContext
} from '~/utils/storyboard-record-batch'
import type { TaskSseProgressInput } from '~/utils/task-sse-progress-text'
import type { TaskVideoBatchSuccessItem } from '~/utils/task-partial-failed'
import type { StoryboardPanel, StoryboardVideoPanel } from '~/types'
import type { StoryboardRecordRow, UserTaskRow } from '~/types/business-api'
import {
  buildPanelVideosFromRows,
  clearVideoBatchTargetIdsSession,
  panelHasPersistedVideoFailure,
  parseVideoBatchTaskId as parseTaskId,
  setFinalVideosForStoryboards,
  videoBatchBizErr as bizErr,
  type StoryboardVideoBatchState,
  type StoryboardVideoPair
} from '~/utils/storyboard-video-batch-shared'
import { createStoryboardVideoBatchPanelState } from '~/utils/storyboard-video-batch-panel-state'
import {
  setFinalVideosFromTerminalItems,
  syncScriptFinalVideoFromTerminalItems
} from '~/utils/storyboard-video-batch-terminal-records'

const PROJECT_TASK_LIST_CACHE_MS = 5000

export type StoryboardVideoBatchCore = ReturnType<typeof createStoryboardVideoBatchCore>

export function createStoryboardVideoBatchCore(state: StoryboardVideoBatchState) {
  function getStore() {
    return useCreationStore.getState()
  }

  function getRoute() {
    return getRouteLikeSnapshot()
  }

  function beginBatchSseFollow() {
    state.batchSseFollowDepth += 1
    state.batchSseFollowInFlight = true
  }

  function endBatchSseFollow() {
    state.batchSseFollowDepth = Math.max(0, state.batchSseFollowDepth - 1)
    state.batchSseFollowInFlight = state.batchSseFollowDepth > 0
    state.followIdleBarrier.notifyStateChange()
  }

  function isVideoBatchFollowBusy(): boolean {
    return (
      state.batchSseFollowInFlight ||
      state.batchRunInFlight ||
      state.promptFollowOwner != null ||
      state.videoFollowOwner != null
    )
  }

  function closePromptStream() {
    const close = state.promptStreamCloser
    state.promptStreamCloser = null
    if (close) {
      try {
        close()
      } catch {
      }
    }
  }

  function syncActivePromptTaskIdToStore(taskId: number | null) {
    state.activePromptTaskId.value = taskId
    getStore().setStoryboardVideoBatchActivePromptTaskId(taskId)
  }

  function syncActiveVideoTaskIdToStore(taskId: number | null) {
    getStore().setStoryboardVideoBatchActiveVideoTaskId(taskId)
  }

  async function fetchProjectTaskListCached(
    projectId: number,
    options?: { force?: boolean }
  ): Promise<UserTaskRow[]> {
    const pid = Number(projectId)
    if (!Number.isFinite(pid) || pid <= 0) return []
    const now = Date.now()
    const force = options?.force === true
    if (
      !force &&
      state.cachedProjectTaskList &&
      state.cachedProjectTaskList.projectId === pid &&
      now - state.cachedProjectTaskList.at < PROJECT_TASK_LIST_CACHE_MS
    ) {
      return filterUserTaskRowsForEpisode(
        state.cachedProjectTaskList.rows,
        getStore().currentEpisodeId
      )
    }
    const rows = await fetchFlowUserTaskList(pid, {
      intent: force ? 'mutate' : 'read'
    })
    state.cachedProjectTaskList = { projectId: pid, at: now, rows }
    return filterUserTaskRowsForEpisode(rows, getStore().currentEpisodeId)
  }

  function invalidateProjectTaskListCache() {
    state.cachedProjectTaskList = null
  }

  function notifyGlobalTasksUpdatedOnce() {
    if (typeof window === 'undefined') return
    window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
  }

  function setManualPromptAgentModelPick(value: boolean) {
    state.manualPromptAgentModelPick = value
  }

  function setManualVideoModelPick(value: boolean) {
    state.manualVideoModelPick = value
  }

  const panelState = createStoryboardVideoBatchPanelState({
    state,
    getStore,
    getRoute,
    closePromptStream,
    invalidateProjectTaskListCache
  })
  const {
    markStoryboardVideoPanelFailed,
    markStoryboardVideoPanelSucceeded,
    collectPairs,
    getActiveBatchTargetIds,
    setVideoBatchTargetIds,
    clearVideoBatchTargetIds,
    stopVideoBatchGeneration,
    markPanelsGenerating,
    finishVideoBatchUi,
    abortVideoBatchUi,
    finalizePromptChainFailureUi,
    clearPanelGeneratingStatuses,
    applyImmediatePanelLoadingRestore,
    resolveBatchTargetIdSet,
    persistBatchTargetPanelErrors,
    syncPanelsGeneratingUi,
    resolvePersistedTaskIdWhenListMiss,
    keepVideoBatchLoadingForScope,
    isVideoBatchOperationInterrupted,
    applyPanelsGeneratingToLocal,
    readLatestScriptPanels,
    readLatestVideoPanels,
    emitVideoPanelsUpdateSafe,
    applyBatchFailureToLocalPanels
  } = panelState

  function applySseProgress(p: TaskSseProgressInput) {
    getStore().applyStoryboardVideoBatchSseProgress(p)
  }

  async function seedProgressFromTaskDetail(taskId: number, fallbackTotal: number) {
    try {
      const detail = await userTaskDetailCached(taskId)
      if (!detail) return
      if (detail.eta) {
        getStore().applyStoryboardVideoBatchSseProgress({ eta: detail.eta })
      }
      const totalShots = Number((detail as { totalShots?: number }).totalShots)
      const total = Number.isFinite(totalShots) && totalShots > 0 ? totalShots : fallbackTotal
      if (total > 0) {
        const cur = getStore().storyboardVideoBatchProgress
        if (!cur.total || cur.total < total) {
          getStore().setStoryboardVideoBatchProgress(Math.min(cur.completed, total), total)
        }
      }
    } catch {
    }
  }

  async function loadVideosForStoryboardPanel(
    storyboardId: number,
    panelTitle: string,
    videoByStoryboardId?: Map<number, StoryboardRecordRow[]>
  ): Promise<NonNullable<StoryboardVideoPanel['videos']>> {
    if (videoByStoryboardId) {
      return buildPanelVideosFromRows(videoByStoryboardId.get(storyboardId) ?? [], panelTitle)
    }
    const ctx = await resolveStoryScriptSaveContext(getStore(), getRoute())
    if (!ctx) return []
    const rows = await fetchStoryboardRecordsForStoryboard(ctx, storyboardId, 'video')
    return buildPanelVideosFromRows(rows, panelTitle)
  }

  async function refreshPanelsVideosForPairs(
    pairs: StoryboardVideoPair[],
    working: StoryboardVideoPanel[],
    options?: { onlyUpToStepIndex?: number; batchTargetIds?: number[] }
  ): Promise<StoryboardVideoPanel[]> {
    const next = [...working]
    const limit = options?.onlyUpToStepIndex
    const targets = resolveBatchTargetIdSet(options?.batchTargetIds)
    if (!targets.size) return next
    let videoByStoryboardId: Map<number, StoryboardRecordRow[]> | undefined
    try {
      const ctx = await resolveStoryScriptSaveContext(getStore(), getRoute())
      if (ctx) {
        videoByStoryboardId = groupStoryboardRecordsByStoryboardId(
          await fetchProjectStoryboardRecords(ctx, 'video')
        )
      }
    } catch {
    }
    for (const pair of pairs) {
      if (!targets.has(pair.storyboardId)) continue
      if (limit != null && pair.index >= limit) continue
      const panelTitle = pair.video?.title || pair.script.title || `分镜视频${pair.index + 1}`
      try {
        if (panelHasPersistedVideoFailure(getStore(), pair.storyboardId)) {
          continue
        }
        const videos = await loadVideosForStoryboardPanel(
          pair.storyboardId,
          panelTitle,
          videoByStoryboardId
        )
        if (videos.length) {
          next[pair.index] = {
            ...next[pair.index]!,
            generating: true,
            generateError: undefined,
            videos
          }
        }
      } catch {
      }
    }
    return next
  }

  function applyVideoBatchTerminalItemsToPanels(
    working: StoryboardVideoPanel[],
    pairs: StoryboardVideoPair[],
    items: TaskVideoBatchSuccessItem[]
  ): StoryboardVideoPanel[] {
    if (!items.length) return working
    syncScriptFinalVideoFromTerminalItems(items)
    const next = [...working]
    const bySid = new Map(items.map((it) => [it.storyboardId, it]))
    for (const pair of pairs) {
      const hit = bySid.get(pair.storyboardId)
      if (!hit) continue
      const panelTitle = pair.video?.title || pair.script.title || `分镜视频${pair.index + 1}`
      const videoItem = {
        id: String(hit.recordId),
        url: hit.videoUrl,
        title: panelTitle,
        source: '生成记录',
        isStoryboardVideo: true,
        _fromServer: true as const,
        _serverRow: {
          id: hit.recordId,
          storyboardId: hit.storyboardId,
          fileUrl: hit.videoUrl,
          isSelected: 1,
          genType: 'i2v'
        } as StoryboardRecordRow
      }
      next[pair.index] = {
        ...next[pair.index]!,
        generating: false,
        generateError: undefined,
        finalVideoUrl: hit.videoUrl,
        videos: [videoItem]
      }
      markStoryboardVideoPanelSucceeded(pair.storyboardId)
    }
    return next
  }

  async function refreshPanelsAfterVideoBatch(
    pairs: StoryboardVideoPair[],
    working: StoryboardVideoPanel[],
    failedStoryboardIds?: Set<number>,
    batchTargetIds?: number[]
  ): Promise<StoryboardVideoPanel[]> {
    const next = [...working]
    const targets = resolveBatchTargetIdSet(batchTargetIds)
    if (!targets.size) return next
    const ctx = await resolveStoryScriptSaveContext(getStore(), getRoute())

    for (const pair of pairs) {
      if (!targets.has(pair.storyboardId)) continue
      if (failedStoryboardIds?.has(pair.storyboardId)) {
        const message = '视频生成失败'
        next[pair.index] = {
          ...next[pair.index]!,
          generating: false,
          generateError: message,
          videos: []
        }
        markStoryboardVideoPanelFailed(pair.storyboardId, message)
      }
    }

    const successIds = pairs
      .map((p) => p.storyboardId)
      .filter((sid) => targets.has(sid) && !failedStoryboardIds?.has(sid))

    let videoByStoryboardId = new Map<number, StoryboardRecordRow[]>()
    if (ctx && successIds.length) {
      try {
        const outcome = await setFinalVideosForStoryboards(ctx, successIds)
        videoByStoryboardId = outcome.videoByStoryboardId
        for (const [sid, ok] of outcome.results) {
          if (ok) markStoryboardVideoPanelSucceeded(sid)
          else markStoryboardVideoPanelFailed(sid, '设置主视频失败')
        }
      } catch (e: unknown) {
        const message = bizErr(e) || '设置主视频失败'
        for (const sid of successIds) {
          markStoryboardVideoPanelFailed(sid, message)
        }
        return next.map((p, i) => {
          const pair = pairs[i]
          if (!pair || failedStoryboardIds?.has(pair.storyboardId)) return p
          return {
            ...p,
            generating: false,
            generateError: message,
            videos: p.videos ?? []
          }
        })
      }
    }

    for (const pair of pairs) {
      if (!targets.has(pair.storyboardId)) continue
      if (failedStoryboardIds?.has(pair.storyboardId)) continue
      const panelTitle = pair.video?.title || pair.script.title || `分镜视频${pair.index + 1}`
      const key = String(pair.storyboardId)
      const wasBatchGenerating =
        getStore().storyboardPanelVideoGenStatusByStoryboardId[key] === 'generating' ||
        getStore().storyboardPanelVideoGenStatusByStoryboardId[key] === 'failed' ||
        targets.has(pair.storyboardId)
      const videos = buildPanelVideosFromRows(
        videoByStoryboardId.get(pair.storyboardId) ?? [],
        panelTitle
      )
      const localVideos = next[pair.index]?.videos
      const hasLocalSuccess =
        Array.isArray(localVideos) &&
        localVideos.some((v) => v.isStoryboardVideo && String(v.url ?? '').trim())
      const mainUrl =
        videos.find((v) => v.isStoryboardVideo && String(v.url ?? '').trim())?.url ||
        videos.find((v) => String(v.url ?? '').trim())?.url ||
        ''
      if (videos.length && wasBatchGenerating) {
        next[pair.index] = {
          ...next[pair.index]!,
          generating: false,
          generateError: undefined,
          ...(mainUrl ? { finalVideoUrl: String(mainUrl) } : {}),
          videos
        }
        markStoryboardVideoPanelSucceeded(pair.storyboardId)
      } else if (videos.length) {
        next[pair.index] = {
          ...next[pair.index]!,
          generating: false,
          generateError: undefined,
          ...(mainUrl ? { finalVideoUrl: String(mainUrl) } : {}),
          videos
        }
        markStoryboardVideoPanelSucceeded(pair.storyboardId)
      } else if (hasLocalSuccess) {
        next[pair.index] = {
          ...next[pair.index]!,
          generating: false,
          generateError: undefined
        }
        markStoryboardVideoPanelSucceeded(pair.storyboardId)
      } else if (panelHasPersistedVideoFailure(getStore(), pair.storyboardId)) {
        const err =
          String(
            getStore().storyboardPanelVideoGenErrorByStoryboardId[String(pair.storyboardId)] ?? ''
          ).trim() || '视频生成失败'
        next[pair.index] = {
          ...next[pair.index]!,
          generating: false,
          generateError: err,
          videos: []
        }
      } else {
        const message = '视频生成完成，但未获取到视频文件'
        next[pair.index] = {
          ...next[pair.index]!,
          generating: false,
          generateError: message,
          videos: []
        }
        markStoryboardVideoPanelFailed(pair.storyboardId, message)
      }
    }

    return next
  }

  return {
    getStore,
    getRoute,
    beginBatchSseFollow,
    endBatchSseFollow,
    isVideoBatchFollowBusy,
    closePromptStream,
    syncActivePromptTaskIdToStore,
    syncActiveVideoTaskIdToStore,
    fetchProjectTaskListCached,
    invalidateProjectTaskListCache,
    notifyGlobalTasksUpdatedOnce,
    setManualPromptAgentModelPick,
    setManualVideoModelPick,
    markStoryboardVideoPanelFailed,
    markStoryboardVideoPanelSucceeded,
    collectPairs,
    getActiveBatchTargetIds,
    setVideoBatchTargetIds,
    clearVideoBatchTargetIds,
    stopVideoBatchGeneration,
    markPanelsGenerating,
    finishVideoBatchUi,
    abortVideoBatchUi,
    finalizePromptChainFailureUi,
    clearPanelGeneratingStatuses,
    applyImmediatePanelLoadingRestore,
    resolveBatchTargetIdSet,
    persistBatchTargetPanelErrors,
    syncPanelsGeneratingUi,
    resolvePersistedTaskIdWhenListMiss,
    keepVideoBatchLoadingForScope,
    isVideoBatchOperationInterrupted,
    applyPanelsGeneratingToLocal,
    readLatestScriptPanels,
    readLatestVideoPanels,
    emitVideoPanelsUpdateSafe,
    applyBatchFailureToLocalPanels,
    applySseProgress,
    seedProgressFromTaskDetail,
    refreshPanelsVideosForPairs,
    applyVideoBatchTerminalItemsToPanels,
    setFinalVideosFromTerminalItems,
    refreshPanelsAfterVideoBatch,
    captureScope: captureCreationLiveGenScope,
    matchesScope: matchesCreationLiveGenScope
  }
}
