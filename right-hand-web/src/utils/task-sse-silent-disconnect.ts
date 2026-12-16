import {translate as translateGlobal} from '@/locales'
import {includesLocalizedText} from '@/utils/localized-text-match'

export const TASK_BACKGROUND_RUNNING_MESSAGE_KEY = 'components.supporting.tasks.background_running'

export function getTaskBackgroundRunningMessage(): string {
    return translateGlobal(TASK_BACKGROUND_RUNNING_MESSAGE_KEY)
}

export function isTaskBackgroundRunningMessage(message: unknown): boolean {
    const text = String(message ?? '')
    return (
        text === getTaskBackgroundRunningMessage() ||
        includesLocalizedText(text, 'components.utils.task.sse.silent.disconnect.background_execution') ||
        includesLocalizedText(text, 'components.utils.task.sse.silent.disconnect.auto_resume_progress')
    )
}

export function isContextSwitchKeepAliveMessage(message: unknown): boolean {
    return includesLocalizedText(message, 'components.utils.task.sse.silent.disconnect.context_switched')
}

export function isBenignTaskSseDisconnectMessage(msg: unknown): boolean {
    const lower = String(msg ?? '')
        .trim()
        .toLowerCase()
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
        includesLocalizedText(lower, 'components.utils.task.sse.silent.disconnect.disconnected') ||
        includesLocalizedText(lower, 'components.utils.task.sse.silent.disconnect.connection_interrupted') ||
        lower.includes('body stream') ||
        includesLocalizedText(lower, 'components.utils.task.sse.silent.disconnect.task_connection_interrupted') ||
        includesLocalizedText(lower, 'components.utils.task.sse.silent.disconnect.task_connection_error') ||
        (lower.includes('fetch') && lower.includes('failed'))
    )
}

export function isNavigationOrSuspendBatchMessage(message: unknown): boolean {
    const text = String(message ?? '').trim()
    if (!text) return false
    if (
        includesLocalizedText(text, 'components.utils.task.sse.silent.disconnect.stopped') ||
        includesLocalizedText(text, 'components.utils.task.sse.silent.disconnect.task_canceled')
    ) {
        return false
    }
    if (isTaskBackgroundRunningMessage(text) || isContextSwitchKeepAliveMessage(text)) {
        return true
    }
    if (
        includesLocalizedText(text, 'components.utils.task.sse.silent.disconnect.connection_interrupted') ||
        includesLocalizedText(text, 'components.utils.task.sse.silent.disconnect.connection_error')
    ) {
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
    if (lower.includes('connection') || lower.includes('body stream')) return true
    if (includesLocalizedText(lower, 'components.utils.task.sse.silent.disconnect.disconnected')) return true
    if (lower.includes('fetch') && lower.includes('failed')) return true
    return false
}

export function shouldSilentStoryboardBatchToast(message: unknown): boolean {
    return isNavigationOrSuspendBatchMessage(message)
}

export function shouldKeepImageBatchLoadingAfterFollowMessage(message: unknown): boolean {
    return isNavigationOrSuspendBatchMessage(message)
}

export function shouldPreferSseBusinessTerminalOverOngoingDetail(
    event:
        | {
              type?: string
              errorMessage?: string
          }
        | null
        | undefined
): boolean {
    if (!event) return false
    if (event.type === 'cancelled') return true
    if (event.type === 'error') {
        return !isBenignTaskSseDisconnectMessage(event.errorMessage)
    }
    return false
}
