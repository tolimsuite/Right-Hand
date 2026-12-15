'use client'

import { hasLiveTaskSseFollow, isTerminalTaskStatus } from '~/hooks/use-task-sse-follow'
import { isUserTaskLocallyTerminal } from '~/hooks/use-task-ongoing'
import { routePathToCreationStep } from '~/utils/create-flow-routes'
import { resolveStoryScriptSaveContext } from '~/utils/story-script-save-context'
import { purgeTerminalStep3ModalSseTasks } from '~/utils/step3-live-gen-restore'
import {
  isFormImageAutoUseTaskType,
} from '~/utils/form-image-auto-use'
import { hasOngoingStep3FormImageTasks } from '~/utils/step3-form-image-task-registry'
import {
  parseBareFormSlotKey,
  parseFormEditorScopeKey
} from '~/utils/step3-form-editor-scope-key'
import { shouldOuterStartStep3TaskFollow } from '~/utils/scene-modal-outer-follow-handoff'
import {
  beginFlowTaskListQuietWindow,
  endFlowTaskListQuietWindow
} from '~/utils/user-task-list-flow-once'
import type { UserTaskRow } from '~/types/business-api'
import type { SceneGenerationStatus } from '~/stores/creation'
import {
  isFormImageUserTaskType,
  isOngoingUserTaskStatus,
  isStep3FormGenerateTaskType,
  isStep3FormRelatedTaskType,
  normUserTaskType,
  parseTaskId
} from './scp-task-utils'
import type { ScpCtx, TabKey } from './types'
import { createScpTaskListOps } from './scp-task-list-ops'
import { createScpTaskTerminalOps } from './scp-task-terminal-ops'

export interface ScpTaskRestoreApi {
  getRecentStep3TaskRow: (taskId: number) => UserTaskRow | undefined
  registerUnresolvedStep3OngoingTasksForTab: (
    tab: TabKey,
    options?: { skipReload?: boolean }
  ) => Promise<void>
  resumeStep3SseForActiveTab: (tab: TabKey, options?: { skipReload?: boolean }) => Promise<void>
  finalizeTerminalStep3TaskFromDetail: (
    taskId: number,
    tab: TabKey,
    detail: {
      status?: string | null
      taskType?: string | null
      resultData?: unknown
      errorMessage?: string | null
    }
  ) => Promise<boolean>
  finalizeTerminalStep3TasksForTab: (tab: TabKey) => Promise<void>
  ensureStep3TabGeneratingTasksFollowed: (tab: TabKey) => Promise<void>
  releaseStaleStep3FormImageTaskFollowsForTab: (tab: TabKey) => void
  syncStep3SseFollowForActiveTab: (tab: TabKey) => Promise<void>
  shouldFetchOngoingUserTaskList: () => boolean
  reloadOngoingTasks: (options?: { force?: boolean; mutate?: boolean }) => Promise<boolean>
  reconcileOngoingStep3TasksToUi: () => Promise<{
    coverFormIds: Set<number>
    coverAssetIds: Set<number>
    coverImageIds: Set<number>
  }>
  reconcileOngoingFormImageTasksToStep3Ui: () => Promise<Set<number>>
  resolveTabKeyForStep3OngoingRestore: () => TabKey
  resolveBackgroundTabsWithStep3OngoingWork: (displayTab: TabKey) => TabKey[]
  restoreAndTrackOngoingTasks: () => Promise<void>
}

