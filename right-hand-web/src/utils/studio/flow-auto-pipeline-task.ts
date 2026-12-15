import {translate as translateGlobal} from '@/locales'
import {createTaskStream} from '@/hooks/use-task-stream'
import {handleSseErrorRecharge, openRechargeModalFromInsufficientBalance} from '@/utils/api'
import type {TaskSseProgressInput} from '@/utils/task-sse-progress-text'

export type StudioFlowTaskProgressSnapshot = TaskSseProgressInput

export async function waitStudioFlowTaskStreamDone(
    taskId: number,
    onProgress?: (snapshot: StudioFlowTaskProgressSnapshot) => void
): Promise<{ ok: boolean; partial?: boolean; message?: string }> {
    const stream = createTaskStream(taskId)
    const stopWatch = onProgress
        ? stream.subscribeProgress((payload) => {
            if (!payload) return
            onProgress(payload)
        })
        : () => {
        }

    try {
        const result = await stream.done
        if (result.type === 'complete') return {ok: true}
        if (result.type === 'partial_failed') {
            return {
                ok: false,
                partial: true,
                message: translateGlobal('components.utils.studio.flow.auto.pipeline.task.7a552c40')
            }
        }
        if (result.type === 'cancelled') {
            return {
                ok: false,
                message: result.message || translateGlobal('components.utils.studio.flow.auto.pipeline.task.44e60ec3')
            }
        }
        const errorMessage = result.errorMessage || translateGlobal('components.utils.studio.flow.auto.pipeline.task.df100508')
        handleSseErrorRecharge(result.errorData, errorMessage)
        return {ok: false, message: errorMessage}
    } finally {
        stopWatch()
        try {
            stream.close()
        } catch {
        }
    }
}

export function maybeOpenStudioFlowRechargeFromMessage(message?: string): void {
    if (!message) return
    openRechargeModalFromInsufficientBalance(message)
}
