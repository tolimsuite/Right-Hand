'use client'


import { useEffect, useRef, useState, type MutableRefObject } from 'react'
import { useCreationStore } from '~/stores/creation'
import { getRouteLikeSnapshot, useRouteLike } from '~/composables/use-route-like'
import { useStoryboardScriptBatchGenerate } from '~/composables/use-storyboard-script-batch-generate'
import { useStoryboardImageBatchGenerate } from '~/composables/use-storyboard-image-batch-generate'
import { useStoryboardWorkbenchMutations } from '~/composables/use-storyboard-workbench-mutations'
import { waitForCreationStoreHydrated } from '~/composables/use-creation-store-hydration'
import { useCreateFlowScopeChangedResume } from '~/composables/use-create-flow-live-gen-resume'
import { applyStoryboardScriptPanelsFromApi } from '~/composables/use-create-flow-storyboard-sync'
import {
  getPersistedStoryboardScriptPanels,
  stripStoryboardScriptSkeletonPanels
} from '~/utils/storyboard-panel-map'
import { STORYBOARD_IMAGE_GEN_SSE_TERMINAL_EVENT } from '~/composables/use-storyboard-image-generate-task'
import { ONBOARDING_PREPARE_ANCHOR_EVENT } from '~/utils/onboarding-dom'
import { createStoryboardScriptTaskCommandHandlers } from './storyboard-script-task-commands'
import { createStoryboardScriptImageModalBridge } from './storyboard-script-image-modal-bridge'
import { type StoryboardPanel } from './storyboard-script-shared'
import { useStoryboardScriptGenerationActions } from './use-storyboard-script-generation-actions'
import { useStoryboardScriptImageBatchRestore } from './use-storyboard-script-image-batch-restore'

