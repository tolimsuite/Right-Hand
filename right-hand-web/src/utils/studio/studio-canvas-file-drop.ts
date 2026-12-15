import { STUDIO_NODE_META } from '@/config/studio-meta'
import type { CanvasProjectRole } from '@/types/canvas-api'
import type { StudioNodeData, StudioNodeKind } from '@/types/studio'
import { createTrackedObjectUrl, revokeObjectUrl } from '@/utils/object-url'
import {
  uploadAudioToOssWithToast,
  uploadImageToOssWithToast,
  uploadVideoToOssWithToast
} from '@/utils/oss-upload'
import { readMediaFileAspectRatio } from '@/utils/studio/studio-media-file-aspect'

export type StudioCanvasDropFileKind = 'image' | 'video' | 'voice' | 'text'

const TEXT_EXTENSIONS = new Set(['.txt', '.md', '.markdown'])
const IMAGE_EXTENSIONS = new Set(['.jpg', '.jpeg', '.png', '.gif', '.webp', '.bmp', '.svg', '.avif', '.heic', '.heif'])
const VIDEO_EXTENSIONS = new Set(['.mp4', '.webm', '.mov', '.m4v', '.mkv', '.avi'])
const AUDIO_EXTENSIONS = new Set(['.mp3', '.wav', '.m4a', '.aac', '.ogg', '.flac', '.webm'])

function fileExtension(name: string): string {
  const index = name.lastIndexOf('.')
  return index >= 0 ? name.slice(index).toLowerCase() : ''
}

export function isStudioCanvasExternalFileDrag(types: ArrayLike<string> | null | undefined): boolean {
  if (!types) return false
  if (types.length === 0) return true
  for (let index = 0; index < types.length; index += 1) {
    const type = types[index]
    if (type === 'Files' || type === 'application/x-moz-file') return true
  }
  return false
}

export function resolveStudioCanvasDropFileKind(file: File): StudioCanvasDropFileKind | null {
  if (file.type.startsWith('image/')) return 'image'
  if (file.type.startsWith('video/')) return 'video'
  if (file.type.startsWith('audio/')) return 'voice'
  const extension = fileExtension(file.name)
  if (file.type.startsWith('text/') || TEXT_EXTENSIONS.has(extension)) return 'text'
  if (VIDEO_EXTENSIONS.has(extension)) return 'video'
  if (IMAGE_EXTENSIONS.has(extension)) return 'image'
  if (AUDIO_EXTENSIONS.has(extension)) return 'voice'
  return null
}

export function studioCanvasFileImportBlockedReason(runtime: {
  canMutate: boolean
  role: CanvasProjectRole | null
  collaborationError: string | null
} | null | undefined): string | null {
  if (!runtime || runtime.canMutate) return null
  if (runtime.role === 'VIEWER') return '当前账号只能查看画布'
  return runtime.collaborationError || (runtime.role
    ? '画布尚未连接，暂时不能导入素材'
    : '画布权限尚未确认，暂时不能导入素材')
}

export function studioCanvasDropKindToNodeKind(kind: StudioCanvasDropFileKind): StudioNodeKind {
  return kind === 'voice' ? 'voice' : kind
}

function dropFileTitle(file: File, nodeKind: StudioNodeKind): string {
  const trimmed = file.name.replace(/\.[^.]+$/, '').trim()
  return trimmed || STUDIO_NODE_META[nodeKind].label
}

export type StudioCanvasDropImport = Partial<StudioNodeData> & {
  title: string
  localPreviewUrl?: string
  finalizeUpload: () => Promise<Partial<StudioNodeData>>
}

type CanvasDropUploader = (file: File, mediaType: 'IMAGE' | 'VIDEO' | 'AUDIO') => Promise<{ resourceUrl: string; resourceId: string | number }>

export function importStudioCanvasDropFile(
  file: File,
  canvasUploader?: CanvasDropUploader
): StudioCanvasDropImport | null {
  const dropKind = resolveStudioCanvasDropFileKind(file)
  if (!dropKind) return null

  const nodeKind = studioCanvasDropKindToNodeKind(dropKind)
  const title = dropFileTitle(file, nodeKind)

  if (dropKind !== 'text') {
    const localPreviewUrl = createTrackedObjectUrl(file)
    const mediaKind = dropKind === 'voice' ? 'audio' as const : dropKind
    return {
      title,
      status: 'generating',
      canvasTransient: true,
      mediaUrl: localPreviewUrl,
      mediaKind,
      ...(dropKind === 'image' || dropKind === 'video' ? { composerHidden: true } : {}),
      resultSummary: '正在导入素材',
      localPreviewUrl,
      finalizeUpload: async () => {
        const aspectRatio = dropKind === 'voice' ? null : await readMediaFileAspectRatio(file)
        const resource = canvasUploader
          ? await canvasUploader(file, dropKind === 'voice' ? 'AUDIO' : dropKind === 'image' ? 'IMAGE' : 'VIDEO')
          : null
        const mediaUrl = canvasUploader ? resource?.resourceUrl : dropKind === 'image'
            ? await uploadImageToOssWithToast(file)
            : dropKind === 'video' ? await uploadVideoToOssWithToast(file) : await uploadAudioToOssWithToast(file)
        if (!mediaUrl) throw new Error('素材上传未返回有效地址，请重新选择文件')
        return {
          mediaUrl, mediaKind, mediaAspectRatio: aspectRatio ?? undefined,
          ...(resource ? { canvasResourceIds: [String(resource.resourceId)], canvasPrimaryResourceId: String(resource.resourceId) } : {})
        }
      }
    }
  }

  if (file.size > 2 * 1024 * 1024) {
    throw new Error('文本文件不能超过 2MB')
  }
  return {
    title,
    status: 'generating',
    canvasTransient: true,
    mediaKind: 'text',
    resultSummary: '正在读取文本',
    finalizeUpload: async () => {
      const content = (await file.text()).trim()
      if (!content) throw new Error('文本文件没有可导入的内容')
      return { documentContent: content, mediaKind: 'text' }
    }
  }
}

export function revokeDropLocalPreview(url: string | undefined) {
  if (url) revokeObjectUrl(url)
}
