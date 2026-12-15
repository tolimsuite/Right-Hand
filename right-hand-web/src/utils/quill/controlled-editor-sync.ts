const DEFAULT_MAX_PENDING_ECHOES = 32

export interface ControlledEditorEchoTracker {
    record: (value: string) => void
    consume: (value: string) => boolean
    clear: () => void
}

export interface ControlledEditorValueCoordinator {
    recordLocal: (value: string) => number
    receive: (
        value: string,
        isComposing: boolean
    ) => {
        decision: ControlledEditorValueDecision
        value?: string
        localRevision?: number
    }
    clearLocalEchoes: (throughRevision?: number) => void
}

export interface MutableBooleanRef {
    current: boolean
}

export interface EditorSelectionRange {
    index: number
    length: number
}

export type ControlledEditorValueDecision =
    | 'local-echo'
    | 'stale-local-echo'
    | 'defer'
    | 'apply'
export type EditorChangeSource = 'api' | 'silent' | 'user'

export interface PromptEmbedInsertionPlan {
    replaceIndex: number
    replaceLength: number
    leadingSpace: boolean
    embedIndex: number
    caretIndex: number
}

export function createControlledEditorEchoTracker(
    maxPendingEchoes = DEFAULT_MAX_PENDING_ECHOES
): ControlledEditorEchoTracker {
    const pending: string[] = []
    const limit = Math.max(1, maxPendingEchoes)

    return {
        record(value) {
            if (pending[pending.length - 1] !== value) pending.push(value)
            if (pending.length > limit) pending.splice(0, pending.length - limit)
        },
        consume(value) {
            const index = pending.indexOf(value)
            if (index < 0) return false
            pending.splice(0, index + 1)
            return true
        },
        clear() {
            pending.length = 0
        }
    }
}

export function createControlledEditorValueCoordinator(): ControlledEditorValueCoordinator {
    const pendingEchoes: Array<{ value: string; revision: number }> = []
    let localRevision = 0
    let deferredValue: { value: string; observedAtRevision: number } | null = null

    return {
        recordLocal(value) {
            localRevision += 1
            if (pendingEchoes[pendingEchoes.length - 1]?.value === value) {
                pendingEchoes[pendingEchoes.length - 1] = {value, revision: localRevision}
            } else {
                pendingEchoes.push({value, revision: localRevision})
            }
            if (pendingEchoes.length > DEFAULT_MAX_PENDING_ECHOES) {
                pendingEchoes.splice(0, pendingEchoes.length - DEFAULT_MAX_PENDING_ECHOES)
            }
            return localRevision
        },
        receive(value, isComposing) {
            const echoIndex = pendingEchoes.findIndex((echo) => echo.value === value)
            if (echoIndex >= 0) {
                const matched = pendingEchoes[echoIndex]
                pendingEchoes.splice(0, echoIndex + 1)
                if (pendingEchoes.length > 0) {
                    return {
                        decision: 'stale-local-echo' as const,
                        value,
                        localRevision: matched.revision
                    }
                }
                deferredValue = null
                return {decision: 'local-echo' as const, value, localRevision: matched.revision}
            }
            if (isComposing) {
                deferredValue = {value, observedAtRevision: localRevision}
                return {decision: 'defer' as const, localRevision}
            }
            const valueToApply = deferredValue?.value ?? value
            const observedAtRevision = deferredValue?.observedAtRevision ?? localRevision
            deferredValue = null
            return {
                decision: 'apply' as const,
                value: valueToApply,
                localRevision: observedAtRevision
            }
        },
        clearLocalEchoes(throughRevision) {
            if (throughRevision == null) {
                pendingEchoes.length = 0
                return
            }
            const firstNewerIndex = pendingEchoes.findIndex(
                (echo) => echo.revision > throughRevision
            )
            if (firstNewerIndex < 0) pendingEchoes.length = 0
            else if (firstNewerIndex > 0) pendingEchoes.splice(0, firstNewerIndex)
        }
    }
}

export function shouldApplyControlledEditorValue(options: {
    decision: ControlledEditorValueDecision
    editorValue: string
    controlledValue: string
}): boolean {
    if (options.decision === 'defer' || options.decision === 'stale-local-echo') return false
    return options.editorValue !== options.controlledValue
}

export function commitControlledEditorMutation<T>(
    guard: MutableBooleanRef,
    mutate: () => T,
    emit: (result: T) => void
): T {
    guard.current = true
    let result: T
    try {
        result = mutate()
    } finally {
        guard.current = false
    }
    emit(result)
    return result
}

export function clampEditorSelection(
    range: EditorSelectionRange,
    maxIndex: number
): EditorSelectionRange {
    const safeMax = Math.max(0, maxIndex)
    const index = Math.min(Math.max(0, range.index), safeMax)
    const length = Math.min(Math.max(0, range.length), safeMax - index)
    return {index, length}
}

export function resolveEditorSelection(options: {
    liveRange: EditorSelectionRange | null | undefined
    savedRange: EditorSelectionRange | null | undefined
    hasFocus: boolean
    maxIndex: number
}): EditorSelectionRange {
    const {liveRange, savedRange, hasFocus, maxIndex} = options
    const candidate = hasFocus && liveRange ? liveRange : savedRange
    return clampEditorSelection(candidate ?? {index: maxIndex, length: 0}, maxIndex)
}

export function planPromptEmbedInsertion(options: {
    selection: EditorSelectionRange
    documentHasContent: boolean
    previousCharacter: string
}): PromptEmbedInsertionPlan {
    const {selection, documentHasContent, previousCharacter} = options
    const leadingSpace =
        documentHasContent && selection.index > 0 && !!previousCharacter && !/\s/.test(previousCharacter)
    const embedIndex = selection.index + (leadingSpace ? 1 : 0)
    return {
        replaceIndex: selection.index,
        replaceLength: selection.length,
        leadingSpace,
        embedIndex,
        caretIndex: embedIndex + 2
    }
}

export function shouldRememberEditorSelection(options: {
    range: EditorSelectionRange | null | undefined
    source: EditorChangeSource
    syncingInternally: boolean
}): options is {
    range: EditorSelectionRange
    source: 'user'
    syncingInternally: false
} {
    return (
        !options.syncingInternally &&
        options.source === 'user' &&
        options.range != null &&
        options.range.index >= 0
    )
}

export function mapCaretThroughReplace(
    caretIndex: number,
    replaceIndex: number,
    deleteLength: number,
    insertLength: number
): number {
    if (caretIndex <= replaceIndex) return caretIndex
    const replacedEnd = replaceIndex + Math.max(0, deleteLength)
    if (caretIndex <= replacedEnd) return replaceIndex + Math.max(0, insertLength)
    return caretIndex + Math.max(0, insertLength) - Math.max(0, deleteLength)
}

export function mapSelectionThroughReplace(
    range: EditorSelectionRange,
    replaceIndex: number,
    deleteLength: number,
    insertLength: number
): EditorSelectionRange {
    const start = mapCaretThroughReplace(range.index, replaceIndex, deleteLength, insertLength)
    const end = mapCaretThroughReplace(
        range.index + range.length,
        replaceIndex,
        deleteLength,
        insertLength
    )
    return {
        index: Math.min(start, end),
        length: Math.abs(end - start)
    }
}
