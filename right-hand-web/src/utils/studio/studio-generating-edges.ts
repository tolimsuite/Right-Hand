import type { StudioCanvasNode, StudioFlowEdge } from '@/types/studio'

export function patchStudioGeneratingEdges(
  edges: StudioFlowEdge[],
  nodes: StudioCanvasNode[]
): StudioFlowEdge[] {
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
    return { ...edge, animated }
  })
  return changed ? next : edges
}
