export type CreateFlowStepClickAction = 'stay' | 'navigate' | 'advance'

export interface CreateFlowStepClickState {
    targetIndex: number
    currentRouteIndex: number
    unlockedStepIndex: number
}

export function resolveCreateFlowStepClickAction({
                                                     targetIndex,
                                                     currentRouteIndex,
                                                     unlockedStepIndex
                                                 }: CreateFlowStepClickState): CreateFlowStepClickAction {
    if (targetIndex < 0 || targetIndex === currentRouteIndex) return 'stay'
    const directNavigationLimit = Math.max(currentRouteIndex, unlockedStepIndex)
    return targetIndex <= directNavigationLimit ? 'navigate' : 'advance'
}

export function isCreateFlowStepPillDisabled(
    state: CreateFlowStepClickState & {
        stepStatusLoading: boolean
        stepSubmitting: boolean
    }
): boolean {
    if (state.stepSubmitting) return true
    if (!state.stepStatusLoading) return false
    return !(
        state.targetIndex < state.currentRouteIndex &&
        resolveCreateFlowStepClickAction(state) === 'navigate'
    )
}
