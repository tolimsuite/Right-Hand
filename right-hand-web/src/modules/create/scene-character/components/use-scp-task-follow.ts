'use client'

import { hasLiveTaskSseFollow,isUserTaskTerminal } from '~/hooks/use-task-sse-follow'
import { createTaskStream } from '~/hooks/use-task-stream'
import type { AssetExtractType } from '~/types/business-api'
import { userTaskDetailCached } from '~/utils/business-api'
import { inferExtractAssetTabFromSse } from '~/utils/infer-extract-asset-tab-from-sse'
import { settleStep3FlowLoadingState } from '~/utils/step3-live-gen-restore'
import {
drainStep3SseQueue,
hasStep3SseSlot,
releaseStep3SseSlot,
requeueStep3SseItemToEnd,
tryAcquireStep3SseSlot,
type Step3SseSlotOwner
} from '~/utils/step3-sse-concurrency-gate'
import { resolveStepIndexTotalFromSse } from '~/utils/task-sse-progress-text'
import { scheduleFlowUserTaskListRefresh } from '~/utils/user-task-list-flow-once'
import {
applyScpTaskFollowOutcome,
handleScpTaskFollowError,
type ScpTrackTaskPayload
} from './scp-task-follow-outcome'
import {
isFormImageOrCardUserTaskType,
isFormImageUserTaskType,
isStep3FormGenerateTaskType,
isStep3FormRelatedTaskType,
normUserTaskType,
normalizeTaskStreamToUserOutcome,
parseExtractTypesFromInputSnapshotRecord
} from './scp-task-utils'
import type { ScpCtx,TabKey,UserTaskSseOutcome } from './types'
import { raceFormImageSseOrPollTaskDone } from './use-scp-task-hydrate'

export interface ScpTaskFollowApi {
  applyAssetExtractUiForTask: (taskId: number) => Promise<void>
  noteStep3TaskSubmitted: () => void
  releaseStep3SseGateSlotAndDrain: (taskId: number) => void
  suspendStep3OuterSseForPreempt: (taskId: number) => void
  finishStep3SseTabSwitchClose: (taskId: number) => void
  prepareStep3TaskStreamForResume: (taskId: number) => boolean
  pauseStep3SseForInactiveTabs: (tab: TabKey) => void
  startTrackTask: (payload: ScpTrackTaskPayload) => Promise<void>
}

