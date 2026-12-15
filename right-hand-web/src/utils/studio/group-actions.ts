import type {CanvasNode, NodeKind} from '@/types'

export function isNodeBatchExecutable(node: CanvasNode): boolean {
    if (node.data.kind !== 'image') return false
    if (node.data.imagePurpose === 'grid_storyboard') return false
    if (node.data.composerHidden) return false
    if (node.data.flowBinding) return false
    const prompt = node.data.prompt?.trim()
    return Boolean(prompt || node.data.storyboardCompositionId || node.data.mediaUrl)
}

export function listGroupExecutableNodeIds(
    nodes: CanvasNode[],
    childIds: string[]
): string[] {
    const byId = new Map(nodes.map((node) => [node.id, node]))
    return childIds.filter((id) => {
        const node = byId.get(id)
        return node ? isNodeBatchExecutable(node) : false
    })
}

export function listGroupDownloadableMedia(
    nodes: CanvasNode[],
    childIds: string[]
): Array<{ url: string; title: string; kind: NodeKind }> {
    const byId = new Map(nodes.map((node) => [node.id, node]))
    const items: Array<{ url: string; title: string; kind: NodeKind }> = []
    for (const id of childIds) {
        const node = byId.get(id)
        const url = node?.data.mediaUrl?.trim()
        if (!node || !url) continue
        items.push({
            url,
            title: node.data.title || id,
            kind: node.data.kind
        })
    }
    return items
}
