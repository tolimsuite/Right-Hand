import { studioNodeEmptyNextSteps } from '@/config/studio-node-empty-next-steps'
import type { StudioFlowEdge, StudioNodeData } from '@/types/studio'
import {
  isStudioEmptyPlaceholderNode,
  isStudioGridStoryboardNode,
  isStudioImageHdConfigNode,
  isStudioImageMattingPendingNode,
  isStudioImagePendingNode,
  isStudioMediaFillNode,
  isStudioVideoHdConfigNode,
  isStudioVideoPendingNode
} from '@/utils/studio/studio-image-node'
import { isStudioScriptContentNode, resolveStudioScriptNodeText } from '@/utils/studio/studio-script-node'

export function isStudioNodeConnected(edges: StudioFlowEdge[], nodeId: string): boolean {
  return edges.some((edge) => edge.source === nodeId || edge.target === nodeId)
}

export function isStudioNodeEmptyActionTarget(data: StudioNodeData, connected = false): boolean {
  if (connected) return false
  if (data.emptyNextStepConsumed || !studioNodeEmptyNextSteps(data.kind).length) return false

  return isStudioEmptyPlaceholderNode({
    data,
    textContent: resolveStudioScriptNodeText(data),
    generating: data.status === 'queued' || data.status === 'generating',
    uploading: false,
    scriptNode: isStudioScriptContentNode(data),
    mediaFillNode: isStudioMediaFillNode(data),
    gridStoryboardNode: isStudioGridStoryboardNode(data),
    imagePendingNode: isStudioImagePendingNode(data),
    videoPendingNode: isStudioVideoPendingNode(data),
    imageHdConfigNode: isStudioImageHdConfigNode(data),
    imageMattingPendingNode: isStudioImageMattingPendingNode(data),
    videoHdConfigNode: isStudioVideoHdConfigNode(data)
  })
}
