import {translate as translateGlobal} from '@/locales'
import {STUDIO_NODE_META} from './catalog'
import type {CanvasProjectRole} from '@/types/canvas-api'
import type {NodeData, NodeKind} from '@/types'
import {createTrackedObjectUrl, revokeObjectUrl} from '@/utils/object-url'
import {uploadAudioToOssWithToast, uploadImageToOssWithToast, uploadVideoToOssWithToast} from '@/utils/oss-upload'
import {readMediaFileAspectRatio} from '@/utils/studio/media-file-aspect'

export type CanvasDropFileKind = 'image' | 'video' | 'voice' | 'text'

const TEXT_EXTENSIONS = new Set(['.txt', '.md', '.markdown'])
const IMAGE_EXTENSIONS = new Set(['.jpg', '.jpeg', '.png', '.gif', '.webp', '.bmp', '.svg', '.avif', '.heic', '.heif'])
const VIDEO_EXTENSIONS = new Set(['.mp4', '.webm', '.mov', '.m4v', '.mkv', '.avi'])
const AUDIO_EXTENSIONS = new Set(['.mp3', '.wav', '.m4a', '.aac', '.ogg', '.flac', '.webm'])

function fileExtension(name: string): string {
    const index = name.lastIndexOf('.')
    return index >= 0 ? name.slice(index).toLowerCase() : ''
}

export function isCanvasExternalFileDrag(types: ArrayLike<string> | null | undefined): boolean {
    if (!types) return false
    if (types.length === 0) return true
    for (let index = 0; index < types.length; index += 1) {
        const type = types[index]
        if (type === 'Files' || type === 'application/x-moz-file') return true
    }
    return false
}

export function resolveCanvasDropFileKind(file: File): CanvasDropFileKind | null {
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

export function canvasFileImportBlockedReason(
    runtime:
        | {
              canMutate: boolean
              role: CanvasProjectRole | null
              collaborationError: string | null
          }
        | null
        | undefined
): string | null {
    if (!runtime || runtime.canMutate) return null
    if (runtime.role === 'VIEWER') return translateGlobal('components.utils.studio.canvas.file.drop.e1e2faed')
    return (
        runtime.collaborationError ||
        (runtime.role
            ? translateGlobal('components.utils.studio.canvas.file.drop.71ce7e30')
            : translateGlobal('components.utils.studio.canvas.file.drop.91f10586'))
    )
}

export function canvasDropKindToNodeKind(kind: CanvasDropFileKind): NodeKind {
    return kind === 'voice' ? 'voice' : kind
}

function dropFileTitle(file: File, nodeKind: NodeKind): string {
    const trimmed = file.name.replace(/\.[^.]+$/, '').trim()
    return trimmed || STUDIO_NODE_META[nodeKind].label
}

export type CanvasDropImport = Partial<NodeData> & {
    title: string
    localPreviewUrl?: string
    finalizeUpload: () => Promise<Partial<NodeData>>
}

type CanvasDropUploader = (
    file: File,
    mediaType: 'IMAGE' | 'VIDEO' | 'AUDIO'
) => Promise<{
    resourceUrl: string
    resourceId: string | number
}>

export function importCanvasDropFile(file: File, canvasUploader?: CanvasDropUploader): CanvasDropImport | null {
    const dropKind = resolveCanvasDropFileKind(file)
    if (!dropKind) return null

    const nodeKind = canvasDropKindToNodeKind(dropKind)
    const title = dropFileTitle(file, nodeKind)

    if (dropKind !== 'text') {
        const localPreviewUrl = createTrackedObjectUrl(file)
        const mediaKind = dropKind === 'voice' ? ('audio' as const) : dropKind
        return {
            title,
            status: 'generating',
            canvasTransient: true,
            mediaUrl: localPreviewUrl,
            mediaKind,
            ...(dropKind === 'image' || dropKind === 'video' ? {composerHidden: true} : {}),
            resultSummary: translateGlobal('components.utils.studio.canvas.file.drop.8619378b'),
            localPreviewUrl,
            finalizeUpload: async () => {
                const aspectRatio = dropKind === 'voice' ? null : await readMediaFileAspectRatio(file)
                const resource = canvasUploader
                    ? await canvasUploader(
                          file,
                          dropKind === 'voice' ? 'AUDIO' : dropKind === 'image' ? 'IMAGE' : 'VIDEO'
                      )
                    : null
                const mediaUrl = canvasUploader
                    ? resource?.resourceUrl
                    : dropKind === 'image'
                      ? await uploadImageToOssWithToast(file)
                      : dropKind === 'video'
                        ? await uploadVideoToOssWithToast(file)
                        : await uploadAudioToOssWithToast(file)
                if (!mediaUrl) throw new Error(translateGlobal('components.utils.studio.canvas.file.drop.0e675c7b'))
                return {
                    mediaUrl,
                    mediaKind,
                    mediaAspectRatio: aspectRatio ?? undefined,
                    ...(resource
                        ? {
                              canvasResourceIds: [String(resource.resourceId)],
                              canvasPrimaryResourceId: String(resource.resourceId)
                          }
                        : {})
                }
            }
        }
    }

    if (file.size > 2 * 1024 * 1024) {
        throw new Error(translateGlobal('components.utils.studio.canvas.file.drop.07c6f74b'))
    }
    return {
        title,
        status: 'generating',
        canvasTransient: true,
        mediaKind: 'text',
        resultSummary: translateGlobal('components.utils.studio.canvas.file.drop.85a085f2'),
        finalizeUpload: async () => {
            const content = (await file.text()).trim()
            if (!content) throw new Error(translateGlobal('components.utils.studio.canvas.file.drop.3c4bd4c7'))
            return {documentContent: content, mediaKind: 'text'}
        }
    }
}

export function revokeDropLocalPreview(url: string | undefined) {
    if (url) revokeObjectUrl(url)
}
