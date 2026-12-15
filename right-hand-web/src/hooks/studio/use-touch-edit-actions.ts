'use client'

import { useCallback, useState } from 'react'
import { message } from 'antd'
import { useUiStore, createTask } from '@/stores/canvas/ui'
import { openRechargeModalFromInsufficientBalance } from '@/utils/api'
import { runRequestSingleFlight } from '@/utils/studio/request-single-flight'
import {
  buildTouchEditGeneratePayload,
  canSubmitTouchEdit
} from '@/utils/studio/touch-edit-session-model'
import { userTouchEditGenerate } from '@/utils/business-api'
import {
  fetchUserTaskDetailOnce,
  isOngoingUserTaskStatus,
  normalizeTaskStatus,
  TASK_SSE_TIMEOUT_MS,
  waitUserTaskSseTerminal
} from '@/hooks/use-task-sse-follow'
import { requireSafeMediaUrl, remoteMediaUrlProblem } from '@/utils/media-url-policy'
import {
  beginOperationRun,
  createOperationInputHash,
  isOperationInputCurrent,
  isOperationRunCurrent,
  settleOperationRun
} from '@/utils/studio/operation-run'

function pickImageUrl(raw: unknown): string {
  if (!raw || typeof raw !== 'object') return ''
  const data = raw as Record<string, unknown>
  const direct = String(data.imageUrl || '').trim()
  if (direct) return direct
  const nested = data.data
  if (nested && typeof nested === 'object') {
    const nestedUrl = String((nested as Record<string, unknown>).imageUrl || '').trim()
    if (nestedUrl) return nestedUrl
  }
  const items = data.items
  if (Array.isArray(items)) {
    for (let i = items.length - 1; i >= 0; i -= 1) {
      const item = items[i]
      if (item && typeof item === 'object') {
        const url = String((item as Record<string, unknown>).imageUrl || '').trim()
        if (url) return url
      }
    }
  }
  return ''
}

