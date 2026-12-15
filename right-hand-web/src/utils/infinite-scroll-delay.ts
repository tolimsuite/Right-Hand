export const INFINITE_SCROLL_APPEND_DELAY_MS = 1000

export function waitInfiniteScrollAppendDelay(
    startedAt: number,
    delayMs = INFINITE_SCROLL_APPEND_DELAY_MS
): Promise<void> {
    const remaining = Math.max(0, delayMs - (Date.now() - startedAt))
    if (remaining <= 0) return Promise.resolve()
    return new Promise((resolve) => {
        setTimeout(resolve, remaining)
    })
}
