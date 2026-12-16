import type {CanvasNode as StudioCanvasNode, FlowEdge as StudioFlowEdge, MediaKind as StudioMediaKind} from '@/types'

export type StudioComposerUpstreamThumb = {
    key: string
    previewUrl: string
    title: string
    nodeId: string
    mediaKind: StudioMediaKind
    removable: boolean
}

export function listStudioComposerUpstreamThumbs(
    nodeId: string,
    nodes: StudioCanvasNode[],
    edges: StudioFlowEdge[]
): StudioComposerUpstreamThumb[] {
    const byId = new Map(nodes.map((item) => [item.id, item]))
    const target = byId.get(nodeId)
    const acceptsSourceVideo = target?.data.videoPurpose === 'reshoot' || target?.data.videoPurpose === 'continuation'
    const result: StudioComposerUpstreamThumb[] = []
    for (const edge of edges) {
        if (edge.target !== nodeId) continue
        const source = byId.get(edge.source)
        if (!source?.data.mediaUrl) continue
        const mediaKind =
            source.data.mediaKind ??
            (source.data.kind === 'video' ? 'video' : source.data.kind === 'image' ? 'image' : undefined)
        if (mediaKind !== 'image' && mediaKind !== 'video') continue
        if (
            mediaKind === 'video' &&
            !acceptsSourceVideo &&
            !(target?.data.kind === 'video' && edge.data?.kind === 'reference')
        )
            continue
        result.push({
            key: source.id,
            nodeId: source.id,
            previewUrl: source.data.mediaUrl,
            title: source.data.title,
            mediaKind,
            removable: !edge.data?.flowManaged
        })
    }
    return result
}

export function studioComposerUpstreamSignature(
    nodeId: string,
    nodes: StudioCanvasNode[],
    edges: StudioFlowEdge[]
): string {
    return listStudioComposerUpstreamThumbs(nodeId, nodes, edges)
        .map((item) => `${item.nodeId}\0${item.previewUrl}\0${item.title}\0${item.mediaKind}\0${item.removable}`)
        .join('\n')
}
