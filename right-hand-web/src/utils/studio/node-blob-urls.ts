import type {CanvasNode, ComposerRef} from '@/types'

export function collectNodeBlobUrls(nodes: Iterable<CanvasNode>): string[] {
    const urls: string[] = []
    for (const node of nodes) {
        const mediaUrl = node.data.mediaUrl
        if (mediaUrl?.startsWith('blob:')) urls.push(mediaUrl)
        for (const ref of node.data.composerRefs ?? []) {
            pushComposerRefBlob(urls, ref)
        }
        const start = node.data.generationOptions?.startFrameUrl
        const end = node.data.generationOptions?.endFrameUrl
        if (start?.startsWith('blob:')) urls.push(start)
        if (end?.startsWith('blob:')) urls.push(end)
    }
    return urls
}

function pushComposerRefBlob(urls: string[], ref: ComposerRef): void {
    if (ref.previewUrl?.startsWith('blob:')) urls.push(ref.previewUrl)
}