export function useStoryboardScriptGeneration(opts: {
  panelsRef: MutableRefObject<StoryboardPanel[]>
  onChangeRef: MutableRefObject<(panels: StoryboardPanel[]) => void>
  onGenerationCompleteRef: MutableRefObject<(panels: StoryboardPanel[]) => void>
  isImageModalOpenRef: MutableRefObject<boolean>
  currentPanelIndexRef: MutableRefObject<number>
  setCurrentPanelIndex: (v: number) => void
  setIsImageModalOpen: (v: boolean) => void
  setToolbarOpsOpen: (v: boolean) => void
  storyboardListSyncReadyRef: MutableRefObject<boolean>
  storyboardListSyncReady: boolean
  scriptManualAgentModelPickRef: MutableRefObject<boolean>
}) {
  const {
    panelsRef,
    onChangeRef,
    onGenerationCompleteRef,
    isImageModalOpenRef,
    currentPanelIndexRef,
    setCurrentPanelIndex,
    setIsImageModalOpen,
    setToolbarOpsOpen,
    storyboardListSyncReadyRef,
    storyboardListSyncReady,
    scriptManualAgentModelPickRef
  } = opts

  const route = useRouteLike()
  const wb = useStoryboardWorkbenchMutations()
  const storyboardScriptGen = useStoryboardScriptBatchGenerate()
  const storyboardImageBatchGen = useStoryboardImageBatchGenerate()
  const getStore = () => useCreationStore.getState()

  const isHydrated = useCreationStore((s) => s.isHydrated)
  const currentProjectId = useCreationStore((s) => s.currentProjectId)
  const currentEpisodeId = useCreationStore((s) => s.currentEpisodeId)
  const isGeneratingStoryboard = useCreationStore((s) => s.isGeneratingStoryboard)
  const isGeneratingStoryboardImageBatch = useCreationStore(
    (s) => s.isGeneratingStoryboardImageBatch
  )
  const storyboardGenerationError = useCreationStore((s) => s.storyboardGenerationError)
  const storyboardImageBatchActiveTaskId = useCreationStore(
    (s) => s.storyboardImageBatchActiveTaskId
  )
  const storyboardImageBatchActiveImageTaskId = useCreationStore(
    (s) => s.storyboardImageBatchActiveImageTaskId
  )

  const pageDisposedRef = useRef(false)
  const pageMountedRef = useRef(false)
  const generationStoppedRef = useRef(false)
  const storyboardRestoreGenerationRef = useRef(0)
  const panelImageStoreRestoreDepthRef = useRef(0)
  const modalAutoReopenAttemptedRef = useRef(false)
  const generationActions = useStoryboardScriptGenerationActions({
    panelsRef,
    onChangeRef,
    onGenerationCompleteRef,
    scriptManualAgentModelPickRef,
    pageDisposedRef,
    generationStoppedRef,
    storyboardScriptGen,
    storyboardImageBatchGen,
    workbench: wb,
    storyboardListSyncReadyRef
  })
  const {
    isResumingPartialFailed,
    hasOngoingStoryboardScriptGenWork,
    prepareGeneratingProgress,
    clearStoryboardScriptToEmptyState,
    syncStoryboardScriptPanelsFromTaskResult,
    refreshPanelsFromStoryboardListApi,
    startGeneration,
    stopGeneration,
    handleResumePartialFailed,
    handleBatchGenerateStoryboardImages,
    stopImageBatchGeneration
  } = generationActions


  const storyboardScriptRestoreTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)

  function scheduleRestoreStoryboardScriptGenerationIfNeeded() {
    if (typeof window === 'undefined' || !pageMountedRef.current || pageDisposedRef.current) return
    if (storyboardScriptRestoreTimerRef.current) {
      clearTimeout(storyboardScriptRestoreTimerRef.current)
    }
    storyboardScriptRestoreTimerRef.current = setTimeout(() => {
      storyboardScriptRestoreTimerRef.current = null
      void restoreStoryboardScriptGenerationIfNeeded()
    }, 48)
  }

  async function restoreStoryboardScriptGenerationIfNeeded() {
    if (typeof window === 'undefined' || !pageMountedRef.current || pageDisposedRef.current) return

    await waitForCreationStoreHydrated(getStore(), getRouteLikeSnapshot())
    if (!pageMountedRef.current || pageDisposedRef.current) return

    const preferredTaskId = Number(getStore().storyboardScriptActiveTaskId)
    if (storyboardScriptGen.isFollowingTask(preferredTaskId)) return

    storyboardScriptGen.cancelResumeFollow()
    const gen = ++storyboardRestoreGenerationRef.current
    await storyboardScriptGen.restoreOngoingGenerationIfNeeded(
      panelsRef.current,
      (next) => {
        if (
          !pageMountedRef.current ||
          pageDisposedRef.current ||
          gen !== storyboardRestoreGenerationRef.current
        ) {
          return
        }
        syncStoryboardScriptPanelsFromTaskResult(next)
      },
      () => {
        if (
          !pageMountedRef.current ||
          pageDisposedRef.current ||
          gen !== storyboardRestoreGenerationRef.current
        ) {
          return
        }
        prepareGeneratingProgress()
      }
    )
  }

  const { restoreStoryboardImageBatchIfNeeded, disposeStoryboardImageBatchRestore } =
    useStoryboardScriptImageBatchRestore({
      panelsRef,
      onChangeRef,
      pageMountedRef,
      pageDisposedRef,
      imageBatchGenerate: storyboardImageBatchGen,
      workbench: wb
    })


  const { tryReopenStoryboardImageModalAfterRefresh, handleImageModalClosed } =
    createStoryboardScriptImageModalBridge({
      panelsRef,
      isImageModalOpenRef,
      currentPanelIndexRef,
      modalAutoReopenAttemptedRef,
      setCurrentPanelIndex,
      setIsImageModalOpen,
      refreshPanelsFromStoryboardListApi,
      restoreStoryboardImageBatchIfNeeded: () => restoreStoryboardImageBatchIfNeeded()
    })


  const {
    handleGlobalTrackTaskEvent,
    handleGlobalResumeTaskEvent,
    handleGlobalRestartTaskEvent,
    deliverPendingCreateFlowTaskCommands,
    handleGlobalStopTaskEvent,
    handleOnboardingPrepareAnchor
  } = createStoryboardScriptTaskCommandHandlers({
    storyboardScriptGen,
    storyboardImageBatchGen,
    pageDisposedRef,
    generationStoppedRef,
    onChangeRef,
    onGenerationCompleteRef,
    prepareGeneratingProgress,
    syncStoryboardScriptPanelsFromTaskResult,
    handleResumePartialFailed,
    startGeneration,
    setToolbarOpsOpen
  })


  const startGenerationRef = useRef(startGeneration)
  startGenerationRef.current = startGeneration
  const scheduleRestoreRef = useRef(scheduleRestoreStoryboardScriptGenerationIfNeeded)
  scheduleRestoreRef.current = scheduleRestoreStoryboardScriptGenerationIfNeeded
  const restoreImageBatchRef = useRef(restoreStoryboardImageBatchIfNeeded)
  restoreImageBatchRef.current = restoreStoryboardImageBatchIfNeeded
  const tryReopenRef = useRef(tryReopenStoryboardImageModalAfterRefresh)
  tryReopenRef.current = tryReopenStoryboardImageModalAfterRefresh

  useEffect(() => {
    pageMountedRef.current = true
    pageDisposedRef.current = false
    const stripped = stripStoryboardScriptSkeletonPanels(panelsRef.current)
    const persisted = getPersistedStoryboardScriptPanels(stripped)
    const store = getStore()
    const hasOngoingScriptGen =
      store.isGeneratingStoryboard ||
      !!store.storyboardScriptActiveTaskId ||
      store.isGeneratingStoryboardImageBatch
    if (persisted.length === 0) {
      if (
        !hasOngoingScriptGen &&
        (panelsRef.current.length > 0 || store.storyboardGenerationError)
      ) {
        clearStoryboardScriptToEmptyState()
        onChangeRef.current([])
      }
    } else if (stripped.length !== panelsRef.current.length) {
      applyStoryboardScriptPanelsFromApi(stripped)
    }
    window.addEventListener('create-flow-stop-task', handleGlobalStopTaskEvent)
    window.addEventListener('create-flow-track-task', handleGlobalTrackTaskEvent)
    window.addEventListener('create-flow-restart-task', handleGlobalRestartTaskEvent)
    window.addEventListener('create-flow-resume-task', handleGlobalResumeTaskEvent)
    window.addEventListener(
      STORYBOARD_IMAGE_GEN_SSE_TERMINAL_EVENT,
      storyboardImageBatchGen.onStoryboardImageGenSseTerminal
    )
    window.addEventListener(
      ONBOARDING_PREPARE_ANCHOR_EVENT,
      handleOnboardingPrepareAnchor as EventListener
    )
    deliverPendingCreateFlowTaskCommands()
    if (getStore().isHydrated) {
      storyboardImageBatchGen.applyImmediatePanelLoadingRestore(panelsRef.current)
      tryReopenRef.current()
    }
    scheduleRestoreRef.current()
    void restoreImageBatchRef.current({ discoverServerTasks: true })

    return () => {
      pageMountedRef.current = false
      pageDisposedRef.current = true
      disposeStoryboardImageBatchRestore()
      storyboardRestoreGenerationRef.current += 1
      storyboardScriptGen.cancelResumeFollow()
      void storyboardImageBatchGen.cancelResumeFollow()
      if (storyboardScriptRestoreTimerRef.current) {
        clearTimeout(storyboardScriptRestoreTimerRef.current)
        storyboardScriptRestoreTimerRef.current = null
      }
      window.removeEventListener('create-flow-stop-task', handleGlobalStopTaskEvent)
      window.removeEventListener('create-flow-track-task', handleGlobalTrackTaskEvent)
      window.removeEventListener('create-flow-restart-task', handleGlobalRestartTaskEvent)
      window.removeEventListener('create-flow-resume-task', handleGlobalResumeTaskEvent)
      window.removeEventListener(
        STORYBOARD_IMAGE_GEN_SSE_TERMINAL_EVENT,
        storyboardImageBatchGen.onStoryboardImageGenSseTerminal
      )
      window.removeEventListener(
        ONBOARDING_PREPARE_ANCHOR_EVENT,
        handleOnboardingPrepareAnchor as EventListener
      )
    }
  }, [])

  const storyboardEmptyErrorClearingRef = useRef(false)
  const persistedPanelsLength = getPersistedStoryboardScriptPanels(panelsRef.current).length
  useEffect(() => {
    if (persistedPanelsLength > 0 || isGeneratingStoryboard || isGeneratingStoryboardImageBatch) {
      return
    }
    if (!storyboardGenerationError) return
    if (storyboardEmptyErrorClearingRef.current) return
    storyboardEmptyErrorClearingRef.current = true
    try {
      clearStoryboardScriptToEmptyState()
      if (panelsRef.current.length > 0) {
        onChangeRef.current([])
      }
    } finally {
      storyboardEmptyErrorClearingRef.current = false
    }
  }, [
    persistedPanelsLength,
    storyboardGenerationError,
    isGeneratingStoryboard,
    isGeneratingStoryboardImageBatch
  ])

  useEffect(() => {
    scheduleRestoreRef.current()

  }, [isHydrated, currentProjectId, currentEpisodeId, route.query.projectId, route.query.episodeId])

  useCreateFlowScopeChangedResume(() => {
    tryReopenRef.current(true)
    scheduleRestoreRef.current()
    return restoreImageBatchRef.current({ discoverServerTasks: true })
  })

  const panelsLength = panelsRef.current.length
  useEffect(() => {
    if (
      !isHydrated ||
      typeof window === 'undefined' ||
      !pageMountedRef.current ||
      pageDisposedRef.current ||
      panelImageStoreRestoreDepthRef.current > 0
    ) {
      return
    }
    panelImageStoreRestoreDepthRef.current += 1
    try {
      storyboardImageBatchGen.applyImmediatePanelLoadingRestore(panelsRef.current)
      tryReopenRef.current()
    } finally {
      panelImageStoreRestoreDepthRef.current -= 1
    }
  }, [isHydrated, panelsLength])

  const prevListSyncReadyRef = useRef(storyboardListSyncReady)
  useEffect(() => {
    const prev = prevListSyncReadyRef.current
    prevListSyncReadyRef.current = storyboardListSyncReady
    if (storyboardListSyncReady === prev) return
    if (
      !storyboardListSyncReady ||
      typeof window === 'undefined' ||
      !pageMountedRef.current ||
      pageDisposedRef.current ||
      !getStore().isHydrated
    ) {
      return
    }
    if (panelImageStoreRestoreDepthRef.current > 0) return
    panelImageStoreRestoreDepthRef.current += 1
    try {
      storyboardImageBatchGen.applyImmediatePanelLoadingRestore(panelsRef.current)
    } finally {
      panelImageStoreRestoreDepthRef.current -= 1
    }
    void restoreImageBatchRef.current({ discoverServerTasks: true })
  }, [storyboardListSyncReady])

  const prevScopeRef = useRef<readonly [unknown, unknown, unknown, unknown] | null>(null)
  useEffect(() => {
    const scope = [
      currentProjectId,
      currentEpisodeId,
      route.query.projectId,
      route.query.episodeId
    ] as const
    const previousScope = prevScopeRef.current
    prevScopeRef.current = scope
    if (!previousScope || scope.every((value, index) => value === previousScope[index])) return
    void storyboardImageBatchGen.cancelResumeFollow()
    void restoreImageBatchRef.current({
      discoverServerTasks: true,
      waitForFollowHandoff: true
    })
  }, [currentProjectId, currentEpisodeId, route.query.projectId, route.query.episodeId])

  useEffect(() => {
    void restoreImageBatchRef.current()

  }, [
    isHydrated,
    currentProjectId,
    currentEpisodeId,
    isGeneratingStoryboardImageBatch,
    storyboardImageBatchActiveTaskId,
    storyboardImageBatchActiveImageTaskId,
    persistedPanelsLength,
    route.query.projectId,
    route.query.episodeId
  ])

  return {
    storyboardScriptGen,
    storyboardImageBatchGen,
    pageMountedRef,
    pageDisposedRef,
    generationStoppedRef,
    isResumingPartialFailed,
    hasOngoingStoryboardScriptGenWork,
    startGeneration,
    stopGeneration,
    handleResumePartialFailed,
    handleBatchGenerateStoryboardImages,
    stopImageBatchGeneration,
    restoreStoryboardImageBatchIfNeeded,
    scheduleRestoreStoryboardScriptGenerationIfNeeded,
    handleImageModalClosed,
    refreshPanelsFromStoryboardListApi
  }
}
