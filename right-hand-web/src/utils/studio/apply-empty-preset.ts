import {STUDIO_EMPTY_PRESETS} from './empty-presets'
import type {StudioEmptyPresetId} from './node-empty-next-steps'
import type {CanvasNode, NodeData, WorkspaceSnapshot} from '@/types'
import {appendComposerRefInstance} from '@/utils/studio/composer-refs'
import {createEdge, createNode} from '@/utils/studio/graph'
import {groupNodes, recalculateGroups} from '@/utils/studio/group'
import {nodeDimensions} from '@/utils/studio/node-lod'
import {placeNodeWithoutOverlap, toNodeRect} from '@/utils/studio/node-placement'
import {nodeToComposerRef, withVideoReference} from '@/utils/studio/reference-picker'

export type EmptyPresetRoleOverrides = Record<string, Partial<NodeData>>

export interface AppliedEmptyPreset {
    snapshot: WorkspaceSnapshot
    selectedNodeId: string
    childIds: string[]
}

function mergeNodePatch(data: NodeData, patch: Partial<NodeData>): NodeData {
    const now = new Date().toISOString()
    return {
        ...data,
        ...patch,
        generationOptions: patch.generationOptions
            ? {...data.generationOptions, ...patch.generationOptions}
            : data.generationOptions,
        emptyNextStepConsumed: true,
        updatedAt: now
    }
}

function detachAnchorFromExistingGroup(
    nodes: CanvasNode[],
    groups: WorkspaceSnapshot['groups'],
    anchorId: string
): Pick<WorkspaceSnapshot, 'nodes' | 'groups'> {
    const oldGroupId = nodes.find((node) => node.id === anchorId)?.data.groupId
    if (!oldGroupId) return {nodes, groups}

    const trimmed = groups
        .map((group) =>
            group.id === oldGroupId ? {...group, childIds: group.childIds.filter((id) => id !== anchorId)} : group
        )
        .filter((group) => group.childIds.length >= 2)
    const validIds = new Set(trimmed.map((group) => group.id))
    const detached = nodes.map((node) => {
        if (node.id === anchorId) return {...node, data: {...node.data, groupId: undefined}}
        if (node.data.groupId && !validIds.has(node.data.groupId)) {
            return {...node, data: {...node.data, groupId: undefined}}
        }
        return node
    })
    return {nodes: detached, groups: recalculateGroups(detached, trimmed)}
}

function addEdgeReference(nodes: CanvasNode[], sourceId: string, targetId: string): CanvasNode[] {
    const source = nodes.find((node) => node.id === sourceId)
    const target = nodes.find((node) => node.id === targetId)
    if (!source || !target) return nodes

    const base = nodeToComposerRef(source)
    const appended = appendComposerRefInstance(target.data.composerRefs, {
        kind: base.kind,
        nodeId: base.nodeId,
        title: base.title,
        mediaKind: base.mediaKind,
        previewUrl: base.previewUrl,
        sourceKey: base.sourceKey,
        channel: 'attachment'
    })
    const generationOptions =
        target.data.kind === 'video'
            ? withVideoReference(target.data.generationOptions ?? {}, appended.ref)
            : target.data.generationOptions
    return nodes.map((node) =>
        node.id === targetId
            ? {
                  ...node,
                  data: {
                      ...node.data,
                      composerRefs: appended.refs,
                      generationOptions,
                      updatedAt: new Date().toISOString()
                  }
              }
            : node
    )
}

export function applyEmptyPreset(input: {
    snapshot: WorkspaceSnapshot
    anchorNodeId: string
    presetId: StudioEmptyPresetId
    roleOverrides?: EmptyPresetRoleOverrides
}): AppliedEmptyPreset | null {
    const preset = STUDIO_EMPTY_PRESETS[input.presetId]
    const anchor = input.snapshot.nodes.find((node) => node.id === input.anchorNodeId)
    if (
        !anchor ||
        anchor.data.kind !== preset.anchorKind ||
        anchor.data.flowBinding ||
        anchor.data.emptyNextStepConsumed
    ) {
        return null
    }

    const detached = detachAnchorFromExistingGroup(input.snapshot.nodes, input.snapshot.groups, anchor.id)
    let nodes = detached.nodes.map((node) =>
        node.id === anchor.id ? {...node, data: mergeNodePatch(node.data, preset.anchorPatch ?? {})} : node
    )
    const roles = new Map<string, string>([[preset.anchorRole, anchor.id]])
    const occupied = nodes.map(toNodeRect)

    for (const definition of preset.nodes) {
        const desired = {
            x: anchor.position.x + definition.offset.x,
            y: anchor.position.y + definition.offset.y
        }
        const override = input.roleOverrides?.[definition.role] ?? {}
        const draft = createNode(definition.kind, desired, {
            ...definition.data,
            ...override,
            generationOptions: override.generationOptions
                ? {...definition.data.generationOptions, ...override.generationOptions}
                : definition.data.generationOptions,
            zoneId: override.zoneId ?? definition.data.zoneId ?? anchor.data.zoneId,
            emptyNextStepConsumed: true
        })
        const size = nodeDimensions(draft)
        const position = placeNodeWithoutOverlap(desired, size, occupied)
        const created = {...draft, position}
        occupied.push({...position, ...size})
        roles.set(definition.role, created.id)
        nodes.push(created)
    }

    const edges = [...input.snapshot.edges]
    for (const definition of preset.edges) {
        const sourceId = roles.get(definition.sourceRole)
        const targetId = roles.get(definition.targetRole)
        if (!sourceId || !targetId) return null
        edges.push(createEdge(sourceId, targetId, 'reference'))
        nodes = addEdgeReference(nodes, sourceId, targetId)
    }

    if (preset.sourceScriptRole) {
        const sourceScriptNodeId = roles.get(preset.sourceScriptRole)
        nodes = nodes.map((node) =>
            node.id === anchor.id ? {...node, data: {...node.data, sourceScriptNodeId}} : node
        )
    }

    const childIds = [...roles.values()]
    const grouped = groupNodes(nodes, detached.groups, childIds)
    const selectedNodeId = roles.get(preset.selectRole)
    if (!grouped.groupId || !selectedNodeId) return null

    return {
        snapshot: {
            nodes: grouped.nodes.map((node) => ({...node, selected: node.id === selectedNodeId})),
            edges,
            zones: input.snapshot.zones,
            groups: grouped.groups
        },
        selectedNodeId,
        childIds
    }
}
