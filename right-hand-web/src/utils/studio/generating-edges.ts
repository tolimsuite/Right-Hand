import type {CanvasNode, FlowEdge} from '@/types'

export function patchGeneratingEdges(
    edges: FlowEdge[],
    nodes: CanvasNode[]
): FlowEdge[] {
    const generating = new Set(
        nodes
            .filter((node) => node.data.status === 'generating' || node.data.status === 'queued')
            .map((node) => node.id)
    )
    let changed = false
    const next = edges.map((edge) => {
        const animated = generating.has(edge.target)
        if (Boolean(edge.animated) === animated) return edge
        changed = true
        return {...edge, animated}
    })
    return changed ? next : edges
}