export function useScpTaskRestore(ctx: ScpCtx): ScpTaskRestoreApi {
  const taskListOps = createScpTaskListOps(ctx)
  const {
    getRecentStep3TaskRow,
    shouldFetchOngoingUserTaskList,
    reloadOngoingTasks,
    reconcileOngoingStep3TasksToUi,
    reconcileOngoingFormImageTasksToStep3Ui
  } = taskListOps
  const { finalizeTerminalStep3TaskFromDetail, finalizeTerminalStep3TasksForTab } =
    createScpTaskTerminalOps(ctx, getRecentStep3TaskRow)

  async function registerUnresolvedStep3OngoingTasksForTab(
    tab: TabKey,
    options?: { skipReload?: boolean }
  ) {
    if (typeof window === 'undefined') return
    if (routePathToCreationStep(ctx.route().path) !== 'scene-character') return
    if (!options?.skipReload) {
      await reloadOngoingTasks({ force: true })
    }
    for (const t of ctx.ongoingTasks.get()) {
      if (!t || !isStep3FormRelatedTaskType(t.taskType) || !isOngoingUserTaskStatus(t.status)) continue
      const tid = parseTaskId(t.id)
      if (tid == null) continue
      if (ctx.store().taskIdsWithLocalFollowPaused.includes(tid)) continue
      if (isUserTaskLocallyTerminal(tid)) {
        ctx.removeTaskIdFromOngoingList(tid)
        continue
      }
      if (ctx.step3TaskIdToTab.get()[tid]) continue
      const resolved = ctx.resolveTabKeyForStep3TaskSnapshot(t)
      if (resolved == null || resolved !== tab) continue
      ctx.registerStep3OngoingTaskMeta(tid, resolved, t.taskType ?? null)
    }
  }

  async function resumeStep3SseForActiveTab(tab: TabKey, options?: { skipReload?: boolean }) {
    await registerUnresolvedStep3OngoingTasksForTab(tab, options)
    for (const [idStr, taskTab] of Object.entries(ctx.step3TaskIdToTab.get())) {
      const taskId = Number(idStr)
      if (!Number.isFinite(taskId) || taskTab !== tab) continue
      if (!ctx.prepareStep3TaskStreamForResume(taskId)) continue

      const row = getRecentStep3TaskRow(taskId)
      const stillOngoing =
        !isUserTaskLocallyTerminal(taskId) && (!row || isOngoingUserTaskStatus(row.status))

      if (!stillOngoing) {
        if (row && (isTerminalTaskStatus(row.status) || !isOngoingUserTaskStatus(row.status))) {
          await finalizeTerminalStep3TaskFromDetail(taskId, tab, row)
        } else {
          ctx.unregisterStep3TrackedTaskTab(taskId)
          ctx.removeTaskIdFromOngoingList(taskId)
          ctx.store().endStep3FormImageTaskFollow(taskId)
        }
        continue
      }

      const meta = ctx.step3TaskMetaById.get()[taskId]
      if (isFormImageUserTaskType(meta?.taskType) && row && isOngoingUserTaskStatus(row.status)) {
        ctx.applyStep3GeneratingFromTaskDetail(row)
      }
      void ctx.startTrackTask({
        taskId,
        taskType: meta?.taskType ?? row?.taskType ?? null,
        tab,
        skipPreSseHydrate: true
      })
    }
  }

  async function ensureStep3TabGeneratingTasksFollowed(tab: TabKey) {
    ctx.reapplyFormImageGeneratingSlotsFromActiveIds(tab)
    if (ctx.tabHasLiveStep3TaskSse(tab)) return
    const needsFollow =
      ctx.tabHasStep3GeneratingSlots(tab) ||
      ctx.tabHasStep3FormImageGenerating(tab) ||
      Object.values(ctx.step3TaskIdToTab.get()).includes(tab) ||
      ctx.hasUnresolvedOngoingStep3Tasks()
    if (!needsFollow) return
    await resumeStep3SseForActiveTab(tab, { skipReload: true })
  }

  function releaseStaleStep3FormImageTaskFollowsForTab(tab: TabKey) {
    for (const tid of [...ctx.store().step3FormImageTaskFollowTaskIds]) {
      const taskTab = ctx.step3TaskIdToTab.get()[tid]
      if (taskTab != null && taskTab !== tab) continue
      if (ctx.activeTaskStreamClosers.has(tid)) continue
      const row = getRecentStep3TaskRow(tid)
      if (row && isOngoingUserTaskStatus(row.status) && !isUserTaskLocallyTerminal(tid)) continue
      if (
        !row &&
        ctx.ongoingTasks.get().some(
          (t) => Number(t.id) === tid && isOngoingUserTaskStatus(t.status) && !isUserTaskLocallyTerminal(tid)
        )
      ) {
        continue
      }
      ctx.store().endStep3FormImageTaskFollow(tid)
    }
  }

  async function syncStep3SseFollowForActiveTab(tab: TabKey) {
    if (ctx.props().isExtracting) return
    ctx.pauseStep3SseForInactiveTabs(tab)
    ctx.reapplyFormImageGeneratingSlotsFromActiveIds(tab)

    const needsFollow =
      ctx.tabHasStep3GeneratingSlots(tab) ||
      ctx.tabHasStep3FormImageGenerating(tab) ||
      Object.values(ctx.step3TaskIdToTab.get()).includes(tab) ||
      ctx.hasUnresolvedOngoingStep3Tasks()

    if (!needsFollow) {
      releaseStaleStep3FormImageTaskFollowsForTab(tab)
      ctx.store().refreshStep3VisualGeneratingFlag()
      return
    }

    const hasListCache =
      ctx.recentStep3TaskRows.get().length > 0 || ctx.ongoingTasks.get().length > 0
    await reloadOngoingTasks({ force: !hasListCache })
    await finalizeTerminalStep3TasksForTab(tab)
    await resumeStep3SseForActiveTab(tab, { skipReload: true })
    await ensureStep3TabGeneratingTasksFollowed(tab)
    ctx.reapplyFormImageGeneratingSlotsFromActiveIds(tab)
    releaseStaleStep3FormImageTaskFollowsForTab(tab)
    ctx.store().refreshStep3VisualGeneratingFlag()
  }

  function resolveTabKeyForStep3OngoingRestore(): TabKey {
    if (Object.values(ctx.propFormGenerationStatus.get()).some((s) => s === 'generating')) return 'prop'
    if (Object.values(ctx.characterFormGenerationStatus.get()).some((s) => s === 'generating'))
      return 'character'
    if (Object.values(ctx.sceneGenerationStatus.get()).some((s) => s === 'generating')) return 'scene'
    return ctx.activeTab.get()
  }

  function resolveBackgroundTabsWithStep3OngoingWork(displayTab: TabKey): TabKey[] {
    const tabs = new Set<TabKey>()
    const addGeneratingTabs = (
      scene: Record<string | number, SceneGenerationStatus>,
      character: Record<string, SceneGenerationStatus>,
      prop: Record<string, SceneGenerationStatus>
    ) => {
      if (Object.values(scene).some((s) => s === 'generating')) tabs.add('scene')
      if (Object.values(character).some((s) => s === 'generating')) tabs.add('character')
      if (Object.values(prop).some((s) => s === 'generating')) tabs.add('prop')
    }
    addGeneratingTabs(
      ctx.sceneGenerationStatus.get(),
      ctx.characterFormGenerationStatus.get(),
      ctx.propFormGenerationStatus.get()
    )
    addGeneratingTabs(
      ctx.store().sceneGenerationStatus,
      ctx.store().characterFormGenerationStatus,
      ctx.store().propFormGenerationStatus
    )
    for (const blob of Object.values(ctx.store().step3GenVisualByScope || {})) {
      addGeneratingTabs(blob?.scene || {}, blob?.character || {}, blob?.prop || {})
      for (const snap of Object.values(blob?.modalSseTasks || {})) {
        const scopeKey = String(snap?.editorScopeKey || '').trim()
        if (/^scene-\d+$/i.test(scopeKey)) tabs.add('scene')
        else if (parseFormEditorScopeKey(scopeKey)?.tab === 'character') tabs.add('character')
        else if (parseFormEditorScopeKey(scopeKey)?.tab === 'prop') tabs.add('prop')
        else if (/^character-\d+$/i.test(scopeKey)) tabs.add('character')
        else if (/^prop-\d+$/i.test(scopeKey)) tabs.add('prop')
        else if (/^\d+-\d+$/.test(scopeKey)) {
          const bare = parseBareFormSlotKey(scopeKey)
          const ci = bare?.assetIndex
          const propOnly =
            ci != null &&
            ctx.propFormIdsByIndex.get()[ci]?.length &&
            !ctx.characterFormIdsByIndex.get()[ci]?.length
          if (propOnly) tabs.add('prop')
          else if (
            ci != null &&
            ctx.characterFormIdsByIndex.get()[ci]?.length &&
            !ctx.propFormIdsByIndex.get()[ci]?.length
          ) {
            tabs.add('character')
          }
        }
      }
    }
    tabs.delete(displayTab)
    return [...tabs]
  }

  async function restoreAndTrackOngoingTasks() {
    if (typeof window === 'undefined' || !ctx.assetPageMounted) return
    const req = ++ctx.restoreAndTrackRequestId
    if (ctx.restoreAndTrackOngoingTasksInFlight) {
      await ctx.restoreAndTrackOngoingTasksInFlight
    }
    if (!ctx.assetPageMounted || req !== ctx.restoreAndTrackRequestId) return

    const pending = (async () => {
    const saveCtx = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
    if (!ctx.assetPageMounted || !saveCtx) return

    const gen = ++ctx.restoreTasksGeneration
    beginFlowTaskListQuietWindow(saveCtx.projectId)
    try {
      const taskListOk = await reloadOngoingTasks({ force: true })
      if (gen !== ctx.restoreTasksGeneration) return
      await purgeTerminalStep3ModalSseTasks(ctx.store(), ctx.route())
      if (gen !== ctx.restoreTasksGeneration) return
      ctx.purgeNonOngoingModalSseTasksFromStore()
      ctx.syncGeneratingFromPersistedModalSseTasks()
      const cover = await reconcileOngoingStep3TasksToUi()
      if (gen !== ctx.restoreTasksGeneration) return
      ctx.clearStalePersistedGeneratingWithoutOngoingStep3Cover(cover)
      if (gen !== ctx.restoreTasksGeneration) return
      ctx.purgeStaleStep3FormImageGeneratingMarks(cover.coverFormIds)
      ctx.reconcileStep3GeneratingWithLoadedImages()
      if (gen !== ctx.restoreTasksGeneration) return
      await ctx.reconcileSettingCardGeneratingUiForOngoingTasks()

      const step3Tasks = ctx.ongoingTasks.get().filter(
        (t) => t && isStep3FormRelatedTaskType(t.taskType) && isOngoingUserTaskStatus(t.status)
      )
      const extractTask = ctx.ongoingTasks.get().find(
        (t) =>
          t && normUserTaskType(t.taskType) === 'asset_extract' && isOngoingUserTaskStatus(t.status)
      )

      for (const t of step3Tasks) {
        const tid = parseTaskId(t.id)
        if (tid == null) continue
        if (ctx.store().taskIdsWithLocalFollowPaused.includes(tid)) continue
        if (
          !shouldOuterStartStep3TaskFollow({
            taskId: tid,
            modalFollowSlotLive: hasLiveTaskSseFollow(tid),
            pageStreamAlreadyOpen: ctx.activeTaskStreamClosers.has(tid)
          })
        ) {
          continue
        }
        const tab = await ctx.resolveTabKeyForStep3OngoingTask(t)
        if (gen !== ctx.restoreTasksGeneration) return
        if (tab == null) continue
        ctx.registerStep3OngoingTaskMeta(tid, tab, t.taskType ?? null)
        if (tab !== ctx.activeTab.get()) continue
        if (
          !shouldOuterStartStep3TaskFollow({
            taskId: tid,
            modalFollowSlotLive: hasLiveTaskSseFollow(tid),
            pageStreamAlreadyOpen: ctx.activeTaskStreamClosers.has(tid)
          })
        ) {
          continue
        }
        void ctx.startTrackTask({
          taskId: tid,
          taskType: t.taskType ?? null,
          tab,
          skipPreSseHydrate: true
        })
      }

      if (extractTask?.id) {
        const extractId = Number(extractTask.id)
        const userPausedFollow =
          Number.isFinite(extractId) &&
          extractId > 0 &&
          ctx.store().taskIdsWithLocalFollowPaused.includes(extractId)
        if (
          !userPausedFollow &&
          !ctx.activeTaskStreamClosers.has(extractId) &&
          !ctx.activeTrackedTaskIds.get().includes(extractId)
        ) {
          void ctx.startTrackTask({
            taskId: extractId,
            taskType: extractTask.taskType ?? null,
            tab: ctx.activeTab.get()
          })
        }
      } else if (taskListOk && ctx.store().isExtractingAssets) {
        const scopeKey = ctx.store().step3GenVisualScopeKey()
        const shellLive = ctx.store().getAssetExtractShellLiveTaskId()
        const followId = ctx.store().getAssetExtractFollowTask(scopeKey)
        if (shellLive || followId) {
        } else {
          ctx.store().finishAssetExtractUiForCurrentScope()
        }
      }

      if (gen !== ctx.restoreTasksGeneration) return
      ctx.purgeStaleStep3FormImageGeneratingMarks(cover.coverFormIds)
      if (hasOngoingStep3FormImageTasks()) {
        for (const tab of ['scene', 'character', 'prop'] as TabKey[]) {
          ctx.reapplyFormImageGeneratingSlotsFromActiveIds(tab)
        }
      }
      ctx.reconcileStep3GeneratingWithLoadedImages()
      ctx.store().refreshStep3VisualGeneratingFlag()
      await ctx.recoverStaleGeneratingAfterCompletedFormImageTasks()
      for (const tab of ['scene', 'character', 'prop'] as TabKey[]) {
        await finalizeTerminalStep3TasksForTab(tab)
      }
      ctx.purgeStaleStep3FormImageGeneratingMarks(new Set())
      ctx.reconcileStep3GeneratingWithLoadedImages()
      ctx.store().refreshStep3VisualGeneratingFlag()
    } catch {
    } finally {
      endFlowTaskListQuietWindow(saveCtx.projectId)
    }
    })()

    ctx.restoreAndTrackOngoingTasksInFlight = pending
    try {
      await pending
    } finally {
      if (ctx.restoreAndTrackOngoingTasksInFlight === pending) {
        ctx.restoreAndTrackOngoingTasksInFlight = null
      }
    }
  }

  return {
    getRecentStep3TaskRow,
    registerUnresolvedStep3OngoingTasksForTab,
    resumeStep3SseForActiveTab,
    finalizeTerminalStep3TaskFromDetail,
    finalizeTerminalStep3TasksForTab,
    ensureStep3TabGeneratingTasksFollowed,
    releaseStaleStep3FormImageTaskFollowsForTab,
    syncStep3SseFollowForActiveTab,
    shouldFetchOngoingUserTaskList,
    reloadOngoingTasks,
    reconcileOngoingStep3TasksToUi,
    reconcileOngoingFormImageTasksToStep3Ui,
    resolveTabKeyForStep3OngoingRestore,
    resolveBackgroundTabsWithStep3OngoingWork,
    restoreAndTrackOngoingTasks
  }
}
