import {translate as translateGlobal} from '@/locales'

export const TASK_BACKGROUND_RUNNING_MESSAGE_KEY = 'components.supporting.tasks.background_running'

export function getTaskBackgroundRunningMessage(): string {
    return translateGlobal(TASK_BACKGROUND_RUNNING_MESSAGE_KEY)
}

export function isTaskBackgroundRunningMessage(message: unknown): boolean {
    const text = String(message ?? '')
    return (
        text === getTaskBackgroundRunningMessage() ||
        text.includes('后台执行') ||
        text.includes('自动恢复进度')
    )
}

export function isContextSwitchKeepAliveMessage(message: unknown): boolean {
    return String(message ?? '').includes('已切换作品')
}

export function isBenignTaskSseDisconnectMessage(msg: unknown): boolean {
    const lower = String(msg ?? '').trim().toLowerCase()
    if (!lower) return false
    return (
        lower.includes('abort') ||
        lower.includes('superseded') ||
        lower.includes('cancel') ||
        lower.includes('user aborted') ||
        lower.includes('signal is aborted') ||
        lower.includes('ended unexpectedly') ||
        lower.includes('sse aborted') ||
        lower.includes('rate limited') ||
        lower.includes('networkerror') ||
        lower.includes('failed to fetch') ||
        lower.includes('load failed') ||
        lower.includes('network error') ||
        lower.includes('err_network') ||
        lower.includes('connection') ||
        lower.includes('断开') ||
        lower.includes('连接中断') ||
        lower.includes('body stream') ||
        lower.includes('任务连接中断') ||
        lower.includes('任务连接异常') ||
        (lower.includes('fetch') && lower.includes('failed'))
    )
}

export function isNavigationOrSuspendBatchMessage(message: unknown): boolean {
    const text = String(message ?? '').trim()
    if (!text) return false
    if (text.includes('已停止') || text.includes('任务已取消') || text === '任务已取消') {
        return false
    }
    if (isTaskBackgroundRunningMessage(text) || isContextSwitchKeepAliveMessage(text)) {
        return true
    }
    if (text.includes('连接中断') || text.includes('连接异常')) {
        return true
    }
    const lower = text.toLowerCase()
    if (lower.includes('superseded')) return true
    if (lower.includes('abort')) return true
    if (lower.includes('ended unexpectedly')) return true
    if (lower.includes('sse aborted')) return true
    if (lower.includes('rate limited')) return true
    if (lower.includes('networkerror') || lower.includes('network error') || lower.includes('err_network')) {
        return true
    }
    if (lower.includes('failed to fetch') || lower.includes('load failed')) return true
    if (lower.includes('connection') || lower.includes('断开') || lower.includes('body stream')) {
        return true
    }
    if (lower.includes('fetch') && lower.includes('failed')) return true
    return false
}

export function shouldSilentStoryboardBatchToast(message: unknown): boolean {
    return isNavigationOrSuspendBatchMessage(message)
}

export function shouldKeepImageBatchLoadingAfterFollowMessage(message: unknown): boolean {
    return isNavigationOrSuspendBatchMessage(message)
}

export function shouldPreferSseBusinessTerminalOverOngoingDetail(event: {
    type?: string
    errorMessage?: string
} | null | undefined): boolean {
    if (!event) return false
    if (event.type === 'cancelled') return true
    if (event.type === 'error') {
        return !isBenignTaskSseDisconnectMessage(event.errorMessage)
    }
    return false
}
