import type {CanvasNode, NodeData} from '@/types'

export const FLOW_GENERATE_VIDEO_EVENT = 'canvas:generate-flow-video'
export const FLOW_GENERATE_STORYBOARD_IMAGE_EVENT = 'canvas:generate-flow-storyboard-image'

export function isFlowStoryboardStillNode(data: Pick<NodeData, 'kind' | 'imagePurpose' | 'flowBinding'>): boolean {
    const key = data.flowBinding?.bindingKey ?? ''
    if (key.startsWith('flow:storyboard-image:')) return true
    return data.kind === 'image' && data.imagePurpose === 'storyboard' && data.flowBinding?.entityType === 'storyboard'
}

function sameStoryboardId(node: Pick<CanvasNode, 'data'>, storyboardId: string): boolean {
    return String(node.data.storyboardId || node.data.flowBinding?.serverId || '').trim() === storyboardId
}

export function resolvePairedStoryboardImageUrl(
    videoNode: Pick<CanvasNode, 'data'>,
    nodes: CanvasNode[]
): string | undefined {
    const sid = String(videoNode.data.storyboardId || videoNode.data.flowBinding?.serverId || '').trim()
    if (!sid) return undefined
    const still = nodes.find((node) => isFlowStoryboardStillNode(node.data) && sameStoryboardId(node, sid))
    if (still?.data.mediaUrl?.trim()) return still.data.mediaUrl.trim()
    const fused = nodes.find(
        (node) =>
            node.data.flowBinding?.entityType === 'storyboard' &&
            sameStoryboardId(node, sid) &&
            Boolean(node.data.mediaUrl?.trim())
    )
    return fused?.data.mediaUrl?.trim() || undefined
}

export function dispatchFlowGenerateVideo(nodeId: string): void {
    if (typeof window === 'undefined') return
    window.dispatchEvent(new CustomEvent(FLOW_GENERATE_VIDEO_EVENT, {detail: {nodeId}}))
}

export function dispatchFlowGenerateStoryboardImage(nodeId: string): void {
    if (typeof window === 'undefined') return
    pendingStoryboardImageNodeId = nodeId
    window.dispatchEvent(new CustomEvent(FLOW_GENERATE_STORYBOARD_IMAGE_EVENT, {detail: {nodeId}}))
}

let pendingStoryboardImageNodeId = ''

export function consumePendingFlowStoryboardImageGenerate(nodeId: string): boolean {
    if (pendingStoryboardImageNodeId !== nodeId) return false
    pendingStoryboardImageNodeId = ''
    return true
}
