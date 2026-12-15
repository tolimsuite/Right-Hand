import type { MediaKind, NodeKind } from '@/types'

export function resolveNodeMediaKind(
  kind: NodeKind,
  mediaKind: MediaKind | undefined
): MediaKind | undefined {
  return kind === 'video' ? 'video' : mediaKind
}

export function nodeMediaDownloadType(
  kind: NodeKind,
  mediaKind: MediaKind | undefined
): '图片' | '视频' | '音频' {
  const resolved = resolveNodeMediaKind(kind, mediaKind)
  if (resolved === 'video') return '视频'
  if (resolved === 'audio') return '音频'
  return '图片'
}
