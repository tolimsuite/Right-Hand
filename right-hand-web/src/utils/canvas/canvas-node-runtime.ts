import {useUiStore} from '@/stores/canvas/ui'
import type {NodeData} from '@/types'
import {patchGeneratingEdges} from '@/utils/studio/generating-edges'

export function updateCanvasNodeRuntime(
    scopeKey: string,
    nodeId: string,
    patch: Partial<
        Pick<
            NodeData,
            | 'status'
            | 'errorMessage'
            | 'operationRunId'
            | 'canvasCurrentTaskId'
            | 'canvasCurrentResultId'
            | 'mediaUrl'
            | 'canvasPrimaryResourceId'
            | 'canvasResourceIds'
            | 'canvasAudioSelectionVersion'
            | 'canvasLatestTaskStatus'
            | 'documentContent'
        >
    >
): void {
    useUiStore.setState((state) => {
        if (state.scopeKey !== scopeKey) return state
        const nodes = state.nodes.map((node) => (node.id === nodeId ? {...node, data: {...node.data, ...patch}} : node))
        return {nodes, edges: patchGeneratingEdges(state.edges, nodes)}
    })
}
