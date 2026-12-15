export type CoalescedAsyncRunner = {
    request: () => Promise<void>
    dispose: () => void
    isRunning: () => boolean
}

export function createCoalescedAsyncRunner(
    runOnce: () => void | Promise<void>
): CoalescedAsyncRunner {
    let requested = false
    let disposed = false
    let owner: Promise<void> | null = null

    const drain = async () => {
        try {
            while (requested && !disposed) {
                requested = false
                await runOnce()
            }
        } finally {
            owner = null
            if (requested && !disposed) void request()
        }
    }

    const request = (): Promise<void> => {
        if (disposed) return Promise.resolve()
        requested = true
        if (!owner) {
            const pending = Promise.resolve().then(drain)
            owner = pending
        }
        return owner
    }

    return {
        request,
        dispose: () => {
            disposed = true
            requested = false
        },
        isRunning: () => owner != null
    }
}
