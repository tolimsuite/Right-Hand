export function isModalFollowSupersededMessage(errorMessage: unknown): boolean {
    return String(errorMessage ?? '')
        .trim()
        .toLowerCase()
        .includes('superseded')
}

export type DeferredModalFollowHandling =
    | { kind: 'superseded' }
    | { kind: 'restore' }
    | { kind: 'stop' }

const DEFAULT_MAX_RESTORE_ATTEMPTS = 2

export function resolveDeferredModalFollowHandling(input: {
    errorMessage?: unknown
    restoreAttemptCount: number
    maxRestoreAttempts?: number
}): DeferredModalFollowHandling {
    if (isModalFollowSupersededMessage(input.errorMessage)) {
        return {kind: 'superseded'}
    }
    const max = input.maxRestoreAttempts ?? DEFAULT_MAX_RESTORE_ATTEMPTS
    const attempts = Number(input.restoreAttemptCount)
    const count = Number.isFinite(attempts) && attempts > 0 ? Math.floor(attempts) : 0
    if (count >= max) return {kind: 'stop'}
    return {kind: 'restore'}
}

export function nextModalSseRestoreDelayMs(input: {
    attemptCount: number
    baseDelayMs?: number
    maxDelayMs?: number
}): number {
    const base = input.baseDelayMs ?? 800
    const max = input.maxDelayMs ?? 5000
    const n = Number(input.attemptCount)
    const attempt = Number.isFinite(n) && n > 0 ? Math.floor(n) : 0
    const delay = base * 2 ** attempt
    return Math.min(max, delay)
}

export function tryAcquireModalFollowLock(locks: Set<string>, lockKey: string): boolean {
    const key = String(lockKey || '').trim()
    if (!key) return false
    if (locks.has(key)) return false
    locks.add(key)
    return true
}
