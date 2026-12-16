import {Position} from '@xyflow/react'
import type {CanvasNode, FlowNode, Group, GroupNode, NodeData} from '@/types'
import {nodeDimensions, type NodeLod} from '@/utils/studio/node-lod'

const renderLodDataCache = new WeakMap<NodeData, Map<NodeLod, NodeData>>()
const autoSizeStyleCache = new WeakMap<NonNullable<CanvasNode['style']>, NonNullable<CanvasNode['style']>>()

function autoSizeNodeStyle(style: CanvasNode['style']): CanvasNode['style'] {
    if (!style || (!('width' in style) && !('height' in style))) return style
    const cached = autoSizeStyleCache.get(style)
    if (cached) return cached
    const next = {...style}
    delete next.width
    delete next.height
    autoSizeStyleCache.set(style, next)
    return next
}

export function withNodeRenderLod(data: NodeData, renderLod: NodeLod): NodeData {
    if (data.renderLod === renderLod) return data
    let byLod = renderLodDataCache.get(data)
    if (!byLod) {
        byLod = new Map()
        renderLodDataCache.set(data, byLod)
    }
    const cached = byLod.get(renderLod)
    if (cached) return cached
    const next = {...data, renderLod}
    byLod.set(renderLod, next)
    return next
}

function nodeClassName(node: CanvasNode, highlightRefNodeId?: string): string {
    return [node.className, node.id === highlightRefNodeId ? 'node--ref-highlight' : ''].filter(Boolean).join(' ')
}

function canReuseBusinessNode(
    previous: CanvasNode | undefined,
    node: CanvasNode,
    data: NodeData,
    className: string,
    group: Group | undefined,
    style: CanvasNode['style']
): previous is CanvasNode {
    if (!previous) return false
    if (previous.data !== data) return false
    if (previous.selected !== node.selected) return false
    if ((previous.className ?? '') !== className) return false
    if (previous.measured?.width !== node.measured?.width || previous.measured?.height !== node.measured?.height)
        return false
    if (previous.width !== undefined || previous.height !== undefined) return false
    if (
        previous.hidden !== node.hidden ||
        previous.draggable !== node.draggable ||
        previous.selectable !== node.selectable
    )
        return false
    if (previous.connectable !== node.connectable || previous.style !== style) return false
    if (group) {
        if (previous.parentId !== group.id) return false
        const expectedX = node.position.x - group.position.x
        const expectedY = node.position.y - group.position.y
        return previous.position.x === expectedX && previous.position.y === expectedY
    }
    if (previous.parentId) return false
    return previous.position === node.position
}

function canReuseGroupNode(previous: GroupNode | undefined, group: Group, selected: boolean): previous is GroupNode {
    if (!previous || previous.type !== 'group') return false
    if (previous.selected !== selected) return false
    if (previous.position !== group.position) return false
    if (previous.width !== group.width || previous.height !== group.height) return false
    if (previous.style?.width !== group.width || previous.style?.height !== group.height) return false
    const prevData = previous.data
    return (
        prevData.title === group.title &&
        prevData.childIds === group.childIds &&
        (prevData.colorTag ?? null) === (group.colorTag ?? null) &&
        (prevData.layoutMode ?? 'auto') === (group.layoutMode ?? 'auto')
    )
}

