import {translate as translateGlobal} from '@/locales'
import type {CanvasNode, FlowEdge, NodeKind} from '@/types'

const RECOMMENDED_TARGETS: Partial<Record<NodeKind, readonly NodeKind[] | 'any'>> = {
    text: ['storyboard_script'],
    storyboard_script: ['image', 'voice'],
    image: ['director', 'video'],
    voice: ['video'],
    style_library: ['image'],
    official_asset: ['image'],
    note: 'any',
    director: ['video']
}

export const RECOMMENDATION_EDGE_LIMIT = 5

export function isFlowRecommendation(source: NodeKind, target: NodeKind): boolean {
    const allowed = RECOMMENDED_TARGETS[source]
    return allowed === 'any' || Boolean(allowed?.includes(target))
}

export function createRecommendationEdges(input: {
    sourceId: string | null
    nodes: CanvasNode[]
    edges: FlowEdge[]
    maxEdges?: number
}): FlowEdge[] {
    const source = input.nodes.find((node) => node.id === input.sourceId)
    if (!source || !RECOMMENDED_TARGETS[source.data.kind]) return []
    if (source.data.flowBinding?.entityType === 'story_script' || source.data.flowBinding?.entityType === 'rps_asset') {
        return []
    }
    const existingTargets = new Set(input.edges.filter((edge) => edge.source === source.id).map((edge) => edge.target))
    const maxEdges = Math.max(0, input.maxEdges ?? RECOMMENDATION_EDGE_LIMIT)
    return input.nodes
        .filter(
            (target) =>
                target.id !== source.id &&
                !target.hidden &&
                !existingTargets.has(target.id) &&
                isFlowRecommendation(source.data.kind, target.data.kind)
        )
        .map((target) => ({target, distance: distanceSquared(source, target)}))
        .sort((a, b) => a.distance - b.distance || a.target.id.localeCompare(b.target.id))
        .slice(0, maxEdges)
        .map(({target}) => {
            const leftToRight = target.position.x >= source.position.x
            const edgeSource = leftToRight ? source : target
            const edgeTarget = leftToRight ? target : source
            return {
                id: `recommendation:${source.id}:${target.id}`,
                source: edgeSource.id,
                target: edgeTarget.id,
                type: 'energy',
                selectable: false,
                focusable: false,
                deletable: false,
                animated: false,
                zIndex: 0,
                className: 'edge--recommendation',
                style: {stroke: '#aebbd0', strokeWidth: 1.15, opacity: 0.34},
                data: {kind: 'flow', label: translateGlobal('components.utils.studio.flow.recommendations.797ebfae')}
            }
        })
}

function distanceSquared(source: CanvasNode, target: CanvasNode): number {
    const dx = target.position.x - source.position.x
    const dy = target.position.y - source.position.y
    return dx * dx + dy * dy
}
