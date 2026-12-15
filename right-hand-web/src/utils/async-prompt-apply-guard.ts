export interface AsyncPromptApplyTicket {
    scopeKey: string
    operationRevision: number
    editRevision: number
}

export interface AsyncPromptApplyGuard {
    begin: (scopeKey: string) => AsyncPromptApplyTicket
    markEdited: () => void
    invalidate: () => void
    isCurrent: (ticket: AsyncPromptApplyTicket, currentScopeKey: string) => boolean
}

export function createAsyncPromptApplyGuard(): AsyncPromptApplyGuard {
    let operationRevision = 0
    let editRevision = 0

    return {
        begin(scopeKey) {
            operationRevision += 1
            return {scopeKey, operationRevision, editRevision}
        },
        markEdited() {
            editRevision += 1
        },
        invalidate() {
            operationRevision += 1
        },
        isCurrent(ticket, currentScopeKey) {
            return (
                ticket.scopeKey === currentScopeKey &&
                ticket.operationRevision === operationRevision &&
                ticket.editRevision === editRevision
            )
        }
    }
}