export function prepareFlowNodes(
    nodes: CanvasNode[],
    groups: Group[],
    nodeFilter: 'all' | 'rerun',
    renderLod: NodeLod,
    highlightRefNodeId?: string,
    previous: FlowNode[] = [],
    selectedNodeIds: string[] = [],
    seedViewportGeometry = false
): FlowNode[] {
    const filtered =
        nodeFilter === 'rerun'
            ? nodes.filter((node) => node.data.status === 'failed' || node.data.status === 'empty')
            : nodes
    const visibleIds = new Set(filtered.map((node) => node.id))
    const selectedIds = new Set(selectedNodeIds)
    const visibleGroups = groups.filter((group) => group.childIds.some((id) => visibleIds.has(id)))
    const groupById = new Map(visibleGroups.map((group) => [group.id, group]))

    const previousBusiness = new Map<string, CanvasNode>()
    const previousGroups = new Map<string, GroupNode>()
    for (const item of previous) {
        if (item.type === 'group') previousGroups.set(item.id, item as GroupNode)
        else if (item.type === 'node') previousBusiness.set(item.id, item as CanvasNode)
    }

    const groupNodes = visibleGroups.map((group): FlowNode => {
        const selected = group.childIds.length >= 2 && group.childIds.every((id) => selectedIds.has(id))
        const prev = previousGroups.get(group.id)
        if (prev && canReuseGroupNode(prev, group, selected)) return prev
        return {
            id: group.id,
            type: 'group',
            position: group.position,
            ...(seedViewportGeometry ? {handles: []} : {}),
            width: group.width,
            height: group.height,
            data: {
                title: group.title,
                childIds: group.childIds,
                colorTag: group.colorTag ?? null,
                layoutMode: group.layoutMode ?? 'auto'
            },
            style: {width: group.width, height: group.height},
            zIndex: 0,
            selectable: true,
            draggable: true,
            selected
        } satisfies GroupNode
    })

    const businessNodes: FlowNode[] = filtered.map((node) => {
        const group = node.data.groupId ? groupById.get(node.data.groupId) : undefined
        const data = withNodeRenderLod(node.data, renderLod)
        const className = nodeClassName(node, highlightRefNodeId)
        const style = autoSizeNodeStyle(node.style)
        const prev = previousBusiness.get(node.id)
        if (canReuseBusinessNode(prev, node, data, className, group, style)) return prev

        const geometry = seedViewportGeometry ? initialViewportGeometry(node) : undefined
        if (!group) {
            return {
                ...node,
                ...geometry,
                width: undefined,
                height: undefined,
                style,
                className,
                data
            }
        }
        return {
            ...node,
            ...geometry,
            width: undefined,
            height: undefined,
            style,
            className,
            data,
            parentId: group.id,
            extent: 'parent' as const,
            expandParent: false,
            position: {
                x: node.position.x - group.position.x,
                y: node.position.y - group.position.y
            }
        }
    })

    return [...groupNodes, ...businessNodes]
}

function initialViewportGeometry(node: CanvasNode): Partial<CanvasNode> {
    const {width, height} = nodeDimensions(node)
    const y = (height - 1) / 2
    return {
        initialWidth: width,
        initialHeight: height,
        handles: [
            {id: 'target-hit', x: -0.5, y, type: 'target', position: Position.Left},
            {id: 'target-left', x: -10.5, y, type: 'target', position: Position.Left},
            {x: width - 0.5, y, type: 'source', position: Position.Right}
        ]
    }
}

export function createFlowNodeProjector(seedViewportGeometry = false) {
    let previous: FlowNode[] = []
    let visibleNodeIds = new Set<string>()
    return (
        nodes: CanvasNode[],
        groups: Group[],
        nodeFilter: 'all' | 'rerun',
        renderLod: NodeLod,
        highlightRefNodeId?: string,
        selectedNodeIds: string[] = []
    ): {nodes: FlowNode[]; visibleNodeIds: ReadonlySet<string>} => {
        previous = prepareFlowNodes(
            nodes,
            groups,
            nodeFilter,
            renderLod,
            highlightRefNodeId,
            previous,
            selectedNodeIds,
            seedViewportGeometry
        )
        const ids = previous.filter((node) => node.type === 'node').map((node) => node.id)
        if (ids.length !== visibleNodeIds.size || ids.some((id) => !visibleNodeIds.has(id))) {
            visibleNodeIds = new Set(ids)
        }
        return {nodes: previous, visibleNodeIds}
    }
}
