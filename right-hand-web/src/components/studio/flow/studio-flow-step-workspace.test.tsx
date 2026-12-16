import {act, createElement, type ReactElement} from 'react'
import {createRoot} from 'react-dom/client'
import {afterEach, describe, expect, it} from 'vitest'
import type {CanvasNode, FlowBinding, FlowStep} from '@/types'
import {useUiStore} from '@/stores/canvas/ui'
import {createNode} from '@/utils/studio/graph'
import {selectStudioFlowStepNodes, StudioFlowStepWorkspace} from './studio-flow-step-workspace'

;(globalThis as {IS_REACT_ACT_ENVIRONMENT?: boolean}).IS_REACT_ACT_ENVIRONMENT = true

function flowNode(id: string, step: FlowStep, role: FlowBinding['role']): CanvasNode {
    const node = createNode('text', {x: 0, y: 0}, {title: id})
    return {
        ...node,
        id,
        data: {
            ...node.data,
            flowBinding: {
                role,
                step,
                entityType: 'project',
                projectId: 1,
                episodeId: 0,
                bindingKey: `binding:${id}`
            }
        }
    }
}

async function renderWorkspace(element: ReactElement) {
    const container = document.createElement('div')
    document.body.appendChild(container)
    const root = createRoot(container)
    await act(async () => {
        root.render(element)
    })
    return {
        container,
        async cleanup() {
            await act(async () => {
                root.unmount()
            })
            container.remove()
        }
    }
}

describe('studio flow step workspace', () => {
    const originalNodes = useUiStore.getState().nodes
    const originalSelectedNodeIds = useUiStore.getState().selectedNodeIds

    afterEach(() => {
        useUiStore.setState({nodes: originalNodes, selectedNodeIds: originalSelectedNodeIds})
    })

    it('keeps only nodes bound to the step and puts the step node first', () => {
        const unbound = createNode('text', {x: 0, y: 0}, {title: 'no-binding'})
        const nodes = [
            flowNode('item-b', 'story-script', 'item'),
            flowNode('other-step', 'storyboard-script', 'item'),
            flowNode('step-node', 'story-script', 'step'),
            flowNode('item-a', 'story-script', 'item'),
            unbound
        ]

        expect(selectStudioFlowStepNodes(nodes, 'story-script').map((node) => node.id)).toEqual([
            'step-node',
            'item-b',
            'item-a'
        ])
        expect(nodes.map((node) => node.id)).toEqual(['item-b', 'other-step', 'step-node', 'item-a', unbound.id])
        expect(selectStudioFlowStepNodes(nodes, 'preview')).toEqual([])
    })

    it('renders summary cards for only the nodes bound to the active step', async () => {
        useUiStore.setState({
            nodes: [
                flowNode('item-b', 'story-script', 'item'),
                flowNode('other-step', 'storyboard-script', 'item'),
                flowNode('step-node', 'story-script', 'step')
            ]
        })
        const view = await renderWorkspace(createElement(StudioFlowStepWorkspace, {step: 'story-script'}))
        try {
            const html = view.container.innerHTML

            expect(html).toContain('aria-label="当前步骤的流程节点"')
            expect(html).toContain('共 2 个流程节点')
            expect(view.container.querySelectorAll('.studio-flow-editor__step-node')).toHaveLength(2)
            expect(html).not.toContain('data-flow-node-id="other-step"')
            expect(html.indexOf('data-flow-node-id="step-node"')).toBeLessThan(
                html.indexOf('data-flow-node-id="item-b"')
            )
            expect(view.container.textContent).toContain('step-node')
            expect(view.container.textContent).toContain('item-b')
            expect(view.container.querySelector('[data-flow-node-id="item-b"]')?.getAttribute('data-node-status')).toBe(
                'empty'
            )
        } finally {
            await view.cleanup()
        }
    })

    it('selects the node and requests canvas focus from its summary card', async () => {
        useUiStore.setState({
            nodes: [flowNode('item-b', 'story-script', 'item')],
            selectedNodeIds: []
        })
        const focusEvents: unknown[] = []
        const onFocusNode = (event: Event) => {
            focusEvents.push((event as CustomEvent).detail)
        }
        window.addEventListener('canvas:focus-node', onFocusNode)
        const view = await renderWorkspace(createElement(StudioFlowStepWorkspace, {step: 'story-script'}))
        try {
            const button = view.container.querySelector('[data-focus-flow-node="item-b"]')
            if (!(button instanceof HTMLButtonElement)) throw new Error('Missing focus button for bound node')
            await act(async () => {
                button.click()
            })

            expect(useUiStore.getState().selectedNodeIds).toContain('item-b')
            expect(focusEvents).toEqual([{nodeId: 'item-b', purpose: 'tool'}])
        } finally {
            window.removeEventListener('canvas:focus-node', onFocusNode)
            await view.cleanup()
        }
    })

    it('shows the empty state when no flow node belongs to the step', async () => {
        useUiStore.setState({nodes: [flowNode('other-step', 'preview', 'item')]})
        const view = await renderWorkspace(createElement(StudioFlowStepWorkspace, {step: 'story-script'}))
        try {
            expect(view.container.textContent).toContain('当前步骤还没有流程节点')
            expect(view.container.querySelector('.studio-flow-editor__step-node')).toBeNull()
        } finally {
            await view.cleanup()
        }
    })
})
