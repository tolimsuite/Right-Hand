import {translate as translateGlobal} from '@/locales'
import {formatTaskEtaText, formatTaskWaitReason, normalizeTaskEta} from '@/utils/task-sse-progress-text'
import type {CanvasTaskProjection} from '@/types/canvas-api'
import type {NodeStatus, TaskStatus} from '@/types'

export function isCanvasTaskTerminal(status: string): boolean {
    return ['SUCCEEDED', 'FAILED', 'CANCELLED', 'CANCELED'].includes(status.toUpperCase())
}

export function canvasTaskAwaitingVerification(task: Pick<CanvasTaskProjection, 'status' | 'eta'>): boolean {
    return !isCanvasTaskTerminal(task.status) && task.eta?.waitReasonCode === 'SUBMISSION_RESULT_UNKNOWN'
}

export function canvasTaskProgress(task: Pick<CanvasTaskProjection, 'status' | 'eta' | 'progress'>): number | null {
    if (task.status.toUpperCase() === 'SUCCEEDED') return 100
    if (!isCanvasTaskTerminal(task.status) && formatTaskWaitReason(task.eta)) return null
    const value = task.eta?.displayProgress ?? task.progress
    return typeof value === 'number' && Number.isFinite(value) ? Math.max(0, Math.min(95, Math.round(value))) : null
}

const CAPACITY_LABEL_KEYS: Record<string, string> = {
    MODEL_CAPACITY: 'components.supporting.utils.canvas.canvas.task.state.capacity.model',
    PROVIDER_CAPACITY: 'components.supporting.utils.canvas.canvas.task.state.capacity.provider',
    ACCOUNT_CAPACITY: 'components.supporting.utils.canvas.canvas.task.state.capacity.account',
    PLATFORM_CAPACITY: 'components.supporting.utils.canvas.canvas.task.state.capacity.platform'
}

export function canvasVideoFinishEta(task: CanvasTaskProjection) {
    if (task.mediaType !== 'VIDEO' || isCanvasTaskTerminal(task.status)) return undefined
    const eta = normalizeTaskEta(task.eta)
    const p50 = eta?.estimatedFinishAtP50
    const p90 = eta?.estimatedFinishAtP90
    return typeof p50 === 'number' && typeof p90 === 'number' ? {p50, p90} : undefined
}

export function canvasTaskState(task: CanvasTaskProjection): {
    status: TaskStatus
    nodeStatus: NodeStatus
    stage: string
} {
    const status = task.status.toUpperCase()
    if (status === 'SUCCEEDED')
        return {
            status: 'succeeded',
            nodeStatus: 'success',
            stage: translateGlobal('components.supporting.utils.canvas.canvas.task.state.5e7b376a')
        }
    if (status === 'FAILED')
        return {
            status: 'failed',
            nodeStatus: 'failed',
            stage: translateGlobal('components.supporting.utils.canvas.canvas.task.state.f133f05a')
        }
    if (status.startsWith('CANCEL'))
        return {
            status: 'cancelled',
            nodeStatus: 'empty',
            stage: translateGlobal('components.supporting.utils.canvas.canvas.task.state.212e800b')
        }
    const waitReason = formatTaskWaitReason(task.eta)
    if (waitReason) return {status: status === 'QUEUED' ? 'queued' : 'waiting', nodeStatus: 'queued', stage: waitReason}
    const timing = formatTaskEtaText(normalizeTaskEta(task.eta))
    const suffix = timing ? ` · ${timing}` : ''
    if (task.executionPhase === 'SAVING_MEDIA')
        return {
            status: 'running',
            nodeStatus: 'generating',
            stage: translateGlobal('components.supporting.utils.canvas.canvas.task.state.fb3978d2')
        }
    if (status === 'QUEUED') {
        const capacityKey = task.queueWaitReason ? CAPACITY_LABEL_KEYS[task.queueWaitReason] : undefined
        const reason = capacityKey
            ? translateGlobal(capacityKey)
            : translateGlobal('components.supporting.utils.canvas.canvas.task.state.9f50fbac')
        const ahead =
            task.queuePosition && task.queuePosition > 1
                ? translateGlobal('components.supporting.utils.canvas.canvas.task.state.ee0135e1', {
                      p0: task.queuePosition - 1
                  })
                : ''
        return {status: 'queued', nodeStatus: 'queued', stage: reason + ahead + suffix}
    }
    if (task.executionPhase === 'UPSTREAM_PROCESSING')
        return {
            status: 'running',
            nodeStatus: 'generating',
            stage: translateGlobal('components.supporting.utils.canvas.canvas.task.state.118e3fe1') + suffix
        }
    if (task.executionPhase === 'SUBMITTING')
        return {
            status: 'running',
            nodeStatus: 'generating',
            stage: translateGlobal('components.supporting.utils.canvas.canvas.task.state.50c76ba5') + suffix
        }
    return {
        status: status === 'SUBMITTING' ? 'waiting' : 'running',
        nodeStatus: 'generating',
        stage:
            (status === 'SUBMITTING'
                ? translateGlobal('components.supporting.utils.canvas.canvas.task.state.73ea382e')
                : translateGlobal('components.supporting.utils.canvas.canvas.task.state.11f883ff')) + suffix
    }
}
