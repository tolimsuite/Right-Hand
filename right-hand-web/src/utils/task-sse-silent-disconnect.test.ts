import {describe, expect, it} from 'vitest'
import {
    isBenignTaskSseDisconnectMessage,
    isNavigationOrSuspendBatchMessage,
    isTaskBackgroundRunningMessage
} from './task-sse-silent-disconnect'

describe('localized task stream messages', () => {
    it('recognizes Chinese and English keep-alive and disconnect messages', () => {
        expect(isTaskBackgroundRunningMessage('后台执行')).toBe(true)
        expect(isTaskBackgroundRunningMessage('background execution')).toBe(true)
        expect(isNavigationOrSuspendBatchMessage('连接中断')).toBe(true)
        expect(isNavigationOrSuspendBatchMessage('Connection interrupted')).toBe(true)
        expect(isBenignTaskSseDisconnectMessage('任务连接异常')).toBe(true)
        expect(isBenignTaskSseDisconnectMessage('Task connection error')).toBe(true)
        expect(isNavigationOrSuspendBatchMessage('任务已取消')).toBe(false)
        expect(isNavigationOrSuspendBatchMessage('task canceled')).toBe(false)
    })
})
