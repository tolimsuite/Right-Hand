import { describe, expect, it } from 'vitest'
import { canvasTaskCanCancel, canvasTaskHeartAsyncCancelNotice } from './canvasTaskCancel'

describe('canvas task cancellation state', () => {
  it('allows server-authorized PENDING-mapped queued and RUNNING Heart async tasks', () => {
    expect(canvasTaskCanCancel({ canvasTaskId: '11', status: 'queued', canCancel: true, dispatchMode: 'HEART_ASYNC' })).toBe(true)
    expect(canvasTaskCanCancel({ canvasTaskId: '11', status: 'running', canCancel: true, dispatchMode: 'HEART_ASYNC' })).toBe(true)
    expect(canvasTaskCanCancel({ canvasTaskId: '11', status: 'waiting', canCancel: true, dispatchMode: 'HEART_ASYNC' })).toBe(false)
    expect(canvasTaskCanCancel({ canvasTaskId: '11', status: 'running', canCancel: false, dispatchMode: 'HEART_ASYNC' })).toBe(false)
    expect(canvasTaskCanCancel({ status: 'running', canCancel: true, dispatchMode: 'HEART_ASYNC' })).toBe(false)
  })

  it('explains only HEART_ASYNC cancellation stops result adoption', () => {
    expect(canvasTaskHeartAsyncCancelNotice({ status: 'queued', dispatchMode: 'HEART_ASYNC' }))
      .toBe('取消后停止采纳结果，上游可能继续执行')
    expect(canvasTaskHeartAsyncCancelNotice({ status: 'running', dispatchMode: 'HEART_ASYNC' }))
      .toBe('取消后停止采纳结果，上游可能继续执行')
    expect(canvasTaskHeartAsyncCancelNotice({ status: 'queued', dispatchMode: 'POLL_ONLY' })).toBeNull()
    expect(canvasTaskHeartAsyncCancelNotice({ status: 'succeeded', dispatchMode: 'HEART_ASYNC' })).toBeNull()
  })
})
