import type {CanvasNode, FlowStep} from '@/types'
import {useUiStore} from '@/stores/canvas/ui'
import {isFlowCanvasVisibleNode} from './flow-canvas-projection'

export function findFlowStepNode(
    step: FlowStep,
    nodes: CanvasNode[]
): CanvasNode | undefined {
    const visibleItem = nodes.find((node) =>
        node.data.flowBinding?.role === 'item' &&
        node.data.flowBinding.step === step &&
        isFlowCanvasVisibleNode(node)
    )
    if (visibleItem) return visibleItem
    const item = nodes.find((node) =>
        node.data.flowBinding?.role === 'item' && node.data.flowBinding.step === step
    )
    if (item) return item
    return nodes.find((node) =>
        node.data.flowBinding?.role === 'step' && node.data.flowBinding.step === step
    )
}

export function findFlowNodeByBindingKey(
    bindingKey: string,
    nodes: CanvasNode[]
): CanvasNode | undefined {
    return nodes.find((node) => node.data.flowBinding?.bindingKey === bindingKey)
}

export function selectFlowStepNode(step: FlowStep): boolean {
    const node = findFlowStepNode(step, useUiStore.getState().nodes)
    if (!node) return false
    useUiStore.getState().selectNodes([node.id])
    return true
}

export function selectFlowNodeByBindingKey(bindingKey: string): boolean {
    const node = findFlowNodeByBindingKey(bindingKey, useUiStore.getState().nodes)
    if (!node) return false
    useUiStore.getState().selectNodes([node.id])
    return true
}
