import {type Connection, MarkerType, type XYPosition} from '@xyflow/react'
import {translate as translateGlobal} from '@/locales'
import {STUDIO_NODE_META} from './catalog'
import type {CanvasNode, Diagnostic, EdgeKind, FlowEdge, NodeData, NodeKind, Template, WorkspaceSnapshot} from '@/types'
import {DEFAULT_FRAME_BREAKDOWN_DIMENSIONS} from './frame-breakdown'
import {defaultSmartEditState} from './smart-edit'
import {normalizeSmartEditState} from './smart-edit-validation'

let fallbackId = 0

export function createId(prefix: string): string {
    const randomId = globalThis.crypto?.randomUUID?.()
    if (randomId) return `${prefix}-${randomId}`
    fallbackId += 1
    return `${prefix}-${Date.now()}-${fallbackId}`
}

const MEDIA_SEQUENCE_LABEL = {
    get image() {
        return translateGlobal('components.utils.studio.catalog.1f7ddfb7')
    },
    get video() {
        return translateGlobal('components.utils.studio.catalog.f0387568')
    }
} as const

function mediaSequenceNumber(title: string, label: string): number | null {
    const escapedLabel = label.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
    const match = new RegExp(`^${escapedLabel}\\s*(\\d+)$`).exec(title)
    return match ? Number(match[1]) : null
}

function mediaSequenceTitle(label: string, index: number): string {
    return translateGlobal('components.utils.studio.graph.ebf6e031', {p0: label, p1: index})
}

export function assignMediaSequenceTitles<T extends CanvasNode>(nodes: T[]): T[] {
    let changed = false
    const next = nodes.slice()
    for (const kind of ['image', 'video'] as const) {
        const label = MEDIA_SEQUENCE_LABEL[kind]
        const used = new Set<number>()
        for (const node of next) {
            if (node.data.kind !== kind) continue
            const number = mediaSequenceNumber(node.data.title, label)
            if (number) used.add(number)
        }
        const bare = next
            .map((node, index) => ({node, index}))
            .filter(({node}) => node.data.kind === kind && node.data.title === label)
            .sort(
                (a, b) => (a.node.data.createdAt ?? '').localeCompare(b.node.data.createdAt ?? '') || a.index - b.index
            )
        let number = 1
        for (const item of bare) {
            while (used.has(number)) number += 1
            next[item.index] = {
                ...item.node,
                data: {...item.node.data, title: mediaSequenceTitle(label, number)}
            }
            used.add(number)
            changed = true
            number += 1
        }
    }
    return changed ? next : nodes
}

export function nextMediaTitle(kind: 'image' | 'video', nodes: CanvasNode[]): string {
    const label = MEDIA_SEQUENCE_LABEL[kind]
    let max = 0
    for (const node of nodes) {
        if (node.data.kind !== kind) continue
        const number = mediaSequenceNumber(node.data.title, label)
        if (number) max = Math.max(max, number)
    }
    return mediaSequenceTitle(label, max + 1)
}

