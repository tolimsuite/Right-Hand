import type {CanvasNode as StudioCanvasNode} from '@/types'

export type CanvasPublicationMediaType = 'VIDEO' | 'IMAGE'

export function canvasPublicationMediaNodes(nodes: StudioCanvasNode[], type: CanvasPublicationMediaType) {
    return nodes.filter(({data}) => {
        if (data.kind === 'frame_breakdown') return false
        const kind = data.mediaKind || (data.kind === 'video' ? 'video' : data.kind === 'image' ? 'image' : '')
        const registered = /^[1-9]\d*$/.test(data.canvasPrimaryResourceId || '')
        return (
            kind === type.toLowerCase() &&
            !!data.mediaUrl &&
            !/^data:/i.test(data.mediaUrl) &&
            (!/^blob:/i.test(data.mediaUrl) || registered) &&
            !data.canvasTransient &&
            data.status !== 'generating' &&
            data.status !== 'queued'
        )
    })
}

export function canvasPublicationSourceKey(node: StudioCanvasNode) {
    return JSON.stringify([node.id, node.data.mediaUrl, node.data.mediaKind, node.data.canvasCurrentResultId])
}
