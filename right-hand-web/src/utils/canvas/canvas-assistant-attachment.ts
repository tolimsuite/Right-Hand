import {translate as translateGlobal} from '@/locales'
import {isImageAsset, isScriptAsset, isVideoAsset} from '@/components/steps/import-script/import-script-modal-state'
import type {NodeKind as StudioNodeKind} from '@/types'

export type CanvasAssistantAttachmentAsset = {
    id?: string | number
    name?: string
    title?: string
    canvasNodeId?: string
    canvasObjectVersion?: number
    url?: string
    content?: string
    importSource?: string
    categoryCode?: string
    raw?: Record<string, unknown>
    [key: string]: unknown
}
export type CanvasAssistantAttachment = File | CanvasAssistantAttachmentAsset
export type CanvasAssistantAttachmentKind = Extract<StudioNodeKind, 'text' | 'image' | 'video'>

export function canvasAssistantAttachmentKind(item: CanvasAssistantAttachment): CanvasAssistantAttachmentKind {
    if (item instanceof File) {
        if (!item.size)
            throw new Error(translateGlobal('components.supporting.utils.canvas.canvas.assistant.attachment.f980257c'))
        if (/\.(txt|md|docx|pdf)$/i.test(item.name)) {
            if (item.size > 10 * 1024 * 1024)
                throw new Error(
                    translateGlobal('components.supporting.utils.canvas.canvas.assistant.attachment.fdd68b0d')
                )
            return 'text'
        }
        if (item.type.startsWith('image/') || /\.(png|jpe?g|webp|gif|bmp)$/i.test(item.name)) return 'image'
        if (item.type.startsWith('video/') || /\.(mp4|webm|mov|avi|mkv|m4v)$/i.test(item.name)) return 'video'
        throw new Error(translateGlobal('components.supporting.utils.canvas.canvas.assistant.attachment.12e5bc32'))
    }
    if (isVideoAsset(item)) return 'video'
    if (isImageAsset(item)) return 'image'
    if (isScriptAsset(item)) return 'text'
    throw new Error(translateGlobal('components.supporting.utils.canvas.canvas.assistant.attachment.3085c1e4'))
}

export function canvasAssistantLibraryAttachment(item: CanvasAssistantAttachmentAsset): CanvasAssistantAttachmentAsset {
    const kind = canvasAssistantAttachmentKind(item)
    const id = String(item.raw?.id ?? item.id ?? '')
    const categoryCode = String(item.raw?.categoryCode || item.categoryCode || '').trim()
    if (!/^[1-9][0-9]{0,18}$/.test(id) || BigInt(id) > 9223372036854775807n)
        throw new Error(translateGlobal('components.supporting.utils.canvas.canvas.assistant.attachment.34b1c4e4'))
    if (!['OFFICIAL_ASSET', 'ASSET_CENTER'].includes(String(item.importSource)))
        throw new Error(translateGlobal('components.supporting.utils.canvas.canvas.assistant.attachment.7a5a9780'))
    if (item.importSource === 'ASSET_CENTER' && !categoryCode)
        throw new Error(translateGlobal('components.supporting.utils.canvas.canvas.assistant.attachment.8c19b251'))
    return {
        id,
        categoryCode,
        importSource: item.importSource,
        name: item.name || item.title,
        type: kind,
        url: kind === 'image' ? String(item.url || item.thumbnail || '') : undefined,
        content: kind === 'text' && item.importSource === 'OFFICIAL_ASSET' ? item.content : undefined
    }
}