export function createNode(kind: NodeKind, position: XYPosition, options: Partial<NodeData> = {}): CanvasNode {
    const meta = STUDIO_NODE_META[kind]
    const now = new Date().toISOString()
    const defaultGenerationOptions: NonNullable<NodeData['generationOptions']> = {
        aspectRatio: '16:9',
        duration: 5,
        voice: translateGlobal('components.utils.studio.graph.5939ab35'),
        quality: kind === 'video' ? '1080p' : '2k',
        count: 1,
        videoMode: 'imageToVideo',
        endFrameEnabled: false
    }
    const defaultTitle = meta.label
    const defaultPrompt = meta.defaultPrompt
    const usesDefaultTitle = options.title === undefined || options.title === defaultTitle
    const usesDefaultPrompt = options.prompt === undefined || options.prompt === defaultPrompt
    const data: NodeData = {
        ...options,
        kind,
        title: options.title ?? defaultTitle,
        ...(usesDefaultTitle
            ? {defaultTitleKey: meta.labelKey, defaultTitleSource: defaultTitle}
            : {defaultTitleKey: options.defaultTitleKey, defaultTitleSource: options.defaultTitleSource}),
        status: options.status ?? 'empty',
        prompt: options.prompt ?? defaultPrompt,
        ...(usesDefaultPrompt
            ? {defaultPromptKey: meta.defaultPromptKey || undefined, defaultPromptSource: defaultPrompt}
            : {defaultPromptKey: options.defaultPromptKey, defaultPromptSource: options.defaultPromptSource}),
        imagePurpose: options.imagePurpose ?? (kind === 'image' ? 'generic' : undefined),
        mediaKind: options.mediaKind ?? defaultMediaKindForKind(kind),
        smartEdit: options.smartEdit ?? (kind === 'smart_edit' ? defaultSmartEditState() : undefined),
        frameBreakdown:
            options.frameBreakdown ??
            (kind === 'frame_breakdown' ? {dimensions: [...DEFAULT_FRAME_BREAKDOWN_DIMENSIONS]} : undefined),
        composerHidden: options.composerHidden ?? (kind === 'frame_breakdown' ? true : undefined),
        generationOptions: options.generationOptions ?? defaultGenerationOptions,
        createdAt: options.createdAt ?? now,
        updatedAt: options.updatedAt ?? now
    }
    return {
        id: createId(kind),
        type: 'node',
        position,
        zIndex: 2,
        data
    }
}

export function createEdge(
    source: string,
    target: string,
    kind: EdgeKind = 'flow',
    connection?: Partial<Connection>
): FlowEdge {
    const color = edgeColor(kind)
    return {
        id: createId('edge'),
        source,
        target,
        sourceHandle: connection?.sourceHandle ?? undefined,
        targetHandle: connection?.targetHandle ?? undefined,
        type: 'bezier',
        label: edgeLabel(kind),
        labelStyle: {fill: '#aeb4c1', fontSize: 10, fontWeight: 600},
        labelBgStyle: {fill: '#11131a', fillOpacity: 0.92},
        labelBgPadding: [6, 3],
        labelBgBorderRadius: 8,
        markerEnd: {type: MarkerType.ArrowClosed, color},
        style: {stroke: color, strokeWidth: 1.35, opacity: 0.78},
        data: {kind, label: edgeLabel(kind)}
    }
}

export function applyTemplateToSnapshot(
    current: WorkspaceSnapshot,
    template: Template,
    offset: XYPosition = {x: 0, y: 0}
): WorkspaceSnapshot {
    const storyboardId = createId('storyboard')
    const inserted = template.nodes.map((item) =>
        createNode(
            item.kind,
            {
                x: item.position.x + offset.x,
                y: item.position.y + offset.y
            },
            {
                title: item.title,
                zoneId: item.zoneId,
                mediaKind: item.mediaKind,
                imagePurpose: item.imagePurpose,
                storyboardId: item.imagePurpose === 'storyboard' || item.kind === 'video' ? storyboardId : undefined
            }
        )
    )
    const edges = template.edges.map((item) =>
        createEdge(inserted[item.sourceIndex].id, inserted[item.targetIndex].id, item.kind)
    )
    return {
        nodes: [...current.nodes, ...inserted],
        edges: [...current.edges, ...edges],
        zones: current.zones,
        groups: current.groups
    }
}

