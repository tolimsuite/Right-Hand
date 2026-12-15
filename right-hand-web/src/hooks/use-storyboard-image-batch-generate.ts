'use client'


import { useState } from 'react'
import { captureCreationLiveGenScope } from '~/composables/use-creation-live-gen-scope-guard'
import { getRouteLikeSnapshot } from '~/composables/use-route-like'
import { parseServerStoryboardId } from '~/composables/use-storyboard-workbench-mutations'
import { suspendTaskSseFollow } from '~/composables/use-task-sse-follow'
import type { StoryboardPanel } from '~/types'
import { createAsyncIdleBarrier } from '~/utils/async-idle-barrier'
import { createStoryboardImageBatchCore } from '~/utils/storyboard-image-batch-follow-core'
import { createStoryboardImageBatchPromptFollow } from '~/utils/storyboard-image-batch-prompt-follow'
import { createStoryboardImageBatchRestore } from '~/utils/storyboard-image-batch-restore'
import {
TASK_BACKGROUND_RUNNING_MESSAGE,
isStoryboardImagePromptBatchTask,
parseImageBatchTaskId as parseTaskId,
type StoryboardImageBatchState
} from '~/utils/storyboard-image-batch-shared'
import { resolveStoryScriptSaveContext } from '~/utils/story-script-save-context'
import { isStoryboardImageGenerateTaskType,resumeUserTask } from '~/utils/task-partial-failed'
import { shouldKeepImageBatchLoadingAfterFollowMessage } from '~/utils/task-sse-silent-disconnect'
import { requestCancelUserTaskById } from '~/utils/user-task-cancel-flow'

export {
  getActiveImageBatchTargetIds,
  applyStoryboardImageImmediatePanelLoadingRestore
} from '~/utils/storyboard-image-batch-shared'

