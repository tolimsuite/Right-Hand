'use client'

import { useEffect, useRef, useState } from 'react'
import { message } from 'antd'
import { useCreationStore } from '~/stores/creation'
import { getRouteLikeSnapshot } from '~/composables/use-route-like'
import {
  useStoryboardVideoBatchGenerate,
  applyStoryboardVideoPanelUiFromStore
} from '~/composables/use-storyboard-video-batch-generate'
import {
  applyCreationStoreScopeLiveGenFromRoute,
  resolveStoryboardVideoGenEntriesByTaskId,
  waitForCreationStoreHydrated
} from '~/composables/use-creation-store-hydration'
import { useCreateFlowScopeChangedResume } from '~/composables/use-create-flow-live-gen-resume'
import { createCoalescedAsyncRunner } from '~/utils/coalesced-async-runner'
import { shouldSilentStoryboardBatchToast } from '~/utils/task-sse-silent-disconnect'
import {
  hasPersistedStoryboardVideoBatchGenWork
} from '~/utils/storyboard-list-bootstrap'
import {
  shouldDropImageBatchRestoreBecauseFollowing,
  shouldRestoreImageBatchSse
} from '~/utils/storyboard-image-batch-restore-gate'
import { modalGenSessionScopeFromStore } from '~/utils/modal-gen-session-scope'
import {
  clearStoryboardVideoModalUserDismissed,
  isStoryboardVideoModalUserDismissed,
  readStoryboardVideoModalGenSession
} from '~/utils/storyboard-video-modal-gen-session'
import {
  ackCreateFlowTaskCommand,
  consumePendingCreateFlowTaskCommand,
  createFlowTaskCommandEvent
} from '~/utils/create-flow-task-command'
import { parseServerStoryboardId } from '~/composables/use-storyboard-workbench-mutations'
import type { StoryboardVideoStepRestoreOptions } from './storyboard-video-step-restore-types'

