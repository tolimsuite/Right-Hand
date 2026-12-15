export type AsyncMountGate = {
    begin: () => number
    dispose: () => void
    isCurrent: (token: number) => boolean
}

export function createAsyncMountGate(): AsyncMountGate {
    let generation = 0
    let disposed = true

    return {
        begin() {
            disposed = false
            generation += 1
            return generation
        },
        dispose() {
            disposed = true
            generation += 1
        },
        isCurrent(token: number) {
            return !disposed && token === generation
        }
    }
}

export function isValidQuillContainer(el: unknown): el is HTMLElement {
    if (el == null || typeof el !== 'object') return false
    const node = el as { nodeType?: number; isConnected?: boolean }
    return node.nodeType === 1 && node.isConnected === true
}

export function shouldProceedQuillMount(input: {
    token: number
    gate: Pick<AsyncMountGate, 'isCurrent'>
    container: unknown
}): boolean {
    return input.gate.isCurrent(input.token) && isValidQuillContainer(input.container)
}

export function createQuillSafely<T>(
    create: (container: HTMLElement) => T,
    container: unknown
): T | null {
    if (!isValidQuillContainer(container)) return null
    try {
        return create(container)
    } catch (err) {
        const msg = err instanceof Error ? err.message : String(err)
        if (/invalid quill container/i.test(msg)) return null
        throw err
    }
}
