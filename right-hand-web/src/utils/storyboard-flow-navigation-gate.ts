import type {CreationStep, StoryboardPanel} from '@/types/creation'
import {getPersistedStoryboardScriptPanels} from '@/utils/storyboard-panel-map'

export const STORYBOARD_SCRIPT_ADVANCE_BLOCKED_TOOLTIP_KEY =
    'components.supporting.utils.storyboard.flow.navigation.gate.advance_blocked_tooltip'

const STORYBOARD_SCRIPT_STEP_INDEX = 3

export type StoryboardFlowStepVisualStatus = 'completed' | 'pending' | 'disabled' | 'active'

export function hasPersistedStoryboardScriptContent(panels: StoryboardPanel[]): boolean {
    return getPersistedStoryboardScriptPanels(panels).length > 0
}

export function isStoryboardScriptAdvanceBlocked(payload: {
    currentStep: CreationStep
    storyboardListSyncReady: boolean
    panels: StoryboardPanel[]
}): boolean {
    if (payload.currentStep !== 'storyboard-script') return false
    return isStoryboardFlowSuccessorLocked(payload)
}

export function isStoryboardFlowSuccessorLocked(payload: {
    storyboardListSyncReady: boolean
    panels: StoryboardPanel[]
}): boolean {
    if (!payload.storyboardListSyncReady) return true
    return !hasPersistedStoryboardScriptContent(payload.panels)
}

export function isStoryboardFlowSuccessorStep(index: number): boolean {
    return index > STORYBOARD_SCRIPT_STEP_INDEX
}

export function applyStoryboardFlowStepStatusGate(
    statuses: StoryboardFlowStepVisualStatus[],
    blocked: boolean
): StoryboardFlowStepVisualStatus[] {
    if (!blocked) return statuses
    return statuses.map((status, index) =>
        isStoryboardFlowSuccessorStep(index) ? 'disabled' : status
    )
}
