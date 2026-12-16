import type {CanvasNode, WorkspaceData, WorkspaceSnapshot} from '@/types'
import {DEFAULT_CONVERSATION} from './conversation'
import {reconcileGroupsForNodes} from './group'

export function isFlowWorkspaceScopeReady(
    state: {hydrated: boolean; scopeKey: string},
    expectedScopeKey: string
): boolean {
    return state.hydrated && state.scopeKey === expectedScopeKey
}

export function serializeFlowLayoutWorkspace(workspace: WorkspaceData): WorkspaceData {
    if (workspace.canvasMode !== 'flow') return workspace
    const nodes = workspace.nodes.map((node) =>
        node.data.flowBinding ? toFlowLayoutNode(node) : structuredClone(node)
    )
    const survivingCanvasNodeIds = new Set(nodes.filter((node) => !node.data.flowBinding).map((node) => node.id))
    return {
        ...workspace,
        nodes,
        edges: workspace.edges.filter((edge) => !edge.data?.flowManaged).map((edge) => structuredClone(edge)),
        tasks: [],
        messages: [],
        conversation: structuredClone(DEFAULT_CONVERSATION),
        savedAssets: (workspace.savedAssets ?? []).filter((asset) => survivingCanvasNodeIds.has(asset.sourceNodeId))
    }
}

export function mergeFlowBusinessForHistory(current: WorkspaceSnapshot, target: WorkspaceSnapshot): WorkspaceSnapshot {
    const targetLayoutByBinding = new Map(
        target.nodes.flatMap((node) =>
            node.data.flowBinding ? [[node.data.flowBinding.bindingKey, node] as const] : []
        )
    )
    const canvasOnly = target.nodes.filter((node) => !node.data.flowBinding)
    const boundNodes = current.nodes
        .filter((node) => node.data.flowBinding)
        .map((node) => {
            const layout = targetLayoutByBinding.get(node.data.flowBinding!.bindingKey)
            if (!layout) return structuredClone(node)
            return {
                ...structuredClone(node),
                position: structuredClone(layout.position),
                width: layout.width,
                height: layout.height,
                measured: layout.measured ? structuredClone(layout.measured) : undefined,
                hidden: layout.hidden,
                zIndex: layout.zIndex,
                selected: false
            }
        })
    const ungroupedNodes = [...structuredClone(canvasOnly), ...boundNodes]
    const targetGroupByChildId = new Map(
        target.groups.flatMap((group) => group.childIds.map((id) => [id, group.id] as const))
    )
    const nodesWithTargetMembership = ungroupedNodes.map((node) => ({
        ...node,
        data: {...node.data, groupId: targetGroupByChildId.get(node.id)}
    }))
    const reconciledGroups = reconcileGroupsForNodes(nodesWithTargetMembership, structuredClone(target.groups))
    const nodes = reconciledGroups.nodes
    const survivingIds = new Set(nodes.map((node) => node.id))
    const userEdges = target.edges.filter(
        (edge) => !edge.data?.flowManaged && survivingIds.has(edge.source) && survivingIds.has(edge.target)
    )
    const managedEdges = current.edges.filter(
        (edge) => edge.data?.flowManaged && survivingIds.has(edge.source) && survivingIds.has(edge.target)
    )
    return {
        nodes,
        edges: structuredClone([...userEdges, ...managedEdges]),
        zones: structuredClone(target.zones),
        groups: reconciledGroups.groups
    }
}

function toFlowLayoutNode(node: CanvasNode): CanvasNode {
    const binding = structuredClone(node.data.flowBinding!)
    return {
        ...structuredClone(node),
        selected: false,
        data: {
            kind: node.data.kind,
            title: '',
            status: 'empty',
            prompt: '',
            zoneId: node.data.zoneId,
            groupId: node.data.groupId,
            flowBinding: binding,
            flowLayoutOnly: true,
            createdAt: node.data.createdAt,
            updatedAt: node.data.updatedAt
        }
    }
}
