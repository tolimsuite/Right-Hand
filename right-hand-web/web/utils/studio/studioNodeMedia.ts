import type { StudioMediaKind, StudioNodeKind } from '@/types/studio'

export function resolveStudioNodeMediaKind(
  kind: StudioNodeKind,
  mediaKind: StudioMediaKind | undefined
): StudioMediaKind | undefined {
  return kind === 'video' ? 'video' : mediaKind
}

export type StudioNodeMediaPreviewKind = 'image' | 'video' | 'audio'

export function resolveStudioNodeMediaPreviewKind(
  kind: StudioNodeKind,
  mediaKind: StudioMediaKind | undefined,
  mediaUrl: string | undefined,
  isImageUrl: (url: string) => boolean
): StudioNodeMediaPreviewKind | null {
  const url = String(mediaUrl || '').trim()
  if (!url) return null
  const resolved = resolveStudioNodeMediaKind(kind, mediaKind)
  if (resolved === 'audio') return 'audio'
  if (resolved === 'video' && !isImageUrl(url)) return 'video'
  if (resolved === 'image' || isImageUrl(url)) return 'image'
  return null
}

export function studioNodeMediaDownloadType(
  kind: StudioNodeKind,
  mediaKind: StudioMediaKind | undefined
): '图片' | '视频' | '音频' {
  const resolved = resolveStudioNodeMediaKind(kind, mediaKind)
  if (resolved === 'video') return '视频'
  if (resolved === 'audio') return '音频'
  return '图片'
}
