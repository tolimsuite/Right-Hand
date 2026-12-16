import type {CanvasNode, ComposerRef, FlowEdge, Mode, NodeData, NodeKind} from '@/types'
import {translate as translateGlobal} from '@/locales'
import {canvasVideoReferenceAddDisabledReason} from './canvas-video-linked-nodes'
import {isMaterialNodeKind, NODE_KIND_ORDER} from './node-kind'

export function canConnectNodes(sourceKind: NodeKind, targetKind: NodeKind): boolean {
    if (targetKind === 'smart_edit') return ['video', 'voice', 'image'].includes(sourceKind)
    return !isMaterialNodeKind(sourceKind) || targetKind === 'image'
}

export function allowedKindsFromSource(sourceKind?: NodeKind): NodeKind[] {
    return allowedConnectionKinds(sourceKind)
}

export function manualConnectionDisabledReason(
    sourceKind: NodeKind,
    targetKind: NodeKind,
    mode: Mode = 'free'
): string | undefined {
    if (mode === 'free' && isMaterialNodeKind(targetKind))
        return translateGlobal('components.utils.studio.library-link.3d48c894')
    if (mode === 'free' && targetKind === 'voice')
        return translateGlobal('components.utils.studio.library-link.75b87ba4')
    if (mode === 'free' && sourceKind === 'voice' && targetKind !== 'video' && targetKind !== 'smart_edit')
        return translateGlobal('components.utils.studio.library-link.e8729c75')
    if (canConnectNodes(sourceKind, targetKind)) return undefined
    return targetKind === 'smart_edit'
        ? translateGlobal('components.utils.studio.library-link.3d7f5903')
        : translateGlobal('components.utils.studio.library-link.1c5b3497')
}

type ConnectionEndpoint = {id?: string; data: Pick<NodeData, 'kind' | 'mediaKind' | 'composerRefs'>}
type ConnectionGraph = {canvasMode: Mode; nodes: readonly CanvasNode[]; edges: readonly FlowEdge[]}

export function connectedVideoDisabledReason(
    source: ConnectionEndpoint,
    target: ConnectionEndpoint,
    graph: ConnectionGraph
): string | undefined {
    if (
        graph.canvasMode !== 'free' ||
        target.data.kind !== 'video' ||
        !target.id ||
        (source.data.kind !== 'video' && source.data.mediaKind !== 'video')
    )
        return undefined
    return canvasVideoReferenceAddDisabledReason(
        {
            node: {id: target.id, data: target.data},
            nodes: graph.nodes,
            edges: graph.edges
        },
        source.id
    )
}

export function manualNodeConnectionDisabledReason(
    source: ConnectionEndpoint,
    target: ConnectionEndpoint,
    graph: ConnectionGraph
): string | undefined {
    return (
        manualConnectionDisabledReason(source.data.kind, target.data.kind, graph.canvasMode) ||
        connectedVideoDisabledReason(source, target, graph)
    )
}

export function allowedConnectionKinds(
    anchorKind?: NodeKind,
    role: 'source' | 'target' = 'source',
    mode: Mode = 'free'
): NodeKind[] {
    return NODE_KIND_ORDER.filter(
        (kind) =>
            !anchorKind ||
            !(role === 'source'
                ? manualConnectionDisabledReason(anchorKind, kind, mode)
                : manualConnectionDisabledReason(kind, anchorKind, mode))
    )
}

export function connectionCandidateDisabledReason(
    anchor: {
        id: string
        kind: NodeKind
        role: 'source' | 'target'
    } | null,
    candidate: {id: string; kind: NodeKind},
    mode: Mode
): string | undefined {
    if (!anchor || anchor.id === candidate.id) return undefined
    return anchor.role === 'source'
        ? manualConnectionDisabledReason(anchor.kind, candidate.kind, mode)
        : manualConnectionDisabledReason(candidate.kind, anchor.kind, mode)
}

export function libraryAutoRef(source: {
    id: string
    data: {
        kind: NodeKind
        title: string
        mediaUrl?: string
    }
}): ComposerRef {
    return {
        id: `library:${source.id}`,
        kind: 'library',
        nodeId: source.id,
        title: source.data.title,
        mediaKind: source.data.kind === 'style_library' ? 'text' : 'image',
        previewUrl: source.data.mediaUrl
    }
}
