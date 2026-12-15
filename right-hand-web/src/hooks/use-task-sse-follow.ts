import {translate as translateGlobal} from '@/locales'
import {createTaskStream, taskStreamDoneForRace, type TaskStreamResult} from '@/hooks/use-task-stream'
import type {UserTaskDetailData} from '@/types/business-api'
import {invalidateUserTaskDetailCache, userTaskDetailCached} from '@/utils/business-api'
import {suspendTaskSseFollowSlots, type TaskSseFollowSlot} from '@/utils/task-sse-follow-registry'
import type {TaskSseProgressInput} from '@/utils/task-sse-progress-text'
import {isBenignTaskSseDisconnectMessage} from '@/utils/task-sse-silent-disconnect'
import {scheduleUserBalanceRefresh} from '@/utils/user-balance-refresh'

export type TaskSseTerminalWaitResult =
    | { kind: 'sse'; event: TaskStreamResult }
    | { kind: 'timeout' }
    | { kind: 'superseded' }

export function normalizeTaskStatus(status: unknown): string {
    return String(status ?? '').trim().toUpperCase()
}

export function isTerminalTaskStatus(status: unknown): boolean {
    const st = normalizeTaskStatus(status)
    return st === 'SUCCEEDED' || st === 'FAILED' || st === 'CANCELLED' || st === 'PARTIAL_FAILED'
}

export function isOngoingUserTaskStatus(status: unknown): boolean {
    const s = normalizeTaskStatus(status)
    return (
        s === 'PENDING' ||
        s === 'PROCESSING' ||
        s === 'RUNNING' ||
        s === 'QUEUED' ||
        s === 'WAITING' ||
        s === '0'
    )
}

export type UserTaskTerminalResolution =
    | { kind: 'succeeded'; taskId: number; detail: UserTaskDetailData | null }
    | { kind: 'partial_failed'; taskId: number; detail: UserTaskDetailData | null }
    | { kind: 'failed'; taskId: number; errorMessage: string; detail?: UserTaskDetailData | null }
    | { kind: 'cancelled'; taskId: number; message: string; detail?: UserTaskDetailData | null }
    | { kind: 'ongoing'; taskId: number; detail?: UserTaskDetailData | null }

export async function isUserTaskTerminal(taskId: number): Promise<boolean> {
    const detail = await userTaskDetailCached(taskId)
    if (!detail) return false
    return isTerminalTaskStatus(detail.status)
}

export async function resolveUserTaskTerminalOutcome(
    taskId: number,
    options?: { force?: boolean }
): Promise<UserTaskTerminalResolution> {
    const id = Number(taskId)
    if (!Number.isFinite(id) || id <= 0) {
        return {
            kind: 'failed',
            taskId: id,
            errorMessage: translateGlobal('components.supporting.hooks.use.task.sse.follow.1865e4e0')
        }
    }
    const detail = options?.force
        ? await fetchUserTaskDetailOnce(id)
        : await userTaskDetailCached(id)
    const st = normalizeTaskStatus(detail?.status ?? '')
    if (st === 'SUCCEEDED') return {kind: 'succeeded', taskId: id, detail}
    if (st === 'PARTIAL_FAILED') return {kind: 'partial_failed', taskId: id, detail}
    if (st === 'CANCELLED') {
        return {
            kind: 'cancelled',
            taskId: id,
            message: String(detail?.errorMessage || translateGlobal('components.supporting.hooks.use.task.sse.follow.44e60ec3')),
            detail
        }
    }
    if (st === 'FAILED') {
        return {
            kind: 'failed',
            taskId: id,
            errorMessage: String(detail?.errorMessage || translateGlobal('components.supporting.hooks.use.task.sse.follow.df100508')),
            detail
        }
    }
    return {kind: 'ongoing', taskId: id, detail}
}

export async function fetchUserTaskDetailOnce(taskId: number): Promise<UserTaskDetailData | null> {
    const id = Number(taskId)
    if (!Number.isFinite(id) || id <= 0) return null
    const now = Date.now()
    const existing = terminalDetailOnceByTaskId.get(id)
    if (existing && existing.expiresAt > now) return existing.promise

    invalidateUserTaskDetailCache(id)
    const promise = userTaskDetailCached(id, {force: true}).catch((error) => {
        terminalDetailOnceByTaskId.delete(id)
        throw error
    })
    terminalDetailOnceByTaskId.set(id, {
        promise,
        expiresAt: now + TERMINAL_DETAIL_ONCE_TTL_MS
    })
    return promise
}

const TERMINAL_DETAIL_ONCE_TTL_MS = 10_000
const terminalDetailOnceByTaskId = new Map<
    number,
    { promise: Promise<UserTaskDetailData | null>; expiresAt: number }
>()

export const TASK_SSE_TIMEOUT_MS = 30 * 60 * 1000

const DEFAULT_TASK_SSE_TIMEOUT_MS = TASK_SSE_TIMEOUT_MS

const activeTaskSseFollowSlots = new Map<number, TaskSseFollowSlot>()

