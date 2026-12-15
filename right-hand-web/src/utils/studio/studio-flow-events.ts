import type { StudioFlowStep } from '@/types/studio'
import { selectStudioFlowStepNode } from '@/utils/studio/studio-flow-node-selection'
import { requestStudioFlowAdvancedModal } from '@/utils/studio/studio-flow-advanced-modal'

export const STUDIO_FLOW_OPEN_EDITOR_EVENT = 'studio-flow-open-editor'

export interface StudioFlowOpenEditorDetail {
  step: StudioFlowStep
  remount?: boolean
}

export function nextStudioFlowEditorMountRevision(current: number, remount?: boolean): number {
  return remount ? current + 1 : current
}

export function requestStudioFlowEditor(step: StudioFlowStep, options?: { remount?: boolean }): void {
  if (typeof window === 'undefined') return
  if (step === 'global-setting') {
    requestStudioFlowAdvancedModal({ kind: 'global-setting' })
    return
  }
  selectStudioFlowStepNode(step)
  window.dispatchEvent(new CustomEvent<StudioFlowOpenEditorDetail>(STUDIO_FLOW_OPEN_EDITOR_EVENT, {
    detail: { step, remount: options?.remount }
  }))
}
