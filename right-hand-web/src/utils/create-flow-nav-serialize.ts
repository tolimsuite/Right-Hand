export function isCreateFlowNavPath(fullPath: string): boolean {
    const path = (fullPath.split('?')[0].split('#')[0] || '/').replace(/\/$/, '') || '/'
    return path === '/create' || path.startsWith('/create/')
}

export function shouldDeferCreateFlowNavigation(options: {
    toPath: string
    fromPath: string
    toFullPath: string
    fromFullPath: string
    busy: boolean
}): boolean {
    if (!options.busy) return false
    if (!isCreateFlowNavPath(options.toPath) || !isCreateFlowNavPath(options.fromPath)) return false
    if (options.toFullPath === options.fromFullPath) return false
    return true
}

export function createFlowPageKey(route: {
    path: string
    fullPath: string
    query?: Record<string, unknown>
}): string {
    if (!isCreateFlowNavPath(route.path)) return route.fullPath
    const q = route.query ?? {}
    const projectId = String(q.projectId ?? q.id ?? q.workId ?? '')
    const episodeId = String(q.episodeId ?? '')
    return `${route.path}__p=${projectId}__e=${episodeId}`
}

export function shouldSkipCreateFlowSyncRoute(options: {
    currentPath: string
    targetPath: string
}): boolean {
    return options.currentPath === options.targetPath
}

export function isCreateFlowTransitionCrashError(error: unknown): boolean {
    if (error == null) return false
    const message =
        typeof error === 'string'
            ? error
            : error instanceof Error
                ? error.message
                : typeof error === 'object' &&
                error &&
                'message' in error &&
                typeof (error as { message: unknown }).message === 'string'
                    ? (error as { message: string }).message
                    : String(error)
    if (!message.includes('Cannot read properties of null')) return false
    return (
        message.includes("'type'") ||
        message.includes("'nextSibling'") ||
        message.includes("'exposed'") ||
        message.includes("'parentNode'")
    )
}

export const CREATE_FLOW_NAV_GATE_TIMEOUT_MS = 2200

type GateWaiter = () => void

let gateActive = false
let gateQueue: GateWaiter[] = []
let gateTimer: ReturnType<typeof setTimeout> | null = null

function clearGateTimer() {
    if (!gateTimer) return
    clearTimeout(gateTimer)
    gateTimer = null
}

function armGateTimer() {
    clearGateTimer()
    gateTimer = setTimeout(() => {
        endCreateFlowNavTransition()
    }, CREATE_FLOW_NAV_GATE_TIMEOUT_MS)
}

export function isCreateFlowNavGateBusy(): boolean {
    return gateActive || gateQueue.length > 0
}

export function beginCreateFlowNavTransition(): Promise<void> {
    return new Promise((resolve) => {
        if (!gateActive) {
            gateActive = true
            armGateTimer()
            resolve()
            return
        }
        gateQueue.push(resolve)
    })
}

export function endCreateFlowNavTransition(): void {
    clearGateTimer()
    const next = gateQueue.shift()
    if (next) {
        armGateTimer()
        next()
        return
    }
    gateActive = false
}

export function flushCreateFlowNavGate(): void {
    clearGateTimer()
    gateActive = false
    const waiters = gateQueue
    gateQueue = []
    for (const waiter of waiters) waiter()
}

export function resetCreateFlowNavGateForTest(): void {
    flushCreateFlowNavGate()
}
