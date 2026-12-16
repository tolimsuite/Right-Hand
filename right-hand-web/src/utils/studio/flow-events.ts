import type {FlowStep} from '@/types'
import {selectFlowStepNode} from '@/utils/studio/flow-node-selection'
import {requestFlowAdvancedModal} from '@/utils/studio/flow-advanced-modal'

export const FLOW_OPEN_EDITOR_EVENT = 'flow-open-editor'

export interface FlowOpenEditorDetail {
    step: FlowStep
    remount?: boolean
}

export function nextFlowEditorMountRevision(current: number, remount?: boolean): number {
    return remount ? current + 1 : current
}

export function requestFlowEditor(step: FlowStep, options?: {remount?: boolean}): void {
    if (typeof window === 'undefined') return
    if (step === 'global-setting') {
        requestFlowAdvancedModal({kind: 'global-setting'})
        return
    }
    selectFlowStepNode(step)
    window.dispatchEvent(
        new CustomEvent<FlowOpenEditorDetail>(FLOW_OPEN_EDITOR_EVENT, {
            detail: {step, remount: options?.remount}
        })
    )
}
