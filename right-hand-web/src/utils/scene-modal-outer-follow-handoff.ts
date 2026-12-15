export type ModalDeferredDecisionKind = 'superseded' | 'restore' | 'stop'

export function shouldRelinquishModalFollowOnDeferred(input: {
    modalOpen: boolean
    decisionKind: ModalDeferredDecisionKind
}): boolean {
    if (input.decisionKind !== 'superseded') return false
    return !!input.modalOpen
}

export function shouldOuterStartStep3TaskFollow(input: {
    taskId: number
    modalFollowSlotLive: boolean
    pageStreamAlreadyOpen: boolean
}): boolean {
    const tid = Number(input.taskId)
    if (!Number.isFinite(tid) || tid <= 0) return false
    if (input.modalFollowSlotLive) return false
    if (input.pageStreamAlreadyOpen) return false
    return true
}
