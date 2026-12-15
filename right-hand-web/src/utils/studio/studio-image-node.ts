import type { StudioNodeData } from '@/types/studio'
import { resolveStudioNodeMediaKind } from '@/utils/studio/studio-node-media'

export function isStudioImageContentNode(data: StudioNodeData): boolean {
  if (data.kind !== 'image' || !data.mediaUrl?.trim()) return false
  const mediaKind = resolveStudioNodeMediaKind(data.kind, data.mediaKind)
  return mediaKind === 'image' || mediaKind == null
}

export function isStudioStoryboardImageNode(data: StudioNodeData): boolean {
  if (data.kind !== 'storyboard_script' || !data.mediaUrl?.trim()) return false
  return data.mediaKind === 'image' || data.imagePurpose === 'storyboard'
}

export function needsStudioStoryboardImage(data: StudioNodeData): boolean {
  return data.kind === 'storyboard_script'
    && data.imagePurpose === 'storyboard'
    && !data.mediaUrl?.trim()
}

export function isStudioVideoContentNode(data: StudioNodeData): boolean {
  return data.kind === 'video' && Boolean(data.mediaUrl?.trim())
}

export function isStudioVideoPendingNode(data: StudioNodeData): boolean {
  return data.kind === 'video' && !data.mediaUrl?.trim()
}

export function isStudioVideoHdConfigNode(data: StudioNodeData): boolean {
  return data.kind === 'video' && data.videoPurpose === 'hd' && !data.mediaUrl?.trim()
}

export function isStudioVideoOperationResultNode(data: StudioNodeData): boolean {
  return data.kind === 'video' && [
    'subtitle_removal',
    'trim',
    'crop',
    'depth_capture',
    'audio_separation',
    'vocal_extraction',
    'background_audio_extraction',
    'subject_edit'
  ].includes(data.videoPurpose || '') && !data.mediaUrl?.trim()
}

export function isStudioMediaDerivationNode(data: StudioNodeData): boolean {
  return Boolean(data.mediaDerivation)
}

export function isStudioVideoClipDraftNode(data: StudioNodeData): boolean {
  return data.kind === 'video'
    && data.videoPurpose === 'continuation'
    && !data.mediaUrl?.trim()
}

export function isStudioDirectorPreviewNode(data: StudioNodeData): boolean {
  return data.kind === 'director' && Boolean(data.mediaUrl?.trim())
}

export function isStudioGridStoryboardNode(data: StudioNodeData): boolean {
  return data.kind === 'image'
    && data.imagePurpose === 'grid_storyboard'
    && Boolean(data.gridStoryboard)
}

export function isStudioMediaFillNode(data: StudioNodeData): boolean {
  return (isStudioImageContentNode(data) && !isStudioGridStoryboardNode(data))
    || isStudioStoryboardImageNode(data)
    || isStudioVideoContentNode(data)
    || isStudioDirectorPreviewNode(data)
}

export function isStudioImagePendingNode(data: StudioNodeData): boolean {
  if (data.kind !== 'image') return false
  if (data.mediaUrl?.trim()) return false
  if (data.flowBinding?.entityType === 'rps_asset') return true
  if (data.flowBinding?.entityType === 'storyboard' && data.imagePurpose === 'storyboard') return true
  return Boolean(data.flowBinding && data.prompt?.trim())
}

export function isStudioImageHdConfigNode(data: StudioNodeData): boolean {
  return data.kind === 'image' && data.imagePurpose === 'hd' && !data.mediaUrl?.trim()
}

export function isStudioImageMattingPendingNode(data: StudioNodeData): boolean {
  return data.kind === 'image'
    && data.imagePurpose === 'matting'
    && !data.mediaUrl?.trim()
    && (data.status === 'queued' || data.status === 'generating' || data.status === 'empty')
}

export function isStudioEmptyPlaceholderNode(input: {
  data: StudioNodeData
  textContent: string
  generating: boolean
  uploading: boolean
  scriptNode: boolean
  mediaFillNode: boolean
  gridStoryboardNode: boolean
  imagePendingNode: boolean
  videoPendingNode: boolean
  imageHdConfigNode: boolean
  imageMattingPendingNode: boolean
  videoHdConfigNode: boolean
}): boolean {
  const { data, textContent } = input
  if (input.generating || input.uploading || input.scriptNode || data.flowBinding) return false
  if (data.textEditingEnabled) return false
  if (input.mediaFillNode || input.gridStoryboardNode || input.imagePendingNode) return false
  if (input.imageHdConfigNode || input.imageMattingPendingNode) return false
  if ((input.videoPendingNode && Boolean(data.videoPurpose)) || input.videoHdConfigNode) return false
  if (data.imagePurpose === 'matting' && data.status === 'failed' && !data.mediaUrl) return false
  if (data.kind === 'text' && textContent.trim()) return false
  if (
    (data.mediaKind === 'image' || data.mediaKind === 'video' || data.mediaKind === 'audio')
    && data.mediaUrl?.trim()
  ) return false
  return true
}

export function parseGenerationAspectRatio(value?: string): number | null {
  if (!value?.trim()) return null
  const normalized = value.trim().toLowerCase()
  if (normalized === 'adaptive') return null
  const match = normalized.match(/^(\d+(?:\.\d+)?)\s*:\s*(\d+(?:\.\d+)?)$/)
  if (!match) return null
  const width = Number(match[1])
  const height = Number(match[2])
  if (!Number.isFinite(width) || !Number.isFinite(height) || width <= 0 || height <= 0) return null
  return width / height
}