function createStoryboardImageBatchGenerate() {
  const state: StoryboardImageBatchState = {
    activeTaskId: { value: null },
    activeImageTaskId: { value: null },
    streamCloser: null,
    stopRequested: false,
    resumeFollowGeneration: 0,
    followInFlight: null,
    promptFollowTaskId: null,
    imageFollowInFlight: null,
    batchSseFollowInFlight: false,
    batchSseFollowDepth: 0,
    restoreSessionInFlight: null,
    batchRunInFlight: false,
    cachedRecentProjectTasks: null,
    followIdleBarrier: createAsyncIdleBarrier(() => isFollowInFlight())
  }

  const core = createStoryboardImageBatchCore(state)
  const follow = createStoryboardImageBatchPromptFollow(state, core)
  const restore = createStoryboardImageBatchRestore(state, core, follow)
  const { getStore } = core

  async function runBatchForPanels(
    panels: StoryboardPanel[],
    overwrite: boolean,
    options?: {
      manualAgentModelPick?: boolean
      selectedStoryboardIds?: number[]
      agentCode?: string
      modelCode?: string
      genScenario?: string
      genNegativePrompt?: string
    }
  ): Promise<{ ok: boolean; panels: StoryboardPanel[]; message?: string }> {
    state.stopRequested = false
    const scopeAtEntry = captureCreationLiveGenScope()
    const generationAtEntry = state.resumeFollowGeneration
    state.batchRunInFlight = true
    try {
      const ctx = await resolveStoryScriptSaveContext(getStore(), getRouteLikeSnapshot())
      if (!ctx) {
        return { ok: false, panels, message: '缺少项目信息，请从「我的作品」打开作品后再操作' }
      }
      if (core.isBatchOperationInterrupted(scopeAtEntry, generationAtEntry)) {
        return { ok: false, panels, message: TASK_BACKGROUND_RUNNING_MESSAGE }
      }

      let storyboardIds = panels
        .map((p) => parseServerStoryboardId(p.id))
        .filter((id): id is number => id != null)

      if (options?.selectedStoryboardIds?.length) {
        const selectedSet = new Set(options.selectedStoryboardIds)
        storyboardIds = storyboardIds.filter((id) => selectedSet.has(id))
      }

      if (!storyboardIds.length) {
        return { ok: false, panels, message: '请选择要生成的分镜' }
      }

      const targets = core.resolveBatchImageTargets(panels, storyboardIds, overwrite)
      if (!targets.length) {
        return { ok: false, panels, message: '所选分镜均已有分镜图' }
      }

      core.setImageBatchTargetIds(targets)
      core.markPanelsGenerating(targets)
      getStore().setStoryboardImageBatchGenerating(true)
      getStore().setStoryboardImageBatchError(null)
      getStore().setStoryboardImageBatchProgress(0, targets.length)

      const submitOutcome = await follow.submitImageWithPromptBatch(ctx, targets, overwrite, {
        manualAgentModelPick: options?.manualAgentModelPick,
        agentCode: options?.agentCode,
        modelCode: options?.modelCode,
        genScenario: options?.genScenario,
        genNegativePrompt: options?.genNegativePrompt
      })
      if (core.isBatchOperationInterrupted(scopeAtEntry, generationAtEntry)) {
        core.keepLoadingAfterFollowInterrupt(scopeAtEntry, storyboardIds, panels, {
          promptTaskId: submitOutcome.taskId
        })
        return { ok: false, panels, message: TASK_BACKGROUND_RUNNING_MESSAGE }
      }
      if (!submitOutcome.ok || !submitOutcome.taskId) {
        getStore().setStoryboardImageBatchGenerating(false)
        core.clearPanelGeneratingStatuses(targets)
        core.clearImageBatchTargetIds()
        return { ok: false, panels, message: submitOutcome.message || '批量生成分镜图失败' }
      }

      let promptOutcome = await follow.followPromptTask(submitOutcome.taskId, storyboardIds, {
        progressTotalHint: submitOutcome.totalShots,
        freshSubmission: true
      })

      if (core.isBatchOperationInterrupted(scopeAtEntry, generationAtEntry)) {
        core.keepLoadingAfterFollowInterrupt(scopeAtEntry, storyboardIds, panels, {
          promptTaskId: submitOutcome.taskId,
          imageTaskId: promptOutcome.chainChildTaskIds?.[0]
        })
        return { ok: false, panels, message: TASK_BACKGROUND_RUNNING_MESSAGE }
      }

      core.ensureImageBatchLoadingUi(targets, panels)

      if (state.stopRequested) {
        getStore().setStoryboardImageBatchGenerating(false)
        core.clearPanelGeneratingStatuses(targets)
        core.clearImageBatchTargetIds()
        return { ok: false, panels, message: '已停止生成' }
      }

      if (!promptOutcome.ok) {
        if (promptOutcome.partial && submitOutcome.taskId) {
          promptOutcome = await follow.handlePromptPartialResume(
            submitOutcome.taskId,
            storyboardIds
          )
          if (core.isBatchOperationInterrupted(scopeAtEntry, generationAtEntry)) {
            core.keepLoadingAfterFollowInterrupt(scopeAtEntry, storyboardIds, panels, {
              promptTaskId: submitOutcome.taskId,
              imageTaskId: (promptOutcome as { chainChildTaskIds?: number[] })
                .chainChildTaskIds?.[0]
            })
            return { ok: false, panels, message: TASK_BACKGROUND_RUNNING_MESSAGE }
          }
        }
        if (!promptOutcome.ok && !promptOutcome.partial) {
          if (shouldKeepImageBatchLoadingAfterFollowMessage(promptOutcome.message)) {
            return { ok: false, panels, message: promptOutcome.message }
          }
          getStore().setStoryboardImageBatchGenerating(false)
          if (promptOutcome.message) {
            getStore().setStoryboardImageBatchError(promptOutcome.message)
          }
          core.clearPanelGeneratingStatuses(targets)
          core.clearImageBatchTargetIds()
          return { ok: false, panels, message: promptOutcome.message }
        }
      }

      let workingPanels = panels
      try {
        workingPanels = await core.refreshPanelsFromApi()
      } catch {
      }
      const promptChildIds = (promptOutcome as { chainChildTaskIds?: number[] }).chainChildTaskIds
      if (core.isBatchOperationInterrupted(scopeAtEntry, generationAtEntry)) {
        core.keepLoadingAfterFollowInterrupt(scopeAtEntry, storyboardIds, workingPanels, {
          promptTaskId: submitOutcome.taskId,
          imageTaskId: promptChildIds?.[0]
        })
        return { ok: false, panels: workingPanels, message: TASK_BACKGROUND_RUNNING_MESSAGE }
      }

      const imageOutcome = await follow.followImageGenerateAfterPrompt(
        targets,
        storyboardIds,
        workingPanels,
        promptChildIds
      )

      if (core.isBatchOperationInterrupted(scopeAtEntry, generationAtEntry)) {
        core.keepLoadingAfterFollowInterrupt(scopeAtEntry, storyboardIds, workingPanels, {
          promptTaskId: submitOutcome.taskId,
          imageTaskId: promptChildIds?.[0]
        })
        return { ok: false, panels: workingPanels, message: TASK_BACKGROUND_RUNNING_MESSAGE }
      }

      if (typeof window !== 'undefined' && imageOutcome.ok) {
        window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
      }

      workingPanels = imageOutcome.panels ?? workingPanels
      if (!imageOutcome.ok) {
        if (shouldKeepImageBatchLoadingAfterFollowMessage(imageOutcome.message)) {
          core.ensureImageBatchLoadingUi(targets, workingPanels)
          return { ok: false, panels: workingPanels, message: imageOutcome.message }
        }
        getStore().setStoryboardImageBatchGenerating(false)
        if (imageOutcome.message) {
          getStore().setStoryboardImageBatchError(imageOutcome.message)
        }
        core.clearPanelGeneratingStatuses(targets)
        core.clearImageBatchTargetIds()
        return { ok: false, panels: workingPanels, message: imageOutcome.message }
      }

      getStore().setStoryboardImageBatchProgress(targets.length, targets.length)
      getStore().setStoryboardImageBatchGenerating(false)
      core.clearPanelGeneratingStatuses(targets)
      core.clearImageBatchTargetIds()

      return {
        ok: true,
        panels: workingPanels,
        message: promptOutcome.partial || imageOutcome.partial ? '部分分镜图生成失败' : undefined
      }
    } finally {
      state.batchRunInFlight = false
      state.followIdleBarrier.notifyStateChange()
    }
  }

  async function requestStop() {
    state.stopRequested = true
    core.closeStream()
    const promptTaskId = state.activeTaskId.value ?? getStore().storyboardImageBatchActiveTaskId
    const imageTaskId =
      state.imageFollowInFlight?.taskId ??
      state.activeImageTaskId.value ??
      getStore().storyboardImageBatchActiveImageTaskId
    const taskIds = [promptTaskId, imageTaskId]
      .map((id) => parseTaskId(id))
      .filter((id): id is number => id != null)
    for (const taskId of [...new Set(taskIds)]) {
      try {
        await requestCancelUserTaskById(taskId)
      } catch {
      }
    }
    core.syncActiveTaskIdToStore(null)
    core.syncActiveImageTaskIdToStore(null)
    core.stopImageBatchGeneration()
  }

  function onGlobalStopTask(event: Event) {
    const detail = (event as CustomEvent<{ taskId?: number; taskType?: string | null }>).detail
    const id = parseTaskId(detail?.taskId)
    if (!id) return
    if (
      !isStoryboardImagePromptBatchTask(detail?.taskType) &&
      !isStoryboardImageGenerateTaskType(detail?.taskType) &&
      state.activeTaskId.value !== id &&
      state.activeImageTaskId.value !== id &&
      getStore().storyboardImageBatchActiveTaskId !== id &&
      getStore().storyboardImageBatchActiveImageTaskId !== id
    ) {
      return
    }
    void requestStop()
  }

  function onGlobalTrackTask(
    event: Event,
    onDone?: (result: { ok: boolean; panels: StoryboardPanel[]; message?: string }) => void
  ) {
    const detail = (event as CustomEvent<{ taskId?: number; taskType?: string | null }>).detail
    if (!isStoryboardImagePromptBatchTask(detail?.taskType)) return
    const id = parseTaskId(detail?.taskId)
    if (!id) return
    const panels = getStore().formData.storyboardScript.panels as StoryboardPanel[]
    const storyboardIds = panels
      .map((p) => parseServerStoryboardId(p.id))
      .filter((sid): sid is number => sid != null)
    void (async () => {
      const promptOutcome = await follow.followPromptTask(id, storyboardIds)
      let workingPanels = panels
      if (promptOutcome.ok || promptOutcome.partial) {
        workingPanels = await core.refreshPanelsFromApi()
        const batchTargetIds = core.getActiveImageBatchTargetIdsLocal()
        const imageTargets = batchTargetIds.length
          ? batchTargetIds
          : core.resolveBatchImageTargets(workingPanels, storyboardIds, false)
        const imageOutcome = await follow.followImageGenerateAfterPrompt(
          imageTargets,
          storyboardIds,
          workingPanels,
          promptOutcome.chainChildTaskIds
        )
        if (imageOutcome.ok) {
          workingPanels = imageOutcome.panels ?? workingPanels
        }
        getStore().setStoryboardImageBatchGenerating(false)
        core.clearPanelGeneratingStatuses(storyboardIds)
        core.clearImageBatchTargetIds()
        onDone?.({
          ok: imageOutcome.ok,
          panels: workingPanels,
          message: imageOutcome.ok
            ? promptOutcome.partial
              ? promptOutcome.message
              : undefined
            : imageOutcome.message
        })
      } else {
        getStore().setStoryboardImageBatchGenerating(false)
        core.clearImageBatchTargetIds()
        onDone?.({ ok: false, panels: workingPanels, message: promptOutcome.message })
      }
    })()
  }

  function onGlobalResumeTask(
    event: Event,
    onPanelsUpdate: (panels: StoryboardPanel[]) => void,
    onDone?: (result: { ok: boolean; panels: StoryboardPanel[]; message?: string }) => void
  ) {
    const detail = (event as CustomEvent<{ taskId?: number; taskType?: string | null }>).detail
    if (!isStoryboardImagePromptBatchTask(detail?.taskType)) return
    const id = parseTaskId(detail?.taskId)
    if (!id) return
    const panels = getStore().formData.storyboardScript.panels as StoryboardPanel[]
    const storyboardIds = panels
      .map((p) => parseServerStoryboardId(p.id))
      .filter((sid): sid is number => sid != null)
    void (async () => {
      core.beginBatchSseFollow()
      try {
        try {
          await resumeUserTask(id, 'storyboard_image_prompt_batch')
          getStore().removePausedTaskFollow(id)
          core.invalidateRecentProjectTasksCache()
          const promptOutcome = await follow.followPromptTask(id, storyboardIds)
          let workingPanels = panels
          if (promptOutcome.ok || promptOutcome.partial) {
            workingPanels = await core.refreshPanelsFromApi()
            onPanelsUpdate(workingPanels)
            const batchTargetIds = core.getActiveImageBatchTargetIdsLocal()
            const imageTargets = batchTargetIds.length
              ? batchTargetIds
              : core.resolveBatchImageTargets(workingPanels, storyboardIds, false)
            const imageOutcome = await follow.followImageGenerateAfterPrompt(
              imageTargets,
              storyboardIds,
              workingPanels,
              promptOutcome.chainChildTaskIds
            )
            if (imageOutcome.ok) {
              workingPanels = imageOutcome.panels ?? workingPanels
              onPanelsUpdate(workingPanels)
            }
            getStore().setStoryboardImageBatchGenerating(false)
            core.clearPanelGeneratingStatuses(storyboardIds)
            core.clearImageBatchTargetIds()
            onDone?.({
              ok: imageOutcome.ok,
              panels: workingPanels,
              message: imageOutcome.ok
                ? promptOutcome.partial
                  ? promptOutcome.message
                  : undefined
                : imageOutcome.message
            })
          } else {
            getStore().setStoryboardImageBatchGenerating(false)
            core.clearImageBatchTargetIds()
            onDone?.({ ok: false, panels: workingPanels, message: promptOutcome.message })
          }
        } catch (e: unknown) {
          core.syncActiveTaskIdToStore(null)
          core.syncActiveImageTaskIdToStore(null)
          getStore().setStoryboardImageBatchGenerating(false)
          core.clearPanelGeneratingStatuses(core.getActiveImageBatchTargetIdsLocal())
          core.clearImageBatchTargetIds()
          const err = e as { msg?: string; message?: string }
          onDone?.({
            ok: false,
            panels,
            message: err?.msg || err?.message || '续生失败'
          })
        }
      } finally {
        core.endBatchSseFollow()
      }
    })()
  }

  function cancelResumeFollow(): Promise<void> {
    state.resumeFollowGeneration++
    core.closeStream()
    const imageTaskId =
      state.imageFollowInFlight?.taskId ??
      state.activeImageTaskId.value ??
      getStore().storyboardImageBatchActiveImageTaskId
    if (imageTaskId != null) suspendTaskSseFollow(imageTaskId)
    return state.followIdleBarrier.waitForIdle()
  }

  function isFollowInFlight(): boolean {
    return (
      state.batchRunInFlight ||
      state.batchSseFollowInFlight ||
      state.followInFlight != null ||
      state.imageFollowInFlight != null
    )
  }

  return {
    activeTaskId: state.activeTaskId,
    runBatchForPanels,
    requestStop,
    restoreOngoingBatchIfNeeded: restore.restoreOngoingBatchIfNeeded,
    applyImmediatePanelLoadingRestore: core.applyImmediatePanelLoadingRestore,
    ensureBatchPanelLoadingUi: core.ensureBatchPanelLoadingUi,
    onGlobalStopTask,
    onGlobalTrackTask,
    onGlobalResumeTask,
    onStoryboardImageGenSseTerminal: core.onStoryboardImageGenSseTerminal,
    cancelResumeFollow,
    waitForFollowIdle: state.followIdleBarrier.waitForIdle,
    isFollowInFlight
  }
}

export type StoryboardImageBatchGenerate = ReturnType<typeof createStoryboardImageBatchGenerate>

export function useStoryboardImageBatchGenerate(): StoryboardImageBatchGenerate {
  const [instance] = useState(() => createStoryboardImageBatchGenerate())
  return instance
}
