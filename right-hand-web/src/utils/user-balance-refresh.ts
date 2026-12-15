export const USER_BALANCE_REFRESH_DEBOUNCE_MS = 400

export function shouldRefreshBalanceOnTerminalKind(kind: string): boolean {
    return (
        kind === 'succeeded' ||
        kind === 'partial_failed' ||
        kind === 'failed' ||
        kind === 'cancelled'
    )
}

export function shouldRefreshBalanceOnSseEventType(type: string): boolean {
    return (
        type === 'complete' ||
        type === 'partial_failed' ||
        type === 'error' ||
        type === 'cancelled'
    )
}

type RefreshFn = () => Promise<unknown>

let debounceTimer: ReturnType<typeof setTimeout> | null = null
let refreshImpl: RefreshFn | null = null

export function setUserBalanceRefreshImpl(fn: RefreshFn | null) {
    refreshImpl = fn
}

export function resetUserBalanceRefreshForTest() {
    if (debounceTimer) {
        clearTimeout(debounceTimer)
        debounceTimer = null
    }
}

async function defaultRefresh(): Promise<unknown> {
    const {useUserStore} = await import('@/stores/canvas/user')
    return useUserStore.getState().fetchBalance()
}

export function scheduleUserBalanceRefresh(options?: {
    debounceMs?: number
}): void {
    if (refreshImpl == null && (typeof window !== 'undefined') === false) return
    if (refreshImpl == null && typeof window === 'undefined') return
    const debounceMs = options?.debounceMs ?? USER_BALANCE_REFRESH_DEBOUNCE_MS
    if (debounceTimer) clearTimeout(debounceTimer)
    debounceTimer = setTimeout(() => {
        debounceTimer = null
        const run = refreshImpl ?? defaultRefresh
        void run().catch(() => {
        })
    }, debounceMs)
}