export function useStoryboardVideoStepRestore(opts: StoryboardVideoStepRestoreOptions) {
  const {
    panelsRef,
    scriptPanelsRef,
    onChangeRef,
    batchVideoSubmittingRef,
    isVideoModalOpenRef,
    resolvePanelStoryboardId,
    openEditVideoModalAt,
    reopenVideoModalAt,
    storyboardListSyncReady,
    isHydrated,
    currentProjectId,
    currentEpisodeId,
    routeProjectId,
    routeEpisodeId,
    panelsLength,
    scriptPanelsLength
  } = opts

  const videoBatchGen = useStoryboardVideoBatchGenerate()
  const pageDisposedRef = useRef(false)
  const pageMountedRef = useRef(false)
  const restoreGenerationRef = useRef(0)
  const panelVideoUiSyncDepthRef = useRef(0)
  const panelVideoStoreRestoreDepthRef = useRef(0)
  const serverDiscoveryRequestedRef = useRef(false)
  const followHandoffRequestedRef = useRef(false)
  const videoModalAutoReopenAttemptedRef = useRef(false)

  const statusById = useCreationStore((s) => s.storyboardPanelVideoGenStatusByStoryboardId)
  const errorById = useCreationStore((s) => s.storyboardPanelVideoGenErrorByStoryboardId)
  const batchTargets = useCreationStore((s) => s.storyboardVideoBatchTargetStoryboardIds)
  const isGeneratingStoryboardVideo = useCreationStore((s) => s.isGeneratingStoryboardVideo)
  const promptTid = useCreationStore((s) => s.storyboardVideoBatchActivePromptTaskId)
  const videoTid = useCreationStore((s) => s.storyboardVideoBatchActiveVideoTaskId)
  const statusSig = JSON.stringify(statusById)
  const errorSig = JSON.stringify(errorById)
  const batchTargetsSig = JSON.stringify(batchTargets)

  function mergeStoryboardVideoPanelUiFromStore(): void {
    if (!pageMountedRef.current || pageDisposedRef.current || batchVideoSubmittingRef.current) {
      return
    }
    const scriptPanels = scriptPanelsRef.current
    const next = applyStoryboardVideoPanelUiFromStore(
      useCreationStore.getState(),
      scriptPanels,
      panelsRef.current
    )
    if (
      next.some(
        (p, i) =>
          p.generating !== panelsRef.current[i]?.generating ||
          p.generateError !== panelsRef.current[i]?.generateError
      )
    ) {
      panelVideoUiSyncDepthRef.current += 1
      try {
        onChangeRef.current(next)
      } finally {
        panelVideoUiSyncDepthRef.current -= 1
      }
    }
  }

  function hasServerStoryboardIdsForVideoRestore(): boolean {
    return scriptPanelsRef.current.some((p) => parseServerStoryboardId(p.id) != null)
  }

  const storyboardListSyncReadyRef = useRef(storyboardListSyncReady)
  storyboardListSyncReadyRef.current = storyboardListSyncReady

  async function runStoryboardVideoBatchRestoreOnce() {
    if (
      typeof window === 'undefined' ||
      !pageMountedRef.current ||
      pageDisposedRef.current ||
      batchVideoSubmittingRef.current
    ) {
      return
    }
    await waitForCreationStoreHydrated(useCreationStore.getState(), getRouteLikeSnapshot())
    if (!pageMountedRef.current || pageDisposedRef.current) return
    const discoverServerTasks = serverDiscoveryRequestedRef.current
    const waitForFollowHandoff = followHandoffRequestedRef.current
    serverDiscoveryRequestedRef.current = false
    followHandoffRequestedRef.current = false

    const scriptPanels = scriptPanelsRef.current
    applyCreationStoreScopeLiveGenFromRoute(useCreationStore.getState(), getRouteLikeSnapshot())
    videoBatchGen.applyImmediatePanelLoadingRestore(scriptPanels, panelsRef.current)
    mergeStoryboardVideoPanelUiFromStore()
    if (shouldDropImageBatchRestoreBecauseFollowing(videoBatchGen.isBatchFollowInFlight())) {
      if (!waitForFollowHandoff) return
      await videoBatchGen.waitForFollowIdle()
      if (!pageMountedRef.current || pageDisposedRef.current) return
      applyCreationStoreScopeLiveGenFromRoute(useCreationStore.getState(), getRouteLikeSnapshot())
      videoBatchGen.applyImmediatePanelLoadingRestore(scriptPanelsRef.current, panelsRef.current)
      mergeStoryboardVideoPanelUiFromStore()
    }

    const store = useCreationStore.getState()
    const hasPersistedVideoWork =
      Boolean(store.isGeneratingStoryboardVideo) ||
      Number(store.storyboardVideoBatchActivePromptTaskId) > 0 ||
      Number(store.storyboardVideoBatchActiveVideoTaskId) > 0 ||
      hasPersistedStoryboardVideoBatchGenWork(store, getRouteLikeSnapshot())
    const hasLocalRestoreIntent = shouldRestoreImageBatchSse({
      isGenerating: hasPersistedVideoWork,
      following: false,
      hasServerStoryboardIds: hasServerStoryboardIdsForVideoRestore(),
      hasActiveTaskId:
        Number(store.storyboardVideoBatchActivePromptTaskId) > 0 ||
        Number(store.storyboardVideoBatchActiveVideoTaskId) > 0
    })
    if (!hasLocalRestoreIntent && !discoverServerTasks) return

    if (!hasPersistedVideoWork) videoBatchGen.cancelResumeFollow()
    const gen = ++restoreGenerationRef.current
    await videoBatchGen.restoreOngoingBatchIfNeeded(
      scriptPanelsRef.current,
      panelsRef.current,
      (next) => {
        if (
          !pageMountedRef.current ||
          pageDisposedRef.current ||
          gen !== restoreGenerationRef.current
        ) {
          return
        }
        if (!next.length && panelsRef.current.length > 0) return
        onChangeRef.current(next)
      },
      { discoverServerTasks }
    )
  }

  const restoreOnceRef = useRef(runStoryboardVideoBatchRestoreOnce)
  restoreOnceRef.current = runStoryboardVideoBatchRestoreOnce
  const [storyboardVideoBatchRestoreRunner] = useState(() =>
    createCoalescedAsyncRunner(() => restoreOnceRef.current())
  )

  function restoreStoryboardVideoBatchIfNeeded(options?: {
    discoverServerTasks?: boolean
    waitForFollowHandoff?: boolean
  }) {
    if (
      typeof window === 'undefined' ||
      !pageMountedRef.current ||
      pageDisposedRef.current ||
      batchVideoSubmittingRef.current
    ) {
      return Promise.resolve()
    }
    if (options?.discoverServerTasks) serverDiscoveryRequestedRef.current = true
    if (options?.waitForFollowHandoff) followHandoffRequestedRef.current = true
    if (
      shouldDropImageBatchRestoreBecauseFollowing(videoBatchGen.isBatchFollowInFlight()) &&
      !followHandoffRequestedRef.current
    ) {
      return Promise.resolve()
    }
    return storyboardVideoBatchRestoreRunner.request()
  }

  function tryReopenStoryboardVideoModalAfterRefresh(fromScopeChange = false) {
    if (typeof window === 'undefined' || isVideoModalOpenRef.current) return
    if (!fromScopeChange && videoModalAutoReopenAttemptedRef.current) return

    const sessionScope = modalGenSessionScopeFromStore(useCreationStore.getState())
    const session = readStoryboardVideoModalGenSession(sessionScope)
    if (!session) return

    const { storyboardId, sceneIdx } = session
    if (isStoryboardVideoModalUserDismissed(storyboardId, sessionScope)) return
    if (sceneIdx < 0 || sceneIdx >= panelsRef.current.length) return

    videoModalAutoReopenAttemptedRef.current = true
    reopenVideoModalAt(sceneIdx)
  }

  function handleGlobalTrackTaskEvent(event: Event) {
    const detail = (event as CustomEvent<{ taskId?: number; taskType?: string | null }>).detail
    const ty = String(detail?.taskType ?? '')
      .trim()
      .toLowerCase()
      .replace(/-/g, '_')
    if (ty !== 'storyboard_video_prompt_batch' && ty !== 'storyboard_video_generate') return
    const taskId = Number(detail?.taskId)
    if (ty === 'storyboard_video_generate' && Number.isFinite(taskId) && taskId > 0) {
      const modalEntries = resolveStoryboardVideoGenEntriesByTaskId(
        useCreationStore.getState(),
        taskId,
        getRouteLikeSnapshot()
      )
      const modalEntry = modalEntries[0]
      if (modalEntry) {
        ackCreateFlowTaskCommand('track', taskId)
        const indexByStoryboard = panelsRef.current.findIndex(
          (_, index) => resolvePanelStoryboardId(index) === modalEntry.storyboardId
        )
        const sceneIdx =
          indexByStoryboard >= 0
            ? indexByStoryboard
            : modalEntry.sceneIdx >= 0 && modalEntry.sceneIdx < panelsRef.current.length
              ? modalEntry.sceneIdx
              : -1
        if (sceneIdx >= 0) {
          clearStoryboardVideoModalUserDismissed(
            modalGenSessionScopeFromStore(useCreationStore.getState())
          )
          openEditVideoModalAt(sceneIdx)
        }
        return
      }
    }
    ackCreateFlowTaskCommand('track', Number(detail?.taskId))
    videoBatchGen.onGlobalTrackTask(
      event,
      scriptPanelsRef.current,
      panelsRef.current,
      (next) => {
        if (pageDisposedRef.current) return
        onChangeRef.current(next)
      },
      (result) => {
        if (pageDisposedRef.current) return
        if (result.ok) {
          message.success('分镜视频批量生成完成')
        } else if (result.message && !shouldSilentStoryboardBatchToast(result.message)) {
          message.error(result.message)
        }
      }
    )
  }

  function handleGlobalStopTaskEvent(event: Event) {
    void videoBatchGen.onGlobalStopTask(event)
  }

  function handleGlobalResumeTaskEvent(event: Event) {
    const detail = (event as CustomEvent<{ taskId?: number; taskType?: string | null }>).detail
    const ty = String(detail?.taskType ?? '')
      .trim()
      .toLowerCase()
      .replace(/-/g, '_')
    if (ty !== 'storyboard_video_prompt_batch' && ty !== 'storyboard_video_generate') return
    ackCreateFlowTaskCommand('resume', Number(detail?.taskId))
    videoBatchGen.onGlobalResumeTask(
      event,
      scriptPanelsRef.current,
      panelsRef.current,
      (next) => {
        if (pageDisposedRef.current) return
        onChangeRef.current(next)
      },
      (result) => {
        if (pageDisposedRef.current) return
        if (result.ok) {
          message.success('分镜视频续生完成')
        } else if (result.message && !shouldSilentStoryboardBatchToast(result.message)) {
          if (result.message.includes('部分') || result.message.includes('续生')) {
            message.warning(result.message)
          } else {
            message.error(result.message)
          }
        }
      }
    )
  }

  function deliverPendingCreateFlowTaskCommands() {
    const acceptsOwnTask = (d: { taskType: string | null }) => {
      const ty = String(d.taskType ?? '')
        .trim()
        .toLowerCase()
        .replace(/-/g, '_')
      return ty === 'storyboard_video_prompt_batch' || ty === 'storyboard_video_generate'
    }
    const resume = consumePendingCreateFlowTaskCommand('resume', acceptsOwnTask)
    if (resume) {
      handleGlobalResumeTaskEvent(createFlowTaskCommandEvent('resume', resume))
    }
    const track = consumePendingCreateFlowTaskCommand('track', acceptsOwnTask)
    if (track) {
      handleGlobalTrackTaskEvent(createFlowTaskCommandEvent('track', track))
    }
  }

  const handleGlobalTrackTaskEventRef = useRef(handleGlobalTrackTaskEvent)
  handleGlobalTrackTaskEventRef.current = handleGlobalTrackTaskEvent
  const handleGlobalStopTaskEventRef = useRef(handleGlobalStopTaskEvent)
  handleGlobalStopTaskEventRef.current = handleGlobalStopTaskEvent
  const handleGlobalResumeTaskEventRef = useRef(handleGlobalResumeTaskEvent)
  handleGlobalResumeTaskEventRef.current = handleGlobalResumeTaskEvent

  useEffect(() => {
    pageMountedRef.current = true
    pageDisposedRef.current = false
    if (panelsRef.current.length === 0 && useCreationStore.getState().storyboardGenerationError) {
      useCreationStore.getState().clearStoryboardScriptGenerationOutcome()
    }
    const onTrack = (e: Event) => handleGlobalTrackTaskEventRef.current(e)
    const onStop = (e: Event) => handleGlobalStopTaskEventRef.current(e)
    const onResume = (e: Event) => handleGlobalResumeTaskEventRef.current(e)
    window.addEventListener('create-flow-track-task', onTrack)
    window.addEventListener('create-flow-stop-task', onStop)
    window.addEventListener('create-flow-resume-task', onResume)
    deliverPendingCreateFlowTaskCommands()
    if (useCreationStore.getState().isHydrated) {
      applyCreationStoreScopeLiveGenFromRoute(useCreationStore.getState(), getRouteLikeSnapshot())
      videoBatchGen.applyImmediatePanelLoadingRestore(scriptPanelsRef.current, panelsRef.current)
      mergeStoryboardVideoPanelUiFromStore()
      tryReopenStoryboardVideoModalAfterRefresh()
    }
    void restoreStoryboardVideoBatchIfNeeded({ discoverServerTasks: true })
    return () => {
      pageMountedRef.current = false
      pageDisposedRef.current = true
      storyboardVideoBatchRestoreRunner.dispose()
      restoreGenerationRef.current += 1
      void videoBatchGen.cancelResumeFollow()
      window.removeEventListener('create-flow-track-task', onTrack)
      window.removeEventListener('create-flow-stop-task', onStop)
      window.removeEventListener('create-flow-resume-task', onResume)
    }
  }, [])

  useEffect(() => {
    if (batchVideoSubmittingRef.current || panelVideoUiSyncDepthRef.current > 0) return
    mergeStoryboardVideoPanelUiFromStore()
  }, [statusSig, errorSig, batchTargetsSig, isGeneratingStoryboardVideo])

  useEffect(() => {
    if (!isHydrated || !pageMountedRef.current || pageDisposedRef.current) return
    panelVideoStoreRestoreDepthRef.current += 1
    try {
      applyCreationStoreScopeLiveGenFromRoute(useCreationStore.getState(), getRouteLikeSnapshot())
      videoBatchGen.applyImmediatePanelLoadingRestore(scriptPanelsRef.current, panelsRef.current)
      mergeStoryboardVideoPanelUiFromStore()
      tryReopenStoryboardVideoModalAfterRefresh()
    } finally {
      panelVideoStoreRestoreDepthRef.current -= 1
    }
  }, [isHydrated])

  useEffect(() => {
    if (
      !isHydrated ||
      !pageMountedRef.current ||
      pageDisposedRef.current ||
      batchVideoSubmittingRef.current
    ) {
      return
    }
    if (panelVideoStoreRestoreDepthRef.current > 0 || panelVideoUiSyncDepthRef.current > 0) return
    panelVideoStoreRestoreDepthRef.current += 1
    try {
      videoBatchGen.applyImmediatePanelLoadingRestore(scriptPanelsRef.current, panelsRef.current, {
        skipScopeHydrate: true
      })
    } finally {
      panelVideoStoreRestoreDepthRef.current -= 1
    }
  }, [
    isHydrated,
    panelsLength,
    scriptPanelsLength,
    statusSig,
    errorSig,
    isGeneratingStoryboardVideo,
    promptTid,
    videoTid
  ])

  const prevListSyncReadyRef = useRef<boolean | null>(null)
  useEffect(() => {
    const prev = prevListSyncReadyRef.current
    prevListSyncReadyRef.current = storyboardListSyncReady
    if (prev === null || prev === storyboardListSyncReady) return
    if (
      !storyboardListSyncReady ||
      !pageMountedRef.current ||
      pageDisposedRef.current ||
      !useCreationStore.getState().isHydrated
    ) {
      return
    }
    videoBatchGen.applyImmediatePanelLoadingRestore(scriptPanelsRef.current, panelsRef.current)
    mergeStoryboardVideoPanelUiFromStore()
    void restoreStoryboardVideoBatchIfNeeded({ discoverServerTasks: true })
  }, [storyboardListSyncReady])

  const prevScopeRef = useRef<readonly [unknown, unknown, unknown, unknown] | null>(null)
  useEffect(() => {
    const scope = [currentProjectId, currentEpisodeId, routeProjectId, routeEpisodeId] as const
    const previousScope = prevScopeRef.current
    prevScopeRef.current = scope
    if (!previousScope || scope.every((value, index) => value === previousScope[index])) return
    void videoBatchGen.cancelResumeFollow()
    void restoreStoryboardVideoBatchIfNeeded({
      discoverServerTasks: true,
      waitForFollowHandoff: true
    })
  }, [currentProjectId, currentEpisodeId, routeProjectId, routeEpisodeId])

  useEffect(() => {
    void restoreStoryboardVideoBatchIfNeeded()
  }, [
    isHydrated,
    currentProjectId,
    currentEpisodeId,
    promptTid,
    videoTid,
    scriptPanelsLength,
    panelsLength,
    routeProjectId,
    routeEpisodeId
  ])

  useCreateFlowScopeChangedResume(() => {
    tryReopenStoryboardVideoModalAfterRefresh(true)
    return restoreStoryboardVideoBatchIfNeeded({ discoverServerTasks: true })
  })

  return {
    videoBatchGen,
    pageDisposedRef,
    pageMountedRef,
    restoreStoryboardVideoBatchIfNeeded,
    mergeStoryboardVideoPanelUiFromStore
  }
}
