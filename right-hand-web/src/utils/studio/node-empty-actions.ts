import {studioNodeEmptyNextSteps} from './node-empty-next-steps'
import type {FlowEdge, NodeData} from '@/types'
import {
    isEmptyPlaceholderNode,
    isGridStoryboardNode,
    isImageHdConfigNode,
    isImageMattingPendingNode,
    isImagePendingNode,
    isMediaFillNode,
    isVideoHdConfigNode,
    isVideoPendingNode
} from '@/utils/studio/image-node'
import {isScriptContentNode, resolveScriptNodeText} from '@/utils/studio/script-node'

export function isNodeConnected(edges: FlowEdge[], nodeId: string): boolean {
    return edges.some((edge) => edge.source === nodeId || edge.target === nodeId)
}

export function isNodeEmptyActionTarget(data: NodeData, connected = false): boolean {
    if (connected) return false
    if (data.emptyNextStepConsumed || !studioNodeEmptyNextSteps(data.kind).length) return false

    return isEmptyPlaceholderNode({
        data,
        textContent: resolveScriptNodeText(data),
        generating: data.status === 'queued' || data.status === 'generating',
        uploading: false,
        scriptNode: isScriptContentNode(data),
        mediaFillNode: isMediaFillNode(data),
        gridStoryboardNode: isGridStoryboardNode(data),
        imagePendingNode: isImagePendingNode(data),
        videoPendingNode: isVideoPendingNode(data),
        imageHdConfigNode: isImageHdConfigNode(data),
        imageMattingPendingNode: isImageMattingPendingNode(data),
        videoHdConfigNode: isVideoHdConfigNode(data)
    })
}
