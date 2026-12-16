import type {StudioNodeEmptyNextStep} from './node-empty-next-steps'
import {useUiStore} from '@/stores/canvas/ui'
import {requestTextEditorFocus} from '@/utils/studio/text-editor-events'

export function runNodeEmptyNextStep(input: {
    nodeId: string
    step: StudioNodeEmptyNextStep
    requestImageUpload: () => void
}): void {
    const store = useUiStore.getState()
    if (store.canvasMode !== 'free') return

    if (input.step.action.type === 'upload-then-link-img2img') {
        input.requestImageUpload()
        return
    }

    if (input.step.action.type === 'apply-preset') {
        store.applyEmptyPreset(input.nodeId, input.step.action.presetId)
        return
    }

    store.updateNodeData(
        input.nodeId,
        {
            emptyNextStepConsumed: true,
            ...(input.step.action.type === 'enter-text-rich-edit' ? {textEditingEnabled: true} : {})
        },
        true
    )
    store.selectNodes([input.nodeId])

    if (input.step.action.type === 'enter-text-rich-edit') {
        window.requestAnimationFrame(() => requestTextEditorFocus(input.nodeId))
        return
    }

    window.requestAnimationFrame(() => {
        window.dispatchEvent(new CustomEvent('canvas:open-storyboard-editor', {detail: {nodeId: input.nodeId}}))
    })
}
