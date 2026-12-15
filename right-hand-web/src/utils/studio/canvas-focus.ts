import type {FitBounds, Rect, SetCenter} from '@xyflow/react'
import type {CanvasNode, Group} from '@/types'
import {nodeDimensions} from '@/utils/studio/node-lod'

export const NODE_FOCUS_OPTIONS = {
    padding: 0.18,
    duration: 320
} as const

export function resolveNodeFocusBounds(
    node: CanvasNode,
    groups: Group[]
): Rect {
    const parent = node.parentId
        ? groups.find((group) => group.id === node.parentId)
        : undefined
    const dimensions = nodeDimensions(node)
    return {
        x: node.position.x + (parent?.position.x ?? 0),
        y: node.position.y + (parent?.position.y ?? 0),
        width: dimensions.width,
        height: dimensions.height
    }
}

export const TOOL_VIEWPORT_ZOOM = 1

export function centerNodeForTool(setCenter: SetCenter, node: CanvasNode, groups: Group[]) {
    const bounds = resolveNodeFocusBounds(node, groups)
    const duration = window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 0 : NODE_FOCUS_OPTIONS.duration
    return setCenter(bounds.x + bounds.width / 2, bounds.y + bounds.height / 2, {zoom: TOOL_VIEWPORT_ZOOM, duration})
}

export function requestNodeToolFocus(nodeId: string) {
    window.dispatchEvent(new CustomEvent('canvas:focus-node', {detail: {nodeId, purpose: 'tool'}}))
}

export function canvasWorldNodes(nodes: CanvasNode[], groups: Group[]) {
    if (!groups.length) return nodes
    const positions = new Map(groups.map(group => [group.id, group.position]))
    return nodes.map(node => {
        const parent = node.parentId ? positions.get(node.parentId) : undefined
        if (!parent) return node
        return {...node, parentId: undefined, position: {x: node.position.x + parent.x, y: node.position.y + parent.y}}
    })
}

export function findNodeAtCanvasPosition(
    nodes: CanvasNode[],
    groups: Group[],
    position: { x: number; y: number }
): CanvasNode | undefined {
    for (let index = nodes.length - 1; index >= 0; index -= 1) {
        const node = nodes[index]
        const bounds = resolveNodeFocusBounds(node, groups)
        if (
            position.x >= bounds.x
            && position.x <= bounds.x + bounds.width
            && position.y >= bounds.y
            && position.y <= bounds.y + bounds.height
        ) return node
    }
}

export function focusCanvasNodeInViewport(
    fitBounds: FitBounds,
    node: CanvasNode,
    groups: Group[]
): Promise<boolean> {
    return fitBounds(
        resolveNodeFocusBounds(node, groups),
        NODE_FOCUS_OPTIONS
    )
}
