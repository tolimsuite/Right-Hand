const DEFAULT_WINDOW_MS = 3000
const DEFAULT_MAX_CONNECTS = 6
const PRUNE_THRESHOLD = 256

const recentConnectAtByTaskId = new Map<number, number[]>()

function pruneExpiredTaskEntries(now: number, windowMs: number) {
    if (recentConnectAtByTaskId.size < PRUNE_THRESHOLD) return
    for (const [id, timestamps] of recentConnectAtByTaskId) {
        const recent = timestamps.filter((timestamp) => now - timestamp < windowMs)
        if (recent.length) recentConnectAtByTaskId.set(id, recent)
        else recentConnectAtByTaskId.delete(id)
    }
}

export function claimTaskStreamConnectSlot(
    taskId: number,
    options?: { now?: number; windowMs?: number; maxConnects?: number }
): boolean {
    const id = Number(taskId)
    if (!Number.isFinite(id) || id <= 0) return false

    const now = options?.now ?? Date.now()
    const windowMs = options?.windowMs ?? DEFAULT_WINDOW_MS
    const maxConnects = options?.maxConnects ?? DEFAULT_MAX_CONNECTS
    pruneExpiredTaskEntries(now, windowMs)

    const prev = recentConnectAtByTaskId.get(id) || []
    const recent = prev.filter((t) => now - t < windowMs)
    if (recent.length >= maxConnects) {
        recentConnectAtByTaskId.set(id, recent)
        return false
    }
    recent.push(now)
    recentConnectAtByTaskId.set(id, recent)
    return true
}

export function resetTaskStreamConnectGuardForTests() {
    recentConnectAtByTaskId.clear()
}
