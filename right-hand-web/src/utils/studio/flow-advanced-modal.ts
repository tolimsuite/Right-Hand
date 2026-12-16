import type {CreateFlowStepModalKind} from '@/utils/create-flow-step-modal-intent'
import type {FlowStep} from '@/types'

export const FLOW_ADVANCED_MODAL_EVENT = 'flow-advanced-modal'

export type FlowAdvancedModalDetail =
    | {kind: CreateFlowStepModalKind; panelIndex: number}
    | {kind: 'scene-image'; assetType: 'scene' | 'character' | 'prop'; assetId: number}
    | {kind: 'project-gen-config'}
    | {kind: 'global-setting'}
    | {kind: 'story-script'}

export function requestFlowAdvancedModal(detail: FlowAdvancedModalDetail): void {
    if (typeof window === 'undefined') return
    window.dispatchEvent(
        new CustomEvent<FlowAdvancedModalDetail>(FLOW_ADVANCED_MODAL_EVENT, {
            detail
        })
    )
}

export function requestFlowStepPage(step: FlowStep): void {
    if (typeof window === 'undefined') return
    window.dispatchEvent(new CustomEvent('flow-open-step-page', {detail: {step}}))
}
