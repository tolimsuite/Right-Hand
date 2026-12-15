import type {UserTaskRow} from '@/types/business-api'
import {invalidateUserTaskListCache, userTaskListRecentPage} from '@/utils/business-api'

export const FLOW_USER_TASK_LIST_READY_EVENT = 'create-flow-user-task-list-ready'

export type FlowUserTaskListReadyDetail = {
    projectId: number
    rows: UserTaskRow[]
}

export type FlowUserTaskListIntent = 'read' | 'bootstrap' | 'mutate'

type FlowTaskListRequest = {
    owner: symbol
    promise: Promise<UserTaskRow[]>
}

type QuietWindowState = {
    depth: number
    dirty: boolean
}

const inflightByProjectId = new Map<number, FlowTaskListRequest>()
const sessionCache = new Map<number, UserTaskRow[]>()
const quietWindowByProjectId = new Map<number, QuietWindowState>()

const refreshDebounceTimers = new Map<number, ReturnType<typeof setTimeout>>()

function isValidProjectId(projectId: number): boolean {
    return Number.isFinite(projectId) && projectId > 0
}

export function filterUserTaskRowsForEpisode(
    rows: UserTaskRow[],
    currentEpisodeId: number | null | undefined
): UserTaskRow[] {
    const currentEp = Number(currentEpisodeId)
    if (!Number.isFinite(currentEp) || currentEp <= 0) return rows
    return rows.filter((row) => {
        const rowEp = Number(row?.episodeId)
        if (!Number.isFinite(rowEp) || rowEp <= 0) return true
        return rowEp === currentEp
    })
}

export function getCachedFlowUserTaskList(projectId: number): UserTaskRow[] | null {
    if (!isValidProjectId(projectId)) return null
    const rows = sessionCache.get(projectId)
    return rows ? [...rows] : null
}

export function hasFlowUserTaskListCache(projectId: number): boolean {
    return isValidProjectId(projectId) && sessionCache.has(projectId)
}

export function dispatchFlowUserTaskListReady(projectId: number, rows: UserTaskRow[]): void {
    if (typeof window === 'undefined') return
    window.dispatchEvent(
        new CustomEvent<FlowUserTaskListReadyDetail>(FLOW_USER_TASK_LIST_READY_EVENT, {
            detail: {projectId, rows}
        })
    )
}

export function isFlowTaskListQuietWindowActive(projectId: number): boolean {
    const pid = Number(projectId)
    if (!isValidProjectId(pid)) return false
    return (quietWindowByProjectId.get(pid)?.depth ?? 0) > 0
}

function markFlowTaskListDirty(projectId: number): void {
    const pid = Number(projectId)
    if (!isValidProjectId(pid)) return
    const state = quietWindowByProjectId.get(pid)
    if (!state) {
        quietWindowByProjectId.set(pid, {depth: 0, dirty: true})
        return
    }
    state.dirty = true
}

export function beginFlowTaskListQuietWindow(projectId: number): void {
    const pid = Number(projectId)
    if (!isValidProjectId(pid)) return
    const existing = quietWindowByProjectId.get(pid)
    if (existing) {
        existing.depth += 1
        return
    }
    quietWindowByProjectId.set(pid, {depth: 1, dirty: false})
}

export function endFlowTaskListQuietWindow(projectId: number): void {
    const pid = Number(projectId)
    if (!isValidProjectId(pid)) return
    const state = quietWindowByProjectId.get(pid)
    if (!state) return
    state.depth = Math.max(0, state.depth - 1)
    if (state.depth > 0) return
    const shouldMutate = state.dirty
    quietWindowByProjectId.delete(pid)
    if (shouldMutate) {
        void fetchFlowUserTaskList(pid, {intent: 'mutate'})
    }
}

function resolveCachedOrInflight(pid: number): Promise<UserTaskRow[]> | null {
    const cached = sessionCache.get(pid)
    if (cached) return Promise.resolve([...cached])
    const inflight = inflightByProjectId.get(pid)
    if (inflight) return inflight.promise
    return null
}

function startNetworkFetch(pid: number, isMutate: boolean): Promise<UserTaskRow[]> {
    if (isMutate) {
        invalidateUserTaskListCache()
    }

    const owner = Symbol('flow-task-list-request')
    const promise = userTaskListRecentPage({projectId: pid})
        .then((rows) => {
            if (inflightByProjectId.get(pid)?.owner === owner) {
                sessionCache.set(pid, rows)
                dispatchFlowUserTaskListReady(pid, rows)
            }
            return rows
        })
        .finally(() => {
            if (inflightByProjectId.get(pid)?.owner === owner) {
                inflightByProjectId.delete(pid)
            }
        })

    inflightByProjectId.set(pid, {owner, promise})
    return promise
}

export function fetchFlowUserTaskList(
    projectId: number,
    options?: { intent?: FlowUserTaskListIntent }
): Promise<UserTaskRow[]> {
    const pid = Number(projectId)
    if (!isValidProjectId(pid)) return Promise.resolve([])

    const intent: FlowUserTaskListIntent = options?.intent ?? 'read'

    if (intent === 'read' || intent === 'bootstrap') {
        const hit = resolveCachedOrInflight(pid)
        if (hit) return hit
        return startNetworkFetch(pid, false)
    }

    if (isFlowTaskListQuietWindowActive(pid)) {
        markFlowTaskListDirty(pid)
        const hit = resolveCachedOrInflight(pid)
        if (hit) return hit
        return Promise.resolve([])
    }

    const inflight = inflightByProjectId.get(pid)
    if (inflight) return inflight.promise
    return startNetworkFetch(pid, true)
}

export function fetchFlowUserTaskListOnce(
    projectId: number,
    options?: { force?: boolean }
): Promise<UserTaskRow[]> {
    return fetchFlowUserTaskList(projectId, {
        intent: options?.force === true ? 'mutate' : 'read'
    })
}

export function scheduleFlowUserTaskListRefresh(
    projectId: number,
    options?: { force?: boolean; debounceMs?: number }
): void {
    const pid = Number(projectId)
    if (!isValidProjectId(pid)) return

    const intent: FlowUserTaskListIntent = options?.force === false ? 'read' : 'mutate'

    if (intent === 'read') {
        void fetchFlowUserTaskList(pid, {intent: 'read'})
        return
    }

    if (isFlowTaskListQuietWindowActive(pid)) {
        markFlowTaskListDirty(pid)
        return
    }

    const existingTimer = refreshDebounceTimers.get(pid)
    if (existingTimer) clearTimeout(existingTimer)
    const debounceMs = options?.debounceMs ?? 900

    const timer = setTimeout(() => {
        if (refreshDebounceTimers.get(pid) !== timer) return
        refreshDebounceTimers.delete(pid)
        if (isFlowTaskListQuietWindowActive(pid)) {
            markFlowTaskListDirty(pid)
            return
        }
        void fetchFlowUserTaskList(pid, {intent: 'mutate'})
    }, debounceMs)
    refreshDebounceTimers.set(pid, timer)
}

export function invalidateFlowUserTaskListCache(projectId?: number): void {
    if (projectId == null) {
        for (const timer of refreshDebounceTimers.values()) clearTimeout(timer)
        refreshDebounceTimers.clear()
        inflightByProjectId.clear()
        sessionCache.clear()
        quietWindowByProjectId.clear()
        return
    }
    const pid = Number(projectId)
    const timer = refreshDebounceTimers.get(pid)
    if (timer) clearTimeout(timer)
    refreshDebounceTimers.delete(pid)
    inflightByProjectId.delete(pid)
    sessionCache.delete(pid)
    quietWindowByProjectId.delete(pid)
}