export function duplicateNodes(
    nodes: CanvasNode[],
    edges: FlowEdge[],
    selectedIds: string[]
): {nodes: CanvasNode[]; edges: FlowEdge[]; newIds: string[]} {
    const selected = new Set(selectedIds)
    const idMap = new Map<string, string>()
    const copies = nodes
        .filter((node) => selected.has(node.id))
        .map((node) => {
            const id = createId(node.data.kind)
            idMap.set(node.id, id)
            return {
                ...node,
                id,
                selected: true,
                position: {x: node.position.x + 40, y: node.position.y + 40},
                data: {
                    ...node.data,
                    groupId: undefined,
                    assetId: undefined,
                    bindingKey: undefined,
                    flowBinding: undefined,
                    storyboardId:
                        node.data.imagePurpose === 'storyboard' ? createId('storyboard') : node.data.storyboardId,
                    title: translateGlobal('components.utils.studio.graph.23266856', {p0: node.data.title}),
                    defaultTitleKey: undefined,
                    defaultTitleSource: undefined,
                    status: node.data.mediaUrl ? node.data.status : 'empty',
                    createdAt: new Date().toISOString(),
                    updatedAt: new Date().toISOString()
                }
            } satisfies CanvasNode
        })

    for (const node of copies) {
        if (node.data.smartEditOrigin) {
            const origin = node.data.smartEditOrigin
            node.data = {
                ...node.data,
                smartEditOrigin: {
                    ...origin,
                    nodeId: idMap.get(origin.nodeId) || origin.nodeId,
                    sourceNodeId: origin.sourceNodeId
                        ? idMap.get(origin.sourceNodeId) || origin.sourceNodeId
                        : undefined
                }
            }
        }
        if (!node.data.smartEdit) continue
        const edit = normalizeSmartEditState(node.data.smartEdit)
        for (const lane of ['videoClips', 'overlayClips', 'audioClips'] as const)
            Object.assign(edit.timeline, {
                [lane]: edit.timeline[lane].map((clip) => ({
                    ...clip,
                    sourceNodeId: idMap.get(clip.sourceNodeId) || clip.sourceNodeId
                }))
            })
        if (edit.dismissedSourceIds) edit.dismissedSourceIds = edit.dismissedSourceIds.map((id) => idMap.get(id) || id)
        node.data = {
            ...node.data,
            smartEdit: edit,
            composerRefs: node.data.composerRefs?.map((ref) => ({
                ...ref,
                nodeId: ref.nodeId ? idMap.get(ref.nodeId) || ref.nodeId : undefined
            }))
        }
    }
    const copiedEdges = edges.flatMap((edge) => {
        const source = idMap.get(edge.source)
        const target = idMap.get(edge.target)
        if (!source || !target) return []
        return [createEdge(source, target, edge.data?.kind ?? 'flow')]
    })

    return {nodes: copies, edges: copiedEdges, newIds: copies.map((node) => node.id)}
}

export function diagnoseGraph(nodes: CanvasNode[], edges: FlowEdge[]): Diagnostic[] {
    const diagnostics: Diagnostic[] = []
    const linkedIds = new Set(edges.flatMap((edge) => [edge.source, edge.target]))

    for (const node of nodes) {
        if (node.data.status === 'failed') {
            diagnostics.push({
                id: `failed-${node.id}`,
                severity: 'error',
                nodeId: node.id,
                title: translateGlobal('components.utils.studio.graph.a30318ef', {p0: node.data.title}),
                reason: node.data.errorMessage || translateGlobal('components.utils.studio.graph.a67e2298'),
                action: translateGlobal('components.utils.studio.graph.a88a8c30')
            })
            continue
        }
        if (STUDIO_NODE_META[node.data.kind].generatable && !node.data.prompt.trim()) {
            diagnostics.push({
                id: `prompt-${node.id}`,
                severity: 'warning',
                nodeId: node.id,
                title: translateGlobal('components.utils.studio.graph.264ef3a3', {p0: node.data.title}),
                reason: translateGlobal('components.utils.studio.graph.07502db9'),
                action: translateGlobal('components.utils.studio.graph.43164334')
            })
        }
        if (
            (node.data.kind === 'image' || node.data.kind === 'video') &&
            node.data.status === 'success' &&
            !node.data.mediaUrl
        ) {
            diagnostics.push({
                id: `result-${node.id}`,
                severity: 'warning',
                nodeId: node.id,
                title: translateGlobal('components.utils.studio.graph.948c8595', {p0: node.data.title}),
                reason: translateGlobal('components.utils.studio.graph.31e19bca'),
                action: translateGlobal('components.utils.studio.graph.10dd2dab')
            })
        }
        if (nodes.length > 1 && !linkedIds.has(node.id) && node.data.kind !== 'note') {
            diagnostics.push({
                id: `orphan-${node.id}`,
                severity: 'info',
                nodeId: node.id,
                title: translateGlobal('components.utils.studio.graph.b09d2241', {p0: node.data.title}),
                reason: translateGlobal('components.utils.studio.graph.404d0399'),
                action: translateGlobal('components.utils.studio.graph.ba7f8a9b')
            })
        }
    }

    return diagnostics
}

