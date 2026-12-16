export type ModalTabFollowRef = {
    tabKey: string
    taskId: number
}

export type ModalTabTerminalKind = 'terminal' | 'ongoing' | 'unknown'

export type ModalTabRestoreAction = 'settle' | 'reconnect' | 'retry-detail'

export type ModalTabActivationResult = 'completed' | 'superseded'

export type ModalTabSkeletonController = {
    start: () => void
    clear: () => void
}

export type ModalTaskOwnerRecord =
    | {
          editorScopeKey?: unknown
          taskId?: unknown
      }
    | null
    | undefined

export type ModalTaskOwnerCleanupDecision = {
    clearSession: boolean
    clearSnapshot: boolean
    canClearUi: boolean
}

function normTabKey(key: unknown): string {
    return String(key ?? '').trim()
}

function normTaskId(taskId: unknown): number | null {
    const n = Number(taskId)
    if (!Number.isFinite(n) || n <= 0) return null
    return Math.floor(n)
}

export function listModalTabFollowsToSuspend(input: {
    currentTabKey: string
    activeFollows: ModalTabFollowRef[]
}): number[] {
    const current = normTabKey(input.currentTabKey)
    const out: number[] = []
    const seen = new Set<number>()
    for (const f of input.activeFollows || []) {
        const tid = normTaskId(f?.taskId)
        if (tid == null || seen.has(tid)) continue
        const key = normTabKey(f?.tabKey)
        if (current && key === current) continue
        seen.add(tid)
        out.push(tid)
    }
    return out
}

export function shouldAllowModalTabSseConnect(input: {currentTabKey: string; targetTabKey: string}): boolean {
    const current = normTabKey(input.currentTabKey)
    const target = normTabKey(input.targetTabKey)
    if (!current || !target) return false
    return current === target
}

export function decideModalTabRestoreAction(input: {terminalKind: ModalTabTerminalKind}): ModalTabRestoreAction {
    if (input.terminalKind === 'terminal') return 'settle'
    if (input.terminalKind === 'ongoing') return 'reconnect'
    return 'retry-detail'
}

export function decideModalTaskOwnerCleanup(input: {
    expectedEditorScopeKey: string
    expectedTaskId?: number | null
    currentSession?: ModalTaskOwnerRecord
    currentSnapshot?: ModalTaskOwnerRecord
}): ModalTaskOwnerCleanupDecision {
    const expectedScope = normTabKey(input.expectedEditorScopeKey)
    const expectedTaskId = normTaskId(input.expectedTaskId)

    const classify = (record: ModalTaskOwnerRecord) => {
        if (!record || normTabKey(record.editorScopeKey) !== expectedScope) {
            return {owned: false, conflicting: false}
        }
        const owned = expectedTaskId != null && normTaskId(record.taskId) === expectedTaskId
        return {owned, conflicting: !owned}
    }

    if (!expectedScope) {
        return {clearSession: false, clearSnapshot: false, canClearUi: false}
    }

    const session = classify(input.currentSession)
    const snapshot = classify(input.currentSnapshot)
    return {
        clearSession: session.owned,
        clearSnapshot: snapshot.owned,
        canClearUi: !session.conflicting && !snapshot.conflicting
    }
}

export async function runModalTabActivation(input: {
    ensureLoadingState: () => void | Promise<void>
    refreshImages: () => void | Promise<void>
    primeLoadingUi: () => void
    restoreTask: () => void | Promise<void>
    isCurrent: () => boolean
}): Promise<ModalTabActivationResult> {
    await input.ensureLoadingState()
    if (!input.isCurrent()) return 'superseded'

    await input.refreshImages()
    if (!input.isCurrent()) return 'superseded'

    input.primeLoadingUi()
    if (!input.isCurrent()) return 'superseded'

    await input.restoreTask()
    return input.isCurrent() ? 'completed' : 'superseded'
}

export function createModalTabSkeletonController(
    setLoading: (loading: boolean) => void,
    delayMs: number
): ModalTabSkeletonController {
    let generation = 0
    return {
        start: () => {
            const owner = ++generation
            setLoading(true)
            setTimeout(() => {
                if (owner === generation) setLoading(false)
            }, delayMs)
        },
        clear: () => {
            generation++
            setLoading(false)
        }
    }
}

export function createModalActivationTaskDetailLoader<T>(
    load: (taskId: number) => Promise<T>
): (taskId: number) => Promise<T> {
    const loadedByTaskId = new Map<number, Promise<T>>()
    return (taskId) => {
        const id = Number(taskId)
        const existing = loadedByTaskId.get(id)
        if (existing) return existing
        const pending = load(id).catch((error) => {
            if (loadedByTaskId.get(id) === pending) loadedByTaskId.delete(id)
            throw error
        })
        loadedByTaskId.set(id, pending)
        return pending
    }
}
