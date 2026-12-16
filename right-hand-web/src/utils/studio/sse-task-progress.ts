import {translate as translateGlobal} from '@/locales'
import type {Task} from '@/types'
import {formatTaskWaitReason, type TaskSseProgressInput, withTaskSseDisplayTiming} from '@/utils/task-sse-progress-text'

export interface SseTaskProgressInput extends TaskSseProgressInput {
    percent?: number
}

function stripTrailingProgressPercent(text: string): string {
    return text.replace(/(?:[·\uFF0C,]\s*|\s+)\d{1,3}%\s*$/u, '').trim()
}

function resolveDisplayProgress(input: SseTaskProgressInput): number | undefined {
    const etaPercent = Number(input.eta?.displayProgress)
    if (Number.isFinite(etaPercent)) {
        return Math.max(0, Math.min(100, Math.round(etaPercent)))
    }
    const percent = Number(input.progress ?? input.percent)
    if (!Number.isFinite(percent)) return undefined
    return Math.max(0, Math.min(100, percent))
}

export function sseTaskProgressPatch(
    input: SseTaskProgressInput
): Pick<Task, 'stage'> & Partial<Pick<Task, 'progress'>> {
    const waiting = formatTaskWaitReason(input.eta)
    if (
        waiting &&
        !['SUCCEEDED', 'SUCCESS', 'COMPLETED', 'FAILED', 'PARTIAL_FAILED', 'CANCELLED', 'CANCELED'].includes(
            String(input.status || '').toUpperCase()
        )
    )
        return {stage: waiting, progress: undefined}
    const display = withTaskSseDisplayTiming(input)
    const stage =
        stripTrailingProgressPercent(String(display.message || display.stepTitle || '').trim()) ||
        translateGlobal('components.utils.studio.sse.task.progress.18ccce72')
    const progress = resolveDisplayProgress({...input, eta: display.eta ?? input.eta})
    if (progress == null) return {stage}
    return {stage, progress}
}
