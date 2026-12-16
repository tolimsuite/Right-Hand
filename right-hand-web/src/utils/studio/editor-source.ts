import type {CanvasNode, EditorSourceIdentity, NodeEditorSession} from '@/types'

export function editorSource(node: CanvasNode | undefined): EditorSourceIdentity | undefined {
    return node
        ? {
              resultId: node.data.canvasCurrentResultId,
              resourceId: node.data.canvasPrimaryResourceId,
              mediaUrl: node.data.mediaUrl
          }
        : undefined
}

export function editorSourceChanged(source: EditorSourceIdentity | undefined, node: CanvasNode): boolean {
    if (!source) return false
    if (source.resultId && node.data.canvasCurrentResultId) return source.resultId !== node.data.canvasCurrentResultId
    if (source.resourceId && node.data.canvasPrimaryResourceId)
        return source.resourceId !== node.data.canvasPrimaryResourceId
    return source.mediaUrl !== node.data.mediaUrl
}

export function editorSessionKey(session: NodeEditorSession & {nodeId: string}): string {
    return session.nodeId + ':' + JSON.stringify(session.sourceIdentity ?? null)
}