export function suspendAllTaskSseFollows(): number {
    return suspendTaskSseFollowSlots(activeTaskSseFollowSlots)
}

export function suspendTaskSseFollow(taskId: number): boolean {
    return suspendTaskSseFollowSlots(activeTaskSseFollowSlots, taskId) > 0
}

export function hasLiveTaskSseFollow(taskId: number): boolean {
    const tid = Number(taskId)
    if (!Number.isFinite(tid) || tid <= 0) return false
    const slot = activeTaskSseFollowSlots.get(tid)
    return !!slot && !slot.superseded
}

function claimTaskSseFollowSlot(taskId: number): TaskSseFollowSlot {
    const prev = activeTaskSseFollowSlots.get(taskId)
    if (prev) {
        prev.superseded = true
        try {
            prev.abort()
        } catch {
        }
    }
    const slot: TaskSseFollowSlot = {
        superseded: false,
        abort: () => {
        }
    }
    activeTaskSseFollowSlots.set(taskId, slot)
    return slot
}

function releaseTaskSseFollowSlot(taskId: number, slot: TaskSseFollowSlot) {
    if (activeTaskSseFollowSlots.get(taskId) === slot) {
        activeTaskSseFollowSlots.delete(taskId)
    }
}

export async function waitUserTaskSseTerminal(payload: {
    taskId: number
    timeoutMs?: number
    initialProgress?: TaskSseProgressInput | null
    onProgress?: (p: TaskSseProgressInput & { percent?: number }) => void
}): Promise<TaskSseTerminalWaitResult> {
    const taskId = Number(payload.taskId)
    const timeoutMs = payload.timeoutMs ?? DEFAULT_TASK_SSE_TIMEOUT_MS
    const {onProgress} = payload

    if (!Number.isFinite(taskId) || taskId <= 0) {
        return {kind: 'timeout'}
    }

    const slot = claimTaskSseFollowSlot(taskId)
    let latestProgress = payload.initialProgress ?? null

    const runOnce = async (): Promise<TaskSseTerminalWaitResult> => {
        if (slot.superseded) return {kind: 'superseded'}

        const stream = createTaskStream(taskId, {initialProgress: latestProgress})
        slot.abort = () => {
            try {
                stream.close()
            } catch {
            }
        }

        const stopProgress = stream.subscribeProgress((p) => {
            latestProgress = p
            onProgress?.({
                ...p,
                percent: typeof p.progress === 'number' ? p.progress : undefined
            })
        })

        let settled = false
        let timeoutTimer: ReturnType<typeof setTimeout> | null = null
        const cleanup = () => {
            if (settled) return
            settled = true
            if (timeoutTimer) {
                clearTimeout(timeoutTimer)
                timeoutTimer = null
            }
            stopProgress()
            try {
                stream.close()
            } catch {
            }
        }

        try {
            const ssePromise = taskStreamDoneForRace(stream).then((event) => ({
                kind: 'sse' as const,
                event
            }))
            const timeoutPromise = new Promise<{ kind: 'timeout' }>((resolve) => {
                timeoutTimer = setTimeout(() => {
                    timeoutTimer = null
                    resolve({kind: 'timeout'})
                }, timeoutMs)
            })
            const winner = await Promise.race([ssePromise, timeoutPromise])
            cleanup()
            if (slot.superseded) return {kind: 'superseded'}
            return winner
        } catch {
            cleanup()
            if (slot.superseded) return {kind: 'superseded'}
            return {kind: 'timeout'}
        }
    }

    try {
        for (let attempt = 0; attempt < 2; attempt++) {
            const winner = await runOnce()
            if (winner.kind === 'superseded') return winner
            if (winner.kind === 'timeout') {
                await maybeScheduleBalanceRefreshIfTaskTerminal(taskId)
                return winner
            }

            const ev = winner.event
            const benignError = ev.type === 'error' && isBenignTaskSseDisconnectMessage(ev.errorMessage)
            if (!benignError || attempt >= 1) return winner

            if (slot.superseded) return {kind: 'superseded'}
            const outcome = await resolveUserTaskTerminalOutcome(taskId)
            if (slot.superseded) return {kind: 'superseded'}
            if (outcome.kind !== 'ongoing') {
                scheduleUserBalanceRefresh()
                return winner
            }
        }
        return {kind: 'timeout'}
    } finally {
        releaseTaskSseFollowSlot(taskId, slot)
    }
}

async function maybeScheduleBalanceRefreshIfTaskTerminal(taskId: number) {
    try {
        const detail = await fetchUserTaskDetailOnce(taskId)
        if (isTerminalTaskStatus(detail?.status)) {
            scheduleUserBalanceRefresh()
        }
    } catch {
    }
}

export async function shouldDeferModalTaskFollowFailure(
    taskId: number,
    errorMessage: unknown
): Promise<boolean> {
    if (!isBenignTaskSseDisconnectMessage(errorMessage)) return false
    const outcome = await resolveUserTaskTerminalOutcome(taskId)
    return outcome.kind === 'ongoing'
}
