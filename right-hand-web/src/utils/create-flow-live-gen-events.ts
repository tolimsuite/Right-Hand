export const CREATE_FLOW_SCOPE_CHANGED_EVENT = 'create-flow-scope-changed'

export type CreateFlowScopeChangedDetail = {
    reason: 'scope-or-route' | 'panel-return' | 'manual'
}

export function dispatchCreateFlowScopeChanged(detail: CreateFlowScopeChangedDetail): void {
    if (typeof window === 'undefined') return
    window.dispatchEvent(new CustomEvent(CREATE_FLOW_SCOPE_CHANGED_EVENT, {detail}))
}