export function useScpTaskFollow(ctx: ScpCtx): ScpTaskFollowApi {
  async function applyAssetExtractUiForTask(taskId: number) {
    ctx.store().setExtractingAssets(true)
    let extractTypesForUi: AssetExtractType[] = ['scene', 'character', 'prop']
    try {
      const detail = await userTaskDetailCached(taskId)
      if (detail) {
        const parsed = parseExtractTypesFromInputSnapshotRecord(detail)
        if (parsed?.length) extractTypesForUi = parsed
      }
    } catch {
    }
    const first = extractTypesForUi[0] ?? 'scene'
    ctx.store().setExtractingStage(first)
    ctx.store().setExtractingStages({
      scene: extractTypesForUi.includes('scene'),
      character: extractTypesForUi.includes('character'),
      prop: extractTypesForUi.includes('prop')
    })
    ctx.store().syncExtractUiToCurrentScope()
  }

  function noteStep3TaskSubmitted() {
    const pid = Number(ctx.store().currentProjectId)
    if (Number.isFinite(pid) && pid > 0) {
      scheduleFlowUserTaskListRefresh(pid, { force: true })
    }
  }

  function releaseStep3SseGateSlotAndDrain(taskId: number) {
    if (hasStep3SseSlot(taskId)) {
      releaseStep3SseSlot(taskId)
    }
    drainStep3SseQueue((item) => {
      const meta = ctx.step3TaskMetaById.get()[item.taskId]
      const tab = (meta?.tab || ctx.step3TaskIdToTab.get()[item.taskId] || ctx.activeTab.get()) as TabKey
      if (item.owner === 'outer' && tab !== ctx.activeTab.get()) {
        requeueStep3SseItemToEnd(item)
        return { kind: 'skipped' as const }
      }
      const acq = tryAcquireStep3SseSlot({ taskId: item.taskId, owner: item.owner })
      if (acq.kind !== 'acquired' && acq.kind !== 'already-active') return acq
      void startTrackTask({
        taskId: item.taskId,
        taskType: meta?.taskType ?? null,
        tab,
        assetIds: meta?.assetIds,
        skipGateAcquire: true,
        gateOwner: item.owner
      })
      return acq
    })
  }

  function suspendStep3OuterSseForPreempt(taskId: number) {
    const tid = Number(taskId)
    if (!Number.isFinite(tid) || tid <= 0) return
    if (!ctx.activeTaskStreamClosers.has(tid)) return
    ctx.step3SseTabSwitchClosing.add(tid)
    try {
      ctx.activeTaskStreamClosers.get(tid)?.()
    } catch {
    }
  }

  function finishStep3SseTabSwitchClose(taskId: number) {
    ctx.step3SseTabSwitchClosing.delete(taskId)
    ctx.clearActiveTaskStream(taskId)
  }

  function prepareStep3TaskStreamForResume(taskId: number): boolean {
    if (!ctx.activeTaskStreamClosers.has(taskId)) return true
    if (ctx.step3SseTabSwitchClosing.has(taskId)) {
      ctx.step3TaskFollowGeneration.set(
        taskId,
        (ctx.step3TaskFollowGeneration.get(taskId) ?? 0) + 1
      )
      finishStep3SseTabSwitchClose(taskId)
      return true
    }
    return false
  }

  function pauseStep3SseForInactiveTabs(tab: TabKey) {
    for (const [idStr, taskTab] of Object.entries(ctx.step3TaskIdToTab.get())) {
      const taskId = Number(idStr)
      if (!Number.isFinite(taskId) || taskTab === tab || !ctx.activeTaskStreamClosers.has(taskId)) continue
      ctx.step3SseTabSwitchClosing.add(taskId)
      try {
        ctx.activeTaskStreamClosers.get(taskId)?.()
      } catch {
      }
    }
  }

  async function startTrackTask(payload: ScpTrackTaskPayload) {
    if (typeof window === 'undefined') return
    if (ctx.activeTaskStreamClosers.has(payload.taskId)) {
      if (ctx.step3SseTabSwitchClosing.has(payload.taskId)) {
        finishStep3SseTabSwitchClose(payload.taskId)
      } else {
        return
      }
    }
    if (hasLiveTaskSseFollow(payload.taskId)) {
      return
    }

    ctx.activeTaskStreamClosers.set(payload.taskId, () => {})

    const myFollowGeneration = (ctx.step3TaskFollowGeneration.get(payload.taskId) ?? 0) + 1
    ctx.step3TaskFollowGeneration.set(payload.taskId, myFollowGeneration)
    const isStaleStep3Follow = () =>
      ctx.step3TaskFollowGeneration.get(payload.taskId) !== myFollowGeneration

    const ty = normUserTaskType(payload.taskType)
    const scopeKey = ctx.store().step3GenVisualScopeKey()
    const gateOwner: Step3SseSlotOwner = payload.gateOwner === 'modal' ? 'modal' : 'outer'

    if (ty === 'asset_extract') {
      const existingFollowId = ctx.store().getAssetExtractFollowTask(scopeKey)
      const shellStillLive =
        existingFollowId === payload.taskId &&
        ctx.store().isAssetExtractSseLiveForTask(payload.taskId)
      if (
        existingFollowId === payload.taskId &&
        (ctx.activeTaskStreamClosers.has(payload.taskId) || shellStillLive)
      ) {
        ctx.clearActiveTaskStream(payload.taskId)
        await applyAssetExtractUiForTask(payload.taskId)
        return
      }
      if (existingFollowId === payload.taskId) {
        ctx.store().setAssetExtractFollowTask(scopeKey, null)
      }
    }

    if (!ctx.activeTrackedTaskIds.get().includes(payload.taskId)) {
      ctx.activeTrackedTaskIds.set([...ctx.activeTrackedTaskIds.get(), payload.taskId])
    }
    const sessionAtStart = ctx.taskFollowSession
    const trackTab = payload.tab ?? ctx.activeTab.get()
    if (ty !== 'asset_extract') {
      ctx.registerStep3TrackedTaskTab(payload.taskId, trackTab, payload.taskType, payload.assetIds)
      if (isFormImageOrCardUserTaskType(payload.taskType) || isFormImageUserTaskType(payload.taskType)) {
        await ctx.ensureStep3FormImageTaskRegistered({
          taskId: payload.taskId,
          tab: trackTab,
          taskType: payload.taskType ?? null
        })
        ctx.reapplyFormImageGeneratingSlotsFromActiveIds(trackTab)
      }
      if (trackTab !== ctx.activeTab.get()) {
        ctx.clearActiveTaskStream(payload.taskId)
        if (payload.skipGateAcquire && hasStep3SseSlot(payload.taskId)) {
          releaseStep3SseGateSlotAndDrain(payload.taskId)
        }
        return
      }
    }

    if (!payload.skipGateAcquire) {
      const gate = tryAcquireStep3SseSlot({
        taskId: payload.taskId,
        owner: gateOwner,
        allowPreemptOuter: gateOwner === 'modal'
      })
      if (gate.kind === 'enqueued' || gate.kind === 'rejected') {
        ctx.clearActiveTaskStream(payload.taskId)
        return
      }
      if (gate.kind === 'preempt') {
        suspendStep3OuterSseForPreempt(gate.releaseTaskId)
      }
    }

    if (ty === 'asset_extract') {
      ctx.store().setAssetExtractFollowTask(scopeKey, payload.taskId)
      await applyAssetExtractUiForTask(payload.taskId)
    } else if (isStep3FormRelatedTaskType(payload.taskType)) {
      ctx.store().beginStep3FormImageTaskFollow(payload.taskId)
    }

    let streamConnected = false
    let res: UserTaskSseOutcome | undefined
    let didFinalizeStep3Task = false
    let endedByTabSwitch = false
    let suspendedForReconnect = false
    try {
      const stream = createTaskStream(payload.taskId)
      ctx.activeTaskStreamClosers.set(payload.taskId, () => stream.close())
      if (isStep3FormRelatedTaskType(payload.taskType) && !payload.skipPreSseHydrate) {
        if (isStep3FormGenerateTaskType(payload.taskType) && payload.assetIds?.length) {
          for (const assetId of payload.assetIds) {
            ctx.applyAssetIdToPendingFormTextGeneratingBusy(assetId)
          }
        } else {
          await ctx.hydrateStep3GeneratingFromTaskId(payload.taskId)
        }
      }
      const stopWatch = stream.subscribeProgress((p) => {
        if (sessionAtStart !== ctx.taskFollowSession) return
        if (isStaleStep3Follow()) return
        if (!p) return
        if (ty === 'asset_extract') {
          const msgText = String(p.message || '').trim()
          const titleText = String(p.stepTitle || '').trim()
          const { stepIndex, stepTotal } = resolveStepIndexTotalFromSse(p)
          ctx.store().setExtractingTaskProgress({
            percent:
              typeof p.progress === 'number'
                ? p.progress
                : ctx.store().extractingTaskProgress.percent,
            stepTitle:
              titleText ||
              msgText ||
              ctx.store().extractingTaskProgress.stepTitle ||
              '任务进行中',
            message: msgText || titleText,
            stepIndex,
            stepTotal
          })
          ctx.store().setExtractingAssets(true)
          ctx.store().syncExtractUiToCurrentScope()
          const stage = inferExtractAssetTabFromSse({
            stage: p.stage,
            stepTitle: p.stepTitle || '',
            message: p.message || ''
          })
          if (stage) {
            ctx.store().setExtractingStage(stage)
            if (ctx.shouldFollowExtractStageForActiveTab()) {
              ctx.activeTab.set(stage)
            } else if (ctx.singleExtractTabLock) {
              ctx.activeTab.set(ctx.singleExtractTabLock)
            }
          }
          return
        }
        ctx.setStep3TabTaskProgress(trackTab, ctx.buildStep3TabProgressFromSse(trackTab, p))
      })
      let streamRes: UserTaskSseOutcome
      try {
        if (isFormImageOrCardUserTaskType(payload.taskType)) {
          streamRes = await raceFormImageSseOrPollTaskDone(payload.taskId, stream, {
            skipDetailFallback: () =>
              isStaleStep3Follow() || ctx.step3SseTabSwitchClosing.has(payload.taskId)
          })
        } else {
          streamRes = normalizeTaskStreamToUserOutcome(await stream.done)
        }
      } finally {
        streamConnected = stream.isConnected()
        stopWatch()
        if (!isFormImageOrCardUserTaskType(payload.taskType)) {
          try {
            stream.close()
          } catch {
          }
        }
      }
      if (isStaleStep3Follow()) {
        return
      }
      endedByTabSwitch = ctx.step3SseTabSwitchClosing.has(payload.taskId)
      if (endedByTabSwitch) {
        finishStep3SseTabSwitchClose(payload.taskId)
        return
      }
      res = streamRes
      if (
        res.type === 'error' &&
        (await ctx.shouldDeferStep3TaskFailureForBenignDisconnect(payload.taskId, res.errorMessage || ''))
      ) {
        suspendedForReconnect = true
        return
      }
      const appliedOutcome = await applyScpTaskFollowOutcome({
        ctx,
        payload,
        res,
        ty,
        sessionAtStart
      })
      didFinalizeStep3Task = appliedOutcome.didFinalizeStep3Task
      suspendedForReconnect = appliedOutcome.suspendedForReconnect
      return
    } catch (e: unknown) {
      const caughtOutcome = await handleScpTaskFollowError({
        ctx,
        payload,
        error: e,
        ty,
        sessionAtStart,
        streamConnected,
        didFinalizeStep3Task,
        isStaleStep3Follow,
        finishStep3SseTabSwitchClose
      })
      didFinalizeStep3Task = caughtOutcome.didFinalizeStep3Task
      suspendedForReconnect = caughtOutcome.suspendedForReconnect
      endedByTabSwitch = caughtOutcome.endedByTabSwitch
      return
    } finally {
      if (isStaleStep3Follow()) {
      } else if ((endedByTabSwitch || suspendedForReconnect) && !didFinalizeStep3Task) {
        ctx.clearActiveTaskStream(payload.taskId)
        releaseStep3SseGateSlotAndDrain(payload.taskId)
        void (async () => {
          await settleStep3FlowLoadingState(ctx.store(), ctx.route())
          try {
            if (await isUserTaskTerminal(payload.taskId)) {
              if (isStep3FormRelatedTaskType(payload.taskType)) {
                ctx.store().endStep3FormImageTaskFollow(payload.taskId)
              }
              ctx.unregisterStep3TrackedTaskTab(payload.taskId)
              ctx.store().refreshStep3VisualGeneratingFlag()
            }
          } catch {
          }
        })()
        ctx.notifyStep3FormImageTaskDoneFromTrack({
          taskId: payload.taskId,
          taskType: payload.taskType,
          didFinalizeStep3Task,
          res,
          wasTabSwitchClose: true
        })
      } else {
        const wasTabSwitchClose = endedByTabSwitch || suspendedForReconnect
        if (isStep3FormRelatedTaskType(payload.taskType)) {
          ctx.store().endStep3FormImageTaskFollow(payload.taskId)
        }

        if (
          !didFinalizeStep3Task &&
          isStep3FormRelatedTaskType(payload.taskType) &&
          ctx.isStep3TerminalSseOutcome(res)
        ) {
          ctx.settleStep3TaskFlowLoadingOnTerminalSse(trackTab, payload.taskType, res)
        }

        if (sessionAtStart !== ctx.taskFollowSession) {
          if (ty === 'asset_extract') {
            ctx.store().setAssetExtractFollowTask(scopeKey, null)
          } else {
            ctx.unregisterStep3TrackedTaskTab(payload.taskId)
          }
          ctx.removeTaskIdFromOngoingList(payload.taskId)
          ctx.clearActiveTaskStream(payload.taskId)
          releaseStep3SseGateSlotAndDrain(payload.taskId)
          ctx.notifyGlobalGenerateTaskListUpdated()
          void settleStep3FlowLoadingState(ctx.store(), ctx.route())
          ctx.notifyStep3FormImageTaskDoneFromTrack({
            taskId: payload.taskId,
            taskType: payload.taskType,
            didFinalizeStep3Task,
            res,
            wasTabSwitchClose: true
          })
        } else {
          if (ty === 'asset_extract') {
            ctx.store().setAssetExtractFollowTask(scopeKey, null)
            ctx.store().finishAssetExtractUiForCurrentScope()
          } else {
            ctx.unregisterStep3TrackedTaskTab(payload.taskId)
          }
          ctx.removeTaskIdFromOngoingList(payload.taskId)
          ctx.clearActiveTaskStream(payload.taskId)
          releaseStep3SseGateSlotAndDrain(payload.taskId)
          ctx.notifyGlobalGenerateTaskListUpdated(
            didFinalizeStep3Task || ctx.isStep3TerminalSseOutcome(res) ? payload.taskId : undefined
          )
          void settleStep3FlowLoadingState(ctx.store(), ctx.route())
          ctx.notifyStep3FormImageTaskDoneFromTrack({
            taskId: payload.taskId,
            taskType: payload.taskType,
            didFinalizeStep3Task,
            res,
            wasTabSwitchClose
          })
        }
      }
    }
  }

  return {
    applyAssetExtractUiForTask,
    noteStep3TaskSubmitted,
    releaseStep3SseGateSlotAndDrain,
    suspendStep3OuterSseForPreempt,
    finishStep3SseTabSwitchClose,
    prepareStep3TaskStreamForResume,
    pauseStep3SseForInactiveTabs,
    startTrackTask
  }
}
