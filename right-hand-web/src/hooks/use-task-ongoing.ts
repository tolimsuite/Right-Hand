import type {UserTaskRow} from '@/types/business-api'
import {userTaskDetailCached} from '@/utils/business-api'

const locallyTerminalTaskIds = new Map<number, number>()
const LOCALLY_TERMINAL_TTL_MS = 20_000

export function markUserTaskLocallyTerminal(taskId: number): void {
    const id = Number(taskId)
    if (!Number.isFinite(id) || id <= 0) return
    locallyTerminalTaskIds.set(id, Date.now() + LOCALLY_TERMINAL_TTL_MS)
}

export function isUserTaskLocallyTerminal(taskId: number): boolean {
    const id = Number(taskId)
    if (!Number.isFinite(id) || id <= 0) return false
    const exp = locallyTerminalTaskIds.get(id)
    if (exp == null) return false
    if (Date.now() > exp) {
        locallyTerminalTaskIds.delete(id)
        return false
    }
    return true
}

export function isTaskOngoingStatus(status: unknown): boolean {
    const st = String(status ?? '').trim().toUpperCase()
    return (
        st === 'PENDING' ||
        st === 'PROCESSING' ||
        st === 'QUEUED' ||
        st === 'RUNNING' ||
        st === 'WAITING' ||
        st === '0'
    )
}

export async function isUserOrMediaTaskOngoing(taskId: number): Promise<boolean> {
    const id = Number(taskId)
    if (!Number.isFinite(id) || id <= 0) return false
    if (isUserTaskLocallyTerminal(id)) return false
    try {
        const detail = await userTaskDetailCached(id)
        return detail ? isTaskOngoingStatus(detail.status) : false
    } catch {
        return false
    }
}

export async function refreshOngoingUserTaskRowsFromDetail(
    rows: UserTaskRow[],
    options?: { reconcileWithDetail?: boolean }
): Promise<UserTaskRow[]> {
    if (!rows.length) return []
    const reconcile = options?.reconcileWithDetail !== false

    return Promise.all(
        rows.map(async (row) => {
            const id = Number(row.id)
            if (Number.isFinite(id) && id > 0 && isUserTaskLocallyTerminal(id)) {
                if (isTaskOngoingStatus(row.status)) {
                    return {...row, status: 'SUCCEEDED'}
                }
                return row
            }
            if (!reconcile || !isTaskOngoingStatus(row.status)) return row
            if (!Number.isFinite(id) || id <= 0) return row
            try {
                const detail = await userTaskDetailCached(id)
                if (!detail) return row
                const detailStatus = detail.status
                if (detailStatus != null && String(detailStatus).trim() !== '') {
                    return {...row, status: detailStatus}
                }
            } catch {
            }
            return row
        })
    )
}
