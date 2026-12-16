import type {NodeData} from '@/types'
import {resolveNodeMediaKind} from '@/utils/studio/node-media'

export function isImageContentNode(data: NodeData): boolean {
    if (data.kind !== 'image' || !data.mediaUrl?.trim()) return false
    const mediaKind = resolveNodeMediaKind(data.kind, data.mediaKind)
    return mediaKind === 'image' || mediaKind == null
}

export function isStoryboardImageNode(data: NodeData): boolean {
    if (data.kind !== 'storyboard_script' || !data.mediaUrl?.trim()) return false
    return data.mediaKind === 'image' || data.imagePurpose === 'storyboard'
}

export function needsStoryboardImage(data: NodeData): boolean {
    return data.kind === 'storyboard_script' && data.imagePurpose === 'storyboard' && !data.mediaUrl?.trim()
}

export function isVideoContentNode(data: NodeData): boolean {
    return data.kind === 'video' && Boolean(data.mediaUrl?.trim())
}

export function isVideoPendingNode(data: NodeData): boolean {
    return data.kind === 'video' && !data.mediaUrl?.trim()
}

export function isVideoHdConfigNode(data: NodeData): boolean {
    return data.kind === 'video' && data.videoPurpose === 'hd' && !data.mediaUrl?.trim()
}

export function isVideoOperationResultNode(data: NodeData): boolean {
    return (
        data.kind === 'video' &&
        [
            'subtitle_removal',
            'trim',
            'crop',
            'depth_capture',
            'audio_separation',
            'vocal_extraction',
            'background_audio_extraction',
            'subject_edit'
        ].includes(data.videoPurpose || '') &&
        !data.mediaUrl?.trim()
    )
}

export function isMediaDerivationNode(data: NodeData): boolean {
    return Boolean(data.mediaDerivation)
}

export function isVideoClipDraftNode(data: NodeData): boolean {
    return data.kind === 'video' && data.videoPurpose === 'continuation' && !data.mediaUrl?.trim()
}

export function isDirectorPreviewNode(data: NodeData): boolean {
    return data.kind === 'director' && Boolean(data.mediaUrl?.trim())
}

export function isGridStoryboardNode(data: NodeData): boolean {
    return data.kind === 'image' && data.imagePurpose === 'grid_storyboard' && Boolean(data.gridStoryboard)
}

export function isMediaFillNode(data: NodeData): boolean {
    return (
        (isImageContentNode(data) && !isGridStoryboardNode(data)) ||
        isStoryboardImageNode(data) ||
        isVideoContentNode(data) ||
        isDirectorPreviewNode(data)
    )
}

export function isImagePendingNode(data: NodeData): boolean {
    if (data.kind !== 'image') return false
    if (data.mediaUrl?.trim()) return false
    if (data.flowBinding?.entityType === 'rps_asset') return true
    if (data.flowBinding?.entityType === 'storyboard' && data.imagePurpose === 'storyboard') return true
    return Boolean(data.flowBinding && data.prompt?.trim())
}

export function isImageHdConfigNode(data: NodeData): boolean {
    return data.kind === 'image' && data.imagePurpose === 'hd' && !data.mediaUrl?.trim()
}

export function isImageMattingPendingNode(data: NodeData): boolean {
    return (
        data.kind === 'image' &&
        data.imagePurpose === 'matting' &&
        !data.mediaUrl?.trim() &&
        (data.status === 'queued' || data.status === 'generating' || data.status === 'empty')
    )
}

export function isEmptyPlaceholderNode(input: {
    data: NodeData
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
    const {data, textContent} = input
    if (input.generating || input.uploading || input.scriptNode || data.flowBinding) return false
    if (data.textEditingEnabled) return false
    if (input.mediaFillNode || input.gridStoryboardNode || input.imagePendingNode) return false
    if (input.imageHdConfigNode || input.imageMattingPendingNode) return false
    if ((input.videoPendingNode && Boolean(data.videoPurpose)) || input.videoHdConfigNode) return false
    if (data.imagePurpose === 'matting' && data.status === 'failed' && !data.mediaUrl) return false
    if (data.kind === 'text' && textContent.trim()) return false
    if (
        (data.mediaKind === 'image' || data.mediaKind === 'video' || data.mediaKind === 'audio') &&
        data.mediaUrl?.trim()
    )
        return false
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
