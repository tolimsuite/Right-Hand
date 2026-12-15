export type CreateFlowTaskCommandKind = 'resume' | 'restart' | 'track'

export interface CreateFlowTaskCommandDetail {
    taskId: number
    taskType: string | null
    sceneIds?: number[]
    manualAgentModelPick?: boolean
}

export const CREATE_FLOW_TASK_COMMAND_EVENTS: Record<CreateFlowTaskCommandKind, string> = {
    resume: 'create-flow-resume-task',
    restart: 'create-flow-restart-task',
    track: 'create-flow-track-task'
}

const PENDING_COMMAND_TTL_MS = 15_000

interface PendingCommand {
    detail: CreateFlowTaskCommandDetail
    issuedAt: number
}

const pendingByKind = new Map<CreateFlowTaskCommandKind, PendingCommand>()

export function dispatchCreateFlowTaskCommand(
    kind: CreateFlowTaskCommandKind,
    detail: CreateFlowTaskCommandDetail
): void {
    if (typeof window === 'undefined') return
    pendingByKind.set(kind, {detail, issuedAt: Date.now()})
    window.dispatchEvent(new CustomEvent(CREATE_FLOW_TASK_COMMAND_EVENTS[kind], {detail}))
}

export function ackCreateFlowTaskCommand(kind: CreateFlowTaskCommandKind, taskId: number): void {
    const pending = pendingByKind.get(kind)
    if (pending && pending.detail.taskId === taskId) {
        pendingByKind.delete(kind)
    }
}

export function consumePendingCreateFlowTaskCommand(
    kind: CreateFlowTaskCommandKind,
    accepts: (detail: CreateFlowTaskCommandDetail) => boolean
): CreateFlowTaskCommandDetail | null {
    const pending = pendingByKind.get(kind)
    if (!pending) return null
    if (Date.now() - pending.issuedAt > PENDING_COMMAND_TTL_MS) {
        pendingByKind.delete(kind)
        return null
    }
    if (!accepts(pending.detail)) return null
    pendingByKind.delete(kind)
    return pending.detail
}

export function createFlowTaskCommandEvent(
    kind: CreateFlowTaskCommandKind,
    detail: CreateFlowTaskCommandDetail
): CustomEvent<CreateFlowTaskCommandDetail> {
    return new CustomEvent(CREATE_FLOW_TASK_COMMAND_EVENTS[kind], {detail})
}
