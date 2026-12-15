'use client'

import { useEffect,useRef,useState,type MutableRefObject } from 'react'
import { useCreateFlowScopeChangedResume } from '~/composables/use-create-flow-live-gen-resume'
import { useStoryboardAudioBatchGenerate } from '~/composables/use-storyboard-audio-batch-generate'
import { useStoryboardDubbingBackgroundRestore } from '~/composables/use-storyboard-dubbing-background-restore'
import { useCreationStore } from '~/stores/creation'
import type { DubbingPanel,StoryboardPanel,StoryboardVideoPanel } from '~/types'
import { createCoalescedAsyncRunner } from '~/utils/coalesced-async-runner'

export function useDubbingStepRestore(opts: {
  panelsRef: MutableRefObject<DubbingPanel[]>
  scriptPanelsRef: MutableRefObject<StoryboardPanel[]>
  videoPanelsRef: MutableRefObject<StoryboardVideoPanel[]>
  onChangeRef: MutableRefObject<(next: DubbingPanel[]) => void>
  onGeneratingRef: MutableRefObject<(v: boolean) => void>
  isHydrated: boolean
  currentProjectId: number | null
  currentEpisodeId: number | null
  routeProjectId: unknown
  routeEpisodeId: unknown
  panelsLength: number
}) {
  const {
    panelsRef,
    scriptPanelsRef,
    videoPanelsRef,
    onChangeRef,
    onGeneratingRef,
    isHydrated,
    currentProjectId,
    currentEpisodeId,
    routeProjectId,
    routeEpisodeId,
    panelsLength
  } = opts

  const dubbingBackgroundRestore = useStoryboardDubbingBackgroundRestore()
  const storyboardAudioBatchGen = useStoryboardAudioBatchGenerate()
  const pageDisposedRef = useRef(false)
  const pageMountedRef = useRef(false)
  const dubbingRestoreGenerationRef = useRef(0)
  const storyboardAudioFollowHandoffRequestedRef = useRef(false)

  async function runStoryboardDubbingRestoreOnce() {
    if (
      typeof window === 'undefined' ||
      !pageMountedRef.current ||
      pageDisposedRef.current ||
      !useCreationStore.getState().isHydrated
    ) {
      return
    }
    const gen = ++dubbingRestoreGenerationRef.current
    const restoreIsActive = () =>
      pageMountedRef.current && !pageDisposedRef.current && gen === dubbingRestoreGenerationRef.current
    const waitForFollowHandoff = storyboardAudioFollowHandoffRequestedRef.current
    storyboardAudioFollowHandoffRequestedRef.current = false
    if (waitForFollowHandoff) {
      await storyboardAudioBatchGen.waitForFollowIdle()
      if (!restoreIsActive()) return
    }
    await dubbingBackgroundRestore.restoreOngoingDubbingTasks(
      panelsRef.current,
      scriptPanelsRef.current,
      videoPanelsRef.current,
      (next) => {
        if (!restoreIsActive()) return
        onChangeRef.current(next)
      }
    )
    if (!restoreIsActive()) return
    await storyboardAudioBatchGen.restoreOngoingBatchIfNeeded({
      panels: panelsRef.current,
      scriptPanels: scriptPanelsRef.current,
      onPanelsUpdate: (next) => {
        if (!restoreIsActive()) return
        onChangeRef.current(next)
      },
      onGenerating: (v) => {
        if (!restoreIsActive()) return
        onGeneratingRef.current(v)
      }
    })
  }

  const restoreOnceRef = useRef(runStoryboardDubbingRestoreOnce)
  restoreOnceRef.current = runStoryboardDubbingRestoreOnce
  const [storyboardDubbingRestoreRunner] = useState(() =>
    createCoalescedAsyncRunner(() => restoreOnceRef.current())
  )

  function restoreStoryboardDubbingTasksIfNeeded() {
    if (
      typeof window === 'undefined' ||
      !pageMountedRef.current ||
      pageDisposedRef.current ||
      !useCreationStore.getState().isHydrated
    ) {
      return Promise.resolve()
    }
    return storyboardDubbingRestoreRunner.request()
  }

  useEffect(() => {
    pageMountedRef.current = true
    pageDisposedRef.current = false
    void restoreStoryboardDubbingTasksIfNeeded()
    return () => {
      pageMountedRef.current = false
      pageDisposedRef.current = true
      storyboardDubbingRestoreRunner.dispose()
      dubbingRestoreGenerationRef.current += 1
      dubbingBackgroundRestore.cancelPendingRestore()
      void storyboardAudioBatchGen.cancelResumeFollow()
    }
  }, [])

  const prevScopeRef = useRef<readonly [unknown, unknown, unknown, unknown] | null>(null)
  useEffect(() => {
    const scope = [currentProjectId, currentEpisodeId, routeProjectId, routeEpisodeId] as const
    const previousScope = prevScopeRef.current
    prevScopeRef.current = scope
    if (!previousScope || scope.every((value, index) => value === previousScope[index])) return
    dubbingRestoreGenerationRef.current += 1
    storyboardAudioFollowHandoffRequestedRef.current = true
    dubbingBackgroundRestore.cancelPendingRestore()
    void storyboardAudioBatchGen.cancelResumeFollow()
    void restoreStoryboardDubbingTasksIfNeeded()
  }, [currentProjectId, currentEpisodeId, routeProjectId, routeEpisodeId])

  useEffect(() => {
    if (!isHydrated) return
    void restoreStoryboardDubbingTasksIfNeeded()
  }, [isHydrated, currentProjectId, currentEpisodeId, routeProjectId, routeEpisodeId, panelsLength])

  useCreateFlowScopeChangedResume(() => {
    return restoreStoryboardDubbingTasksIfNeeded()
  })

  return {
    storyboardAudioBatchGen,
    restoreStoryboardDubbingTasksIfNeeded,
    pageDisposedRef
  }
}
