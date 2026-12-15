export type AsyncIdleBarrier = {
    notifyStateChange: () => void
    waitForIdle: () => Promise<void>
}

export function createAsyncIdleBarrier(isBusy: () => boolean): AsyncIdleBarrier {
    const waiters = new Set<() => void>()

    const notifyStateChange = () => {
        if (isBusy()) return
        const pending = [...waiters]
        waiters.clear()
        for (const resolve of pending) resolve()
    }

    const waitForIdle = async () => {
        while (isBusy()) {
            await new Promise<void>((resolve) => {
                waiters.add(resolve)
                if (!isBusy() && waiters.delete(resolve)) resolve()
            })
        }
    }

    return {notifyStateChange, waitForIdle}
}
