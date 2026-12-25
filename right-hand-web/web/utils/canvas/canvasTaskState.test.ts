import { describe, expect, it } from 'vitest'
import type { CanvasTaskProjection } from '@/types/canvas-api'
import { canvasTaskState } from './canvasTaskState'

function task(status: string, executionPhase?: CanvasTaskProjection['executionPhase']): CanvasTaskProjection {
  return { taskId: '1', objectId: 'node-1', mediaType: 'VIDEO', status, executionPhase } as unknown as CanvasTaskProjection
}

describe('canvas task progress state', () => {
  it('keeps accepted-but-queued Heart tasks in the waiting stage', () => {
    expect(canvasTaskState(task('PENDING'))).toMatchObject({ status: 'queued', nodeStatus: 'queued', stage: '等待调度' })
  })

  it('shows RUNNING from the server as generating, never only a wording change', () => {
    expect(canvasTaskState(task('RUNNING'))).toMatchObject({ status: 'running', nodeStatus: 'generating', stage: '生成中' })
  })

  it('keeps pre-submit and legacy upstream phases unchanged', () => {
    expect(canvasTaskState(task('PENDING', 'SUBMITTING')).stage).toBe('正在提交上游')
    expect(canvasTaskState(task('WAIT_POLL', 'UPSTREAM_PROCESSING')).stage).toBe('上游处理中')
    expect(canvasTaskState(task('QUEUED', 'WAITING_FOR_CAPACITY')).stage).toBe('等待调度')
  })
})