export function useTouchEditActions(nodeId: string) {
  const [busy, setBusy] = useState(false)

  const generate = useCallback(async () => {
    const store = useUiStore.getState()
    const session = store.touchEditSession
    const node = store.nodes.find((item) => item.id === nodeId)
    if (!session || session.nodeId !== nodeId || !node) {
      message.warning('元素编辑会话已失效')
      return false
    }
    if (!canSubmitTouchEdit(session.edits)) {
      message.warning('请先添加编辑内容')
      return false
    }
    const image = String(node.data.mediaUrl || '').trim()
    if (!image) {
      message.warning('请先上传或生成源图片')
      return false
    }
    const mediaProblem = remoteMediaUrlProblem(image)
    if (mediaProblem) {
      message.warning(mediaProblem)
      return false
    }

    const scopeKey = store.scopeKey
    setBusy(true)
    try {
      return await runRequestSingleFlight(`${scopeKey}:${nodeId}:touch-edit`, async () => {
        const operationRunId = beginOperationRun(scopeKey, [nodeId])
        if (!operationRunId) return false
        const inputNodeIds = [nodeId]
        const inputSnapshotHash = createOperationInputHash(scopeKey, inputNodeIds)
        const live = () => isOperationRunCurrent(scopeKey, operationRunId, [nodeId]) &&
          isOperationInputCurrent(scopeKey, inputSnapshotHash, inputNodeIds)
        let keepRunForRecovery = false
        useUiStore.getState().updateNodeData(nodeId, {
          status: 'generating',
          resultSummary: '元素编辑中',
          errorMessage: undefined
        })

        const body = buildTouchEditGeneratePayload(image, session.edits)
        let localTaskId = ''
        try {
          const submitted = await userTouchEditGenerate(body)
          if (!live()) return false
          const syncUrl = pickImageUrl(submitted)
          if (syncUrl) {
            const safeSyncUrl = requireSafeMediaUrl(syncUrl)
            useUiStore.getState().updateNodeData(nodeId, {
              status: 'success',
              mediaUrl: safeSyncUrl,
              operationRunId: undefined,
              mediaKind: 'image',
              resultSummary: '元素编辑完成',
              errorMessage: undefined
            })
            useUiStore.getState().closeTouchEditSession(session)
            message.success('元素编辑完成')
            return true
          }

          const taskId = Number(submitted.taskId ?? submitted.data?.taskId)
          if (!Number.isFinite(taskId) || taskId <= 0) {
            throw new Error('未返回有效任务或图片地址')
          }

          localTaskId = `touch-${taskId}`
          const task = createTask(`${node.data.title} · 元素编辑`, {
            nodeId,
            targetNodeIds: [nodeId],
            runId: operationRunId,
            remoteTaskId: taskId,
            resultKind: 'touch_edit',
            inputSnapshotHash,
            inputNodeIds,
            stage: '任务已提交',
            progress: 0,
            status: 'running'
          })
          useUiStore.getState().upsertTask({
            ...task,
            id: localTaskId,
            remoteTaskId: taskId
          })

          const terminal = await waitUserTaskSseTerminal({
            taskId,
            timeoutMs: TASK_SSE_TIMEOUT_MS
          })

          if (terminal.kind === 'superseded') {
            useUiStore.getState().updateNodeData(nodeId, {
              status: 'generating',
              resultSummary: '任务仍在后台执行，请在任务中心查看'
            })
            useUiStore.getState().patchTask(localTaskId, { status: 'waiting', stage: '后台执行中' })
            keepRunForRecovery = true
            return false
          }
          if (!live()) return false

          let imageUrl = ''
          if (terminal.kind === 'sse' && (terminal.event.type === 'complete' || terminal.event.type === 'partial_failed')) {
            imageUrl = pickImageUrl(terminal.event.data)
          }
          if (!imageUrl) {
            const detail = await fetchUserTaskDetailOnce(taskId)
            const st = normalizeTaskStatus(detail?.status)
            if (isOngoingUserTaskStatus(st)) {
              useUiStore.getState().patchTask(localTaskId, {
                status: 'waiting', stage: '后台执行中，可稍后返回恢复'
              })
              keepRunForRecovery = true
              return false
            }
            if (st === 'FAILED') {
              throw new Error(String(detail?.errorMessage || '元素编辑失败'))
            }
            imageUrl = pickImageUrl(detail?.resultData)
          }
          if (!imageUrl) {
            throw new Error('任务已完成，但未恢复到图片地址')
          }
          imageUrl = requireSafeMediaUrl(imageUrl)

          useUiStore.getState().updateNodeData(nodeId, {
            status: 'success',
            mediaUrl: imageUrl,
            operationRunId: undefined,
            mediaKind: 'image',
            resultSummary: '元素编辑完成',
            errorMessage: undefined
          })
          useUiStore.getState().patchTask(localTaskId, {
            status: 'succeeded',
            stage: '已完成',
            progress: 100
          })
          useUiStore.getState().closeTouchEditSession(session)
          message.success('元素编辑完成')
          return true
        } catch (error: unknown) {
          const errMsg = String((error as { msg?: string; message?: string })?.msg
            || (error as Error)?.message
            || '元素编辑失败')
          openRechargeModalFromInsufficientBalance(errMsg)
          if (live()) useUiStore.getState().updateNodeData(nodeId, {
            status: 'failed',
            errorMessage: errMsg,
            resultSummary: undefined
          })
          if (localTaskId) {
            useUiStore.getState().patchTask(localTaskId, {
              status: 'failed',
              stage: '执行失败',
              errorMessage: errMsg
            })
          }
          message.error(errMsg)
          return false
        } finally {
          const task = localTaskId ? useUiStore.getState().tasks.find((item) => item.id === localTaskId) : null
          if (task?.status === 'running' && useUiStore.getState().scopeKey === scopeKey && !live()) {
            useUiStore.getState().patchTask(localTaskId, {
              status: 'succeeded', stage: '结果基于旧输入，未覆盖当前节点', progress: 100
            })
          }
          if (!keepRunForRecovery) settleOperationRun(scopeKey, operationRunId, [nodeId])
        }
      })
    } finally {
      setBusy(false)
    }
  }, [nodeId])

  return { generate, busy }
}