export function repairDiagnostics(
    snapshot: WorkspaceSnapshot,
    diagnostics: Diagnostic[],
    selectedIds: string[]
): WorkspaceSnapshot {
    const selected = new Set(selectedIds)
    const byNode = new Map(
        diagnostics.filter((item) => item.nodeId && selected.has(item.id)).map((item) => [item.nodeId as string, item])
    )
    const nodes = snapshot.nodes.map((node) => {
        const diagnostic = byNode.get(node.id)
        if (!diagnostic) return node
        const meta = STUDIO_NODE_META[node.data.kind]
        if (diagnostic.id.startsWith('prompt-')) {
            const defaultPrompt = meta.defaultPrompt
            return {
                ...node,
                data: {
                    ...node.data,
                    prompt: defaultPrompt,
                    defaultPromptKey: meta.defaultPromptKey || undefined,
                    defaultPromptSource: defaultPrompt,
                    updatedAt: new Date().toISOString()
                }
            }
        }
        if (diagnostic.id.startsWith('result-') || diagnostic.id.startsWith('failed-')) {
            return {
                ...node,
                data: {
                    ...node.data,
                    status: 'empty' as const,
                    errorMessage: undefined,
                    updatedAt: new Date().toISOString()
                }
            }
        }
        return node
    })
    const edges = [...snapshot.edges]
    for (const diagnostic of diagnostics) {
        if (!selected.has(diagnostic.id) || !diagnostic.id.startsWith('orphan-') || !diagnostic.nodeId) {
            continue
        }
        const nodeIndex = nodes.findIndex((node) => node.id === diagnostic.nodeId)
        const neighbor = nodeIndex > 0 ? nodes[nodeIndex - 1] : nodes[nodeIndex + 1]
        if (!neighbor) continue
        const [source, target] = nodeIndex > 0 ? [neighbor.id, diagnostic.nodeId] : [diagnostic.nodeId, neighbor.id]
        if (!edges.some((edge) => edge.source === source && edge.target === target)) {
            edges.push(createEdge(source, target, 'reference'))
        }
    }
    return {...snapshot, nodes, edges}
}

export function edgeColor(kind: EdgeKind): string {
    if (kind === 'reference') return '#85809f'
    if (kind === 'sequence') return '#9a8d73'
    return '#718a9c'
}

export function edgeLabel(kind: EdgeKind): string {
    if (kind === 'reference') return translateGlobal('components.utils.studio.graph.a6e77dc2')
    if (kind === 'sequence') return translateGlobal('components.utils.studio.graph.221b028f')
    return translateGlobal('components.utils.studio.graph.370141e7')
}

export function defaultMediaKindForKind(kind: NodeKind) {
    if (kind === 'video' || kind === 'frame_breakdown' || kind === 'smart_edit') return 'video' as const
    if (kind === 'voice') return 'audio' as const
    if (kind === 'text' || kind === 'storyboard_script' || kind === 'note') return 'text' as const
    if (kind === 'image' || kind === 'style_library' || kind === 'official_asset' || kind === 'director') {
        return 'image' as const
    }
    return undefined
}
