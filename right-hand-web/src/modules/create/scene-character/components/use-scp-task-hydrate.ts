'use client'

import type { TaskStreamHandle } from '~/hooks/use-task-stream'
import { userTaskDetailCached } from '~/utils/business-api'
import { routePathToCreationStep } from '~/utils/create-flow-routes'
import { isFormCardImageTaskType,parseImageIdsFromTaskInputSnapshot } from '~/utils/form-image-auto-use'
import { formatPartialFailedMessage } from '~/utils/task-partial-failed'
import {
isFormImageOrCardUserTaskType,
isFormImageUserTaskType,
isImageUpscaleUserTaskType,
isOngoingUserTaskStatus,
isStep3FormGenerateTaskType,
normUserTaskType,
parseAssetIdsFromInputSnapshotRecord,
parseFormIdFromInputSnapshotRecord,
parseFormIdsFromBatchInputSnapshot
} from './scp-task-utils'
import type { ScpCtx,UserTaskSseOutcome } from './types'

export function raceFormImageSseOrPollTaskDone(
  taskId: number,
  stream: TaskStreamHandle,
  options?: {
    skipDetailFallback?: () => boolean
  }
): Promise<UserTaskSseOutcome> {
  const finishFromDetail = async (): Promise<UserTaskSseOutcome | null> => {
    if (options?.skipDetailFallback?.()) return null
    try {
      const d = await userTaskDetailCached(taskId, { force: true })
      if (!d || !isFormImageOrCardUserTaskType(d.taskType)) return null
      const st = String(d.status || '').toUpperCase()
      if (st === 'SUCCEEDED' || st === 'PARTIAL_FAILED') {
        return { type: 'complete', data: d.resultData ?? null }
      }
      if (st === 'FAILED') {
        return {
          type: 'error',
          errorMessage: String(d.errorMessage || '形态图生成失败')
        }
      }
    } catch {
    }
    return null
  }

  return stream.done.then(
    async (r): Promise<UserTaskSseOutcome> => {
      try {
        stream.close()
      } catch {
      }
      if (r.type === 'complete') {
        return { type: 'complete', data: r.data }
      }
      if (r.type === 'cancelled') {
        return { type: 'error', errorMessage: r.message || '任务已取消' }
      }
      if (r.type === 'partial_failed') {
        return {
          type: 'partial_failed',
          data: r.data,
          errorMessage: formatPartialFailedMessage(r.data, '部分形态图生成失败')
        }
      }
      const fromDetail = await finishFromDetail()
      if (fromDetail) return fromDetail
      return { type: 'error', errorMessage: r.errorMessage || '形态图生成失败' }
    },
    async (e: unknown): Promise<UserTaskSseOutcome> => {
      try {
        stream.close()
      } catch {
      }
      const fromDetail = await finishFromDetail()
      if (fromDetail) return fromDetail
      throw e
    }
  )
}

export interface ScpTaskHydrateApi {
  hydrateStep3GeneratingFromTaskId: (taskId: number) => Promise<boolean>
  applyStep3GeneratingFromTaskDetail: (detail: {
    status?: string | null
    taskType?: string | null
    inputSnapshot?: string | null
  }) => boolean
  hydrateFormImageGeneratingFromTaskId: (taskId: number) => Promise<boolean>
}

export function useScpTaskHydrate(ctx: ScpCtx): ScpTaskHydrateApi {
  async function hydrateStep3GeneratingFromTaskId(taskId: number): Promise<boolean> {
    if (routePathToCreationStep(ctx.route().path) !== 'scene-character') return false
    const detail = await userTaskDetailCached(taskId)
    if (!detail) return false
    return applyStep3GeneratingFromTaskDetail(detail)
  }

  function applyStep3GeneratingFromTaskDetail(detail: {
    status?: string | null
    taskType?: string | null
    inputSnapshot?: string | null
  }): boolean {
    if (!isOngoingUserTaskStatus(detail.status)) return false
    if (isFormImageUserTaskType(detail.taskType)) {
      const multi = parseFormIdsFromBatchInputSnapshot(detail)
      if (multi.length > 0) {
        let any = false
        for (const fid of multi) {
          if (ctx.applyFormIdToStep3GeneratingSlots(fid)) any = true
        }
        return any
      }
      const formId = parseFormIdFromInputSnapshotRecord(detail)
      if (formId == null) return false
      return ctx.applyFormIdToStep3GeneratingSlots(formId)
    }
    if (isFormCardImageTaskType(detail.taskType)) {
      const imageIds = parseImageIdsFromTaskInputSnapshot(detail.inputSnapshot)
      if (!imageIds.length) return false
      ctx.markSettingCardGenBusy(imageIds)
      let any = false
      for (const imageId of imageIds) {
        if (ctx.applyRpsImageIdToCharacterSettingCardGeneratingSlots(imageId)) any = true
      }
      return any
    }
    if (
      normUserTaskType(detail.taskType) === 'form_edit_chat' ||
      normUserTaskType(detail.taskType) === 'form_multi_view' ||
      isImageUpscaleUserTaskType(detail.taskType)
    ) {
      const formId = parseFormIdFromInputSnapshotRecord(detail)
      if (formId == null) return false
      return ctx.applyFormIdToStep3GeneratingSlots(formId)
    }
    if (isStep3FormGenerateTaskType(detail.taskType)) {
      const assetIds = parseAssetIdsFromInputSnapshotRecord(detail)
      if (!assetIds.length) return false
      let any = false
      for (const assetId of assetIds) {
        if (ctx.applyAssetIdToPendingFormTextGeneratingBusy(assetId)) any = true
      }
      return any
    }
    return false
  }

  async function hydrateFormImageGeneratingFromTaskId(taskId: number): Promise<boolean> {
    return hydrateStep3GeneratingFromTaskId(taskId)
  }

  return {
    hydrateStep3GeneratingFromTaskId,
    applyStep3GeneratingFromTaskDetail,
    hydrateFormImageGeneratingFromTaskId
  }
}
