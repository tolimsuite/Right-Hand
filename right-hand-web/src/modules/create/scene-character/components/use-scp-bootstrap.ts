'use client'

import { message } from 'antd'
import { applyStep3GenVisualFromRoute,waitForCreationStoreHydrated } from '~/hooks/use-creation-store-hydration'
import {
ackCreateFlowTaskCommand,
consumePendingCreateFlowTaskCommand
} from '~/utils/create-flow-task-command'
import { clearStep3FormImageTaskRegistry,rejectAllStep3FormImageTaskWaiters } from '~/utils/step3-form-image-task-registry'
import { clearStep3SseConcurrencyGate } from '~/utils/step3-sse-concurrency-gate'
import { isStep3ResumableTaskType,resumeUserTask } from '~/utils/task-partial-failed'
import {
acceptsStep3TrackCommand,
isStoryboardScriptBatchTaskType,
normUserTaskType
} from './scp-task-utils'
import { SCP_ACTIVE_TAB_SESSION_PREFIX,type ScpCtx,type TabKey } from './types'

export interface ScpBootstrapApi {
  stopOngoingTaskStreamForRouteContextChange: () => void
  runProjectAssetBootstrap: (epoch: number) => Promise<void>
  scheduleProjectAssetBootstrap: () => void
  handleTrackTaskFromGlobal: (payload?: { taskId?: number; taskType?: string | null }) => void
  handleStopTaskFromGlobal: (payload?: { taskId?: number; silent?: boolean }) => void
  handleTrackTaskEvent: (event: Event) => void
  handleResumeTaskFromGlobal: (payload?: { taskId?: number; taskType?: string | null }) => Promise<void>
  handleResumeTaskEvent: (event: Event) => void
  deliverPendingCreateFlowTaskCommands: () => void
  handleStopTaskEvent: (event: Event) => void
  handleOnboardingPrepareAnchor: (e: Event) => void
}

