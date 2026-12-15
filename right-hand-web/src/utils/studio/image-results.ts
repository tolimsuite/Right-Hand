import {useUiStore} from '@/stores/canvas/ui'
import {remoteMediaUrlProblem} from '@/utils/media-url-policy'
import {patchNodeAndReferences} from './node-reference-sync'
import {patchGeneratingEdges} from './generating-edges'
import {createEdge, createNode} from './graph'
import {placeNodeWithoutOverlap, toNodeRect} from './node-placement'
import {nodeDimensions} from './node-lod'

export interface ImageResult {
    imageUrl?: string
    recordId?: number
    imageId?: number
}

export function applyImageResults(
    targetId: string,
    items: ImageResult[],
    summary: string
): boolean {
    let results = items
        .filter(
            (item, index, all) =>
                item.imageUrl &&
                !remoteMediaUrlProblem(item.imageUrl) &&
                all.findIndex((other) => other.imageUrl === item.imageUrl) === index
        )
        .slice(0, 4)
    if (!results.length) return false
    const state = useUiStore.getState()
    if (state.canvasMode !== 'free') results = results.slice(-1)
    const target = state.nodes.find((node) => node.id === targetId)
    if (!target) return false
    const sourceId = state.edges.find(
        (edge) => edge.target === targetId && edge.data?.kind === 'reference'
    )?.source
    let nodes = [...state.nodes]
    const edges = [...state.edges]
    const occupied = nodes.map(toNodeRect)
    results.forEach((item, index) => {
        const id = index === 0 ? targetId : `${targetId}-output-${index + 1}`
        const existingIndex = nodes.findIndex((node) => node.id === id)
        const recordId = item.recordId ?? item.imageId
        const data = {
            ...target.data,
            status: 'success' as const,
            mediaKind: 'image' as const,
            mediaUrl: item.imageUrl,
            operationRunId: undefined,
            errorMessage: undefined,
            resultSummary: summary,
            ...(index ? {title: `${target.data.title} · ${index + 1}`} : {}),
            genRecordId:
                recordId && Number.isSafeInteger(Number(recordId)) && Number(recordId) > 0
                    ? Number(recordId)
                    : undefined,
            updatedAt: new Date().toISOString()
        }
        if (existingIndex >= 0) nodes = patchNodeAndReferences(nodes, id, data)
        else {
            const position = placeNodeWithoutOverlap(
                {x: target.position.x, y: target.position.y + index * 240},
                nodeDimensions(target),
                occupied
            )
            const created = {...createNode('image', position, data), id, selected: false}
            nodes.push(created)
            occupied.push(toNodeRect(created))
            if (sourceId) edges.push(createEdge(sourceId, id, 'reference'))
        }
    })
    useUiStore.setState({
        nodes,
        edges: patchGeneratingEdges(edges, nodes),
        dirtyRevision: state.dirtyRevision + 1
    })
    return true
}