export function useScpBootstrap(ctx: ScpCtx): ScpBootstrapApi {
  function stopOngoingTaskStreamForRouteContextChange() {
    ctx.taskFollowSession++
    ctx.restoreTasksGeneration += 1
    ctx.restoreAndTrackRequestId += 1
    rejectAllStep3FormImageTaskWaiters()
    clearStep3FormImageTaskRegistry()
    ctx.clearActiveTaskStream()
    clearStep3SseConcurrencyGate()
    ctx.pendingFormGenBusy.set({})
    ctx.settingCardGenBusyByImageId.set({})
    ctx.clearStep3ActiveFormImageGeneratingIds()
    ctx.step3TaskIdToTab.set({})
    ctx.step3TaskMetaById.set({})
    ctx.step3SseTabSwitchClosing.clear()
    ctx.clearStep3TabTaskProgress()
  }

  async function runProjectAssetBootstrap(epoch: number) {
    ctx.step3AssetBootstrapReady.set(false)
    ctx.store().setStep3AssetListSyncReady(false)
    try {
      await waitForCreationStoreHydrated(ctx.store(), ctx.route())
      if (epoch !== ctx.projectAssetBootstrapEpoch) return

      const nextScopeKey = ctx.store().step3GenVisualScopeKey()
      const cachedExtractUi = ctx.store().extractUiByScope[nextScopeKey]
      if (cachedExtractUi?.isExtractingAssets && !ctx.store().isExtractingAssets) {
        ctx.store().applyExtractUiFromScopeKey(nextScopeKey)
      }

      const scopeChanged =
        ctx.assetRouteWatchBootstrapped &&
        ctx.lastStep3VisualScopeKey.get() &&
        ctx.lastStep3VisualScopeKey.get() !== nextScopeKey

      ctx.clearPersonalAssetPayload()
      if (scopeChanged) {
        stopOngoingTaskStreamForRouteContextChange()
        ctx.defaultTextModelCode.set('')
      }
      ctx.assetRouteWatchBootstrapped = true

      ctx.store().applyOptionalModelCodesFromScopeKey(nextScopeKey)
      applyStep3GenVisualFromRoute(ctx.store(), ctx.route())
      ctx.store().refreshStep3VisualGeneratingFlag()
      ctx.sceneGenerationStatus.set({ ...ctx.store().sceneGenerationStatus })
      ctx.characterFormGenerationStatus.set({ ...ctx.store().characterFormGenerationStatus })
      ctx.propFormGenerationStatus.set({ ...ctx.store().propFormGenerationStatus })

      if (epoch !== ctx.projectAssetBootstrapEpoch) return

      const pid = ctx.store().currentProjectId
      let savedTab: TabKey | null = null
      if (pid != null && Number.isFinite(Number(pid)) && typeof window !== 'undefined') {
        try {
          const raw = window.sessionStorage.getItem(`${SCP_ACTIVE_TAB_SESSION_PREFIX}${Number(pid)}`)
          if (raw === 'scene' || raw === 'character' || raw === 'prop') savedTab = raw
        } catch {
        }
      }

      const displayTab: TabKey = savedTab ?? ctx.activeTab.get()
      if (displayTab !== ctx.activeTab.get()) {
        ctx.suppressActiveTabAssetLoadOnce = true
        ctx.activeTab.set(displayTab)
      }

      const hasOngoingVisualWork = ctx.hasOngoingStep3VisualWork()
      const backgroundTabs = hasOngoingVisualWork
        ? ctx.resolveBackgroundTabsWithStep3OngoingWork(displayTab)
        : []

      await ctx.loadPersonalAssetsForTab(displayTab)
      if (epoch !== ctx.projectAssetBootstrapEpoch) return

      for (const tab of backgroundTabs) {
        await ctx.loadPersonalAssetsForTab(tab, { background: true })
        if (epoch !== ctx.projectAssetBootstrapEpoch) return
      }
      await ctx.restoreAndTrackOngoingTasks()

      if (epoch !== ctx.projectAssetBootstrapEpoch) return
      ctx.lastStep3VisualScopeKey.set(nextScopeKey)
    } finally {
      if (epoch === ctx.projectAssetBootstrapEpoch) {
        ctx.step3AssetBootstrapReady.set(true)
        ctx.store().setStep3AssetListSyncReady(true)
      }
    }
  }

  function scheduleProjectAssetBootstrap() {
    if (!ctx.assetPageMounted) return
    ctx.projectAssetBootstrapEpoch++
    const epoch = ctx.projectAssetBootstrapEpoch
    if (ctx.projectAssetBootstrapDebounceTimer) clearTimeout(ctx.projectAssetBootstrapDebounceTimer)
    ctx.projectAssetBootstrapDebounceTimer = setTimeout(() => {
      ctx.projectAssetBootstrapDebounceTimer = null
      if (!ctx.assetPageMounted || epoch !== ctx.projectAssetBootstrapEpoch) return
      void runProjectAssetBootstrap(epoch)
    }, 48)
  }

  function handleTrackTaskFromGlobal(payload?: { taskId?: number; taskType?: string | null }) {
    if (isStoryboardScriptBatchTaskType(payload?.taskType)) return
    const taskId = Number(payload?.taskId)
    if (!Number.isFinite(taskId) || taskId <= 0) return
    if (acceptsStep3TrackCommand(payload)) {
      ackCreateFlowTaskCommand('track', taskId)
    }
    void ctx.startTrackTask({ taskId, taskType: payload?.taskType ?? null, tab: ctx.activeTab.get() })
  }

  function handleStopTaskFromGlobal(payload?: { taskId?: number; silent?: boolean }) {
    const taskId = Number(payload?.taskId)
    if (!Number.isFinite(taskId) || taskId <= 0) return
    const tracked =
      ctx.activeTaskStreamClosers.has(taskId) ||
      ctx.activeTrackedTaskIds.get().includes(taskId) ||
      ctx.step3TaskIdToTab.get()[taskId] != null
    if (!tracked) return
    ctx.taskFollowSession++
    const scopeKey = ctx.store().step3GenVisualScopeKey()
    if (ctx.store().getAssetExtractFollowTask(scopeKey) === taskId) {
      ctx.store().finishAssetExtractUiForCurrentScope()
    } else {
      ctx.unregisterStep3TrackedTaskTab(taskId)
    }
    if (
      ctx.activeTaskStreamClosers.has(taskId) ||
      ctx.store().step3FormImageTaskFollowTaskIds.includes(taskId)
    ) {
      ctx.store().endStep3FormImageTaskFollow(taskId)
    }
    ctx.clearActiveTaskStream(taskId)
    ctx.activeTrackedTaskIds.set(ctx.activeTrackedTaskIds.get().filter((id) => id !== taskId))
    if (!payload?.silent) {
      message.info('已停止本页任务进度展示')
    }
  }

  function handleTrackTaskEvent(event: Event) {
    const customEvent = event as CustomEvent<{ taskId?: number; taskType?: string | null }>
    handleTrackTaskFromGlobal(customEvent.detail)
  }

  async function handleResumeTaskFromGlobal(payload?: { taskId?: number; taskType?: string | null }) {
    if (isStoryboardScriptBatchTaskType(payload?.taskType)) return
    const taskId = Number(payload?.taskId)
    if (!Number.isFinite(taskId) || taskId <= 0) return
    const ty = normUserTaskType(payload?.taskType)
    if (!isStep3ResumableTaskType(ty)) return
    ackCreateFlowTaskCommand('resume', taskId)
    try {
      await resumeUserTask(taskId, ty)
      if (typeof window !== 'undefined') {
        window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
      }
      await ctx.startTrackTask({ taskId, taskType: payload?.taskType ?? null, tab: ctx.activeTab.get() })
    } catch (e: unknown) {
      const err = e as { msg?: string; message?: string }
      message.error(err?.msg || err?.message || '续生失败')
    }
  }

  function handleResumeTaskEvent(event: Event) {
    const customEvent = event as CustomEvent<{ taskId?: number; taskType?: string | null }>
    void handleResumeTaskFromGlobal(customEvent.detail)
  }

  function deliverPendingCreateFlowTaskCommands() {
    const resume = consumePendingCreateFlowTaskCommand(
      'resume',
      (d) => isStep3ResumableTaskType(d.taskType)
    )
    if (resume) {
      void handleResumeTaskFromGlobal(resume)
    }
    const track = consumePendingCreateFlowTaskCommand('track', (d) => acceptsStep3TrackCommand(d))
    if (track) {
      handleTrackTaskFromGlobal(track)
    }
  }

  function handleStopTaskEvent(event: Event) {
    const customEvent = event as CustomEvent<{ taskId?: number }>
    handleStopTaskFromGlobal(customEvent.detail)
  }

  function handleOnboardingPrepareAnchor(e: Event) {
    const anchor = (e as CustomEvent<{ anchor?: string }>).detail?.anchor
    if (anchor === 'scp-batch-ops') {
      ctx.batchOpsDropdownOpen.set(false)
      return
    }
    if (anchor === 'scp-batch-form-generate' || anchor === 'scp-batch-image-generate') {
      ctx.batchOpsDropdownOpen.set(true)
    }
  }

  return {
    stopOngoingTaskStreamForRouteContextChange,
    runProjectAssetBootstrap,
    scheduleProjectAssetBootstrap,
    handleTrackTaskFromGlobal,
    handleStopTaskFromGlobal,
    handleTrackTaskEvent,
    handleResumeTaskFromGlobal,
    handleResumeTaskEvent,
    deliverPendingCreateFlowTaskCommands,
    handleStopTaskEvent,
    handleOnboardingPrepareAnchor
  }
}
