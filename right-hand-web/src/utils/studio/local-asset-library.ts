import {i18n, translate as translateGlobal} from '@/locales'

export type AssetKind = 'text' | 'image' | 'video' | 'audio' | 'model' | 'entity'

export type AssetCategory = 'character' | 'environment' | 'prop' | 'material' | 'other'

export type AssetStatus = 'draft' | 'review' | 'confirmed' | 'archived'

type AssetBase<T extends AssetKind> = {
    id: string
    kind: T
    title: string
    coverUrl: string
    tags: string[]
    folderId?: string
    category?: AssetCategory
    status?: AssetStatus
    source?: string
    note?: string
    createdAt: string
    updatedAt: string
}

export type TextAsset = AssetBase<'text'> & {data: {content: string}}

export type ImageAsset = AssetBase<'image'> & {
    data: {dataUrl: string; storageKey?: string; width: number; height: number; bytes: number; mimeType: string}
}

export type VideoAsset = AssetBase<'video'> & {
    data: {
        url: string
        storageKey?: string
        width: number
        height: number
        durationMs?: number
        hasAudio?: boolean
        bytes: number
        mimeType: string
    }
}

export type AudioAsset = AssetBase<'audio'> & {
    data: {url: string; storageKey?: string; durationMs?: number; bytes: number; mimeType: string}
}

export type ModelAsset = AssetBase<'model'> & {
    data: {url: string; storageKey?: string; bytes: number; mimeType: string; fileName: string}
}

export type EntityAsset = AssetBase<'entity'> & {
    data: {
        definition: Record<string, unknown>
        version?: number
        coverStorageKey?: string
        voiceName?: string
        voiceSampleStorageKey?: string
        visualStatus?: string
        voiceStatus?: string
    }
}

export type Asset = TextAsset | ImageAsset | VideoAsset | AudioAsset | ModelAsset | EntityAsset

export type LibraryAsset = Asset

export interface LocalAssetFolder {
    id: string
    name: string
    createdAt: string
}

export interface LocalAssetLibrary {
    version: 1
    assets: Asset[]
    folders: LocalAssetFolder[]
}

export const LOCAL_ASSET_LIBRARY_STORAGE_KEY = 'right_hand:local_assets:v1'

export const ASSET_CATEGORIES: readonly AssetCategory[] = ['character', 'environment', 'prop', 'material', 'other']

export const ASSET_CATEGORY_LABELS: Record<AssetCategory, string> = {
    get character() {
        return translateGlobal('components.utils.studio.local-asset-library.f07d3c17')
    },
    get environment() {
        return translateGlobal('components.utils.studio.local-asset-library.9b3f6f21')
    },
    get prop() {
        return translateGlobal('components.utils.studio.local-asset-library.fc405cb4')
    },
    get material() {
        return translateGlobal('components.utils.studio.local-asset-library.87108ca8')
    },
    get other() {
        return translateGlobal('components.utils.studio.local-asset-library.aa90484c')
    }
}

export const ASSET_CATEGORY_OPTIONS = ASSET_CATEGORIES.map((value) => ({
    value,
    get label() {
        return ASSET_CATEGORY_LABELS[value]
    }
}))

export const LOCAL_ASSET_KIND_OPTIONS: Array<{value: AssetKind | 'all'; label: string}> = [
    {
        value: 'all',
        get label() {
            return translateGlobal('components.utils.studio.local-asset-library.a163379e')
        }
    },
    {
        value: 'text',
        get label() {
            return translateGlobal('components.utils.studio.local-asset-library.2a405997')
        }
    },
    {
        value: 'image',
        get label() {
            return translateGlobal('components.utils.studio.local-asset-library.1f7ddfb7')
        }
    },
    {
        value: 'video',
        get label() {
            return translateGlobal('components.utils.studio.local-asset-library.f0387568')
        }
    },
    {
        value: 'audio',
        get label() {
            return translateGlobal('components.utils.studio.local-asset-library.4ff8df03')
        }
    },
    {
        value: 'model',
        get label() {
            return translateGlobal('components.utils.studio.local-asset-library.17775bee')
        }
    },
    {
        value: 'entity',
        get label() {
            return translateGlobal('components.utils.studio.local-asset-library.9f84498e')
        }
    }
]

export const LOCAL_ASSET_KIND_LABELS: Record<AssetKind, string> = {
    get text() {
        return translateGlobal('components.utils.studio.local-asset-library.2a405997')
    },
    get image() {
        return translateGlobal('components.utils.studio.local-asset-library.1f7ddfb7')
    },
    get video() {
        return translateGlobal('components.utils.studio.local-asset-library.f0387568')
    },
    get audio() {
        return translateGlobal('components.utils.studio.local-asset-library.4ff8df03')
    },
    get model() {
        return translateGlobal('components.utils.studio.local-asset-library.17775bee')
    },
    get entity() {
        return translateGlobal('components.utils.studio.local-asset-library.9f84498e')
    }
}

const KINDS: readonly AssetKind[] = ['text', 'image', 'video', 'audio', 'model', 'entity']
const STATUSES: readonly AssetStatus[] = ['draft', 'review', 'confirmed', 'archived']

export function createEmptyLocalAssetLibrary(): LocalAssetLibrary {
    return {version: 1, assets: [], folders: []}
}

function isKind(value: unknown): value is AssetKind {
    return typeof value === 'string' && (KINDS as readonly string[]).includes(value)
}

function isCategory(value: unknown): value is AssetCategory {
    return typeof value === 'string' && (ASSET_CATEGORIES as readonly string[]).includes(value)
}

function textOf(value: unknown): string {
    return typeof value === 'string' ? value : ''
}

function numberOf(value: unknown): number {
    return typeof value === 'number' && Number.isFinite(value) ? value : 0
}

function normalizeData(kind: AssetKind, raw: unknown): Asset['data'] {
    const data = raw && typeof raw === 'object' ? (raw as Record<string, unknown>) : {}
    if (kind === 'text') return {content: textOf(data.content)}
    if (kind === 'image') {
        return {
            dataUrl: textOf(data.dataUrl),
            ...(typeof data.storageKey === 'string' ? {storageKey: data.storageKey} : {}),
            width: numberOf(data.width),
            height: numberOf(data.height),
            bytes: numberOf(data.bytes),
            mimeType: textOf(data.mimeType) || 'image/*'
        }
    }
    if (kind === 'video') {
        const durationMs = numberOf(data.durationMs)
        return {
            url: textOf(data.url),
            ...(typeof data.storageKey === 'string' ? {storageKey: data.storageKey} : {}),
            width: numberOf(data.width),
            height: numberOf(data.height),
            ...(durationMs > 0 ? {durationMs} : {}),
            ...(typeof data.hasAudio === 'boolean' ? {hasAudio: data.hasAudio} : {}),
            bytes: numberOf(data.bytes),
            mimeType: textOf(data.mimeType) || 'video/*'
        }
    }
    if (kind === 'audio') {
        const durationMs = numberOf(data.durationMs)
        return {
            url: textOf(data.url),
            ...(typeof data.storageKey === 'string' ? {storageKey: data.storageKey} : {}),
            ...(durationMs > 0 ? {durationMs} : {}),
            bytes: numberOf(data.bytes),
            mimeType: textOf(data.mimeType) || 'audio/*'
        }
    }
    if (kind === 'model') {
        return {
            url: textOf(data.url),
            ...(typeof data.storageKey === 'string' ? {storageKey: data.storageKey} : {}),
            bytes: numberOf(data.bytes),
            mimeType: textOf(data.mimeType) || 'application/octet-stream',
            fileName: textOf(data.fileName)
        }
    }
    const definition =
        data.definition && typeof data.definition === 'object' ? (data.definition as Record<string, unknown>) : {}
    return {
        definition,
        ...(numberOf(data.version) > 0 ? {version: numberOf(data.version)} : {}),
        ...(typeof data.coverStorageKey === 'string' ? {coverStorageKey: data.coverStorageKey} : {}),
        ...(typeof data.voiceName === 'string' ? {voiceName: data.voiceName} : {}),
        ...(typeof data.voiceSampleStorageKey === 'string' ? {voiceSampleStorageKey: data.voiceSampleStorageKey} : {}),
        ...(typeof data.visualStatus === 'string' ? {visualStatus: data.visualStatus} : {}),
        ...(typeof data.voiceStatus === 'string' ? {voiceStatus: data.voiceStatus} : {})
    }
}

function legacyData(kind: AssetKind, raw: Record<string, unknown>): unknown {
    if (kind === 'text') return {content: textOf(raw.content)}
    if (kind === 'entity') return {definition: {}}
    if (kind === 'image') {
        return {
            dataUrl: textOf(raw.mediaUrl),
            width: numberOf(raw.width),
            height: numberOf(raw.height),
            bytes: numberOf(raw.bytes),
            mimeType: textOf(raw.mimeType) || 'image/*'
        }
    }
    if (kind === 'video') {
        return {
            url: textOf(raw.mediaUrl),
            width: numberOf(raw.width),
            height: numberOf(raw.height),
            ...(numberOf(raw.durationMs) > 0 ? {durationMs: numberOf(raw.durationMs)} : {}),
            bytes: numberOf(raw.bytes),
            mimeType: textOf(raw.mimeType) || 'video/*'
        }
    }
    if (kind === 'audio') {
        return {
            url: textOf(raw.mediaUrl),
            ...(numberOf(raw.durationMs) > 0 ? {durationMs: numberOf(raw.durationMs)} : {}),
            bytes: numberOf(raw.bytes),
            mimeType: textOf(raw.mimeType) || 'audio/*'
        }
    }
    return {
        url: textOf(raw.mediaUrl),
        bytes: numberOf(raw.bytes),
        mimeType: textOf(raw.mimeType) || 'application/octet-stream',
        fileName: textOf(raw.fileName)
    }
}

function normalizeAsset(value: unknown): Asset | null {
    if (!value || typeof value !== 'object') return null
    const raw = value as Record<string, unknown>
    if (typeof raw.id !== 'string' || !raw.id.trim()) return null
    if (!isKind(raw.kind)) return null
    if (typeof raw.title !== 'string' || !raw.title.trim()) return null
    const rawStatus = raw.status
    const status: AssetStatus =
        rawStatus === 'archived'
            ? 'archived'
            : typeof rawStatus === 'string' && (STATUSES as readonly string[]).includes(rawStatus)
              ? (rawStatus as AssetStatus)
              : 'confirmed'
    const base = {
        id: raw.id,
        title: raw.title.trim(),
        coverUrl: textOf(raw.coverUrl),
        tags: Array.isArray(raw.tags)
            ? raw.tags.filter((tag): tag is string => typeof tag === 'string' && tag.trim().length > 0)
            : [],
        ...(typeof raw.folderId === 'string' && raw.folderId.trim() ? {folderId: raw.folderId} : {}),
        category: isCategory(raw.category) ? raw.category : 'material',
        status,
        source:
            typeof raw.source === 'string' && raw.source.trim()
                ? raw.source.trim()
                : translateGlobal('components.utils.studio.local-asset-library.1a84034b'),
        ...(typeof raw.note === 'string' ? {note: raw.note} : {}),
        createdAt: typeof raw.createdAt === 'string' ? raw.createdAt : new Date(0).toISOString(),
        updatedAt: typeof raw.updatedAt === 'string' ? raw.updatedAt : new Date(0).toISOString()
    }
    const rawData = raw.data && typeof raw.data === 'object' ? raw.data : legacyData(raw.kind, raw)
    const data = normalizeData(raw.kind, rawData)
    return {...base, kind: raw.kind, data} as Asset
}

function normalizeFolder(value: unknown): LocalAssetFolder | null {
    if (!value || typeof value !== 'object') return null
    const raw = value as Record<string, unknown>
    if (typeof raw.id !== 'string' || !raw.id.trim()) return null
    if (typeof raw.name !== 'string' || !raw.name.trim()) return null
    return {
        id: raw.id,
        name: raw.name.trim(),
        createdAt: typeof raw.createdAt === 'string' ? raw.createdAt : new Date(0).toISOString()
    }
}

export function readLocalAssetLibrary(storage: Storage): LocalAssetLibrary {
    try {
        const raw = storage.getItem(LOCAL_ASSET_LIBRARY_STORAGE_KEY)
        if (!raw) return createEmptyLocalAssetLibrary()
        const parsed = JSON.parse(raw) as Record<string, unknown> | null
        if (!parsed || parsed.version !== 1) return createEmptyLocalAssetLibrary()
        const assets = Array.isArray(parsed.assets)
            ? parsed.assets.flatMap((item) => {
                  const asset = normalizeAsset(item)
                  return asset ? [asset] : []
              })
            : []
        const folders = Array.isArray(parsed.folders)
            ? parsed.folders.flatMap((item) => {
                  const folder = normalizeFolder(item)
                  return folder ? [folder] : []
              })
            : []
        return {version: 1, assets, folders}
    } catch {
        return createEmptyLocalAssetLibrary()
    }
}

export function writeLocalAssetLibrary(storage: Storage, library: LocalAssetLibrary): void {
    try {
        storage.setItem(LOCAL_ASSET_LIBRARY_STORAGE_KEY, JSON.stringify(library))
    } catch {
        throw new Error(translateGlobal('components.utils.studio.local-asset-library.b9d6790c'))
    }
}

export function localAssetSearchText(asset: Asset): string {
    const body =
        asset.kind === 'text'
            ? asset.data.content
            : asset.kind === 'entity'
              ? JSON.stringify(asset.data.definition)
              : asset.kind === 'image'
                ? asset.data.mimeType
                : asset.kind === 'model'
                  ? `${asset.data.fileName} ${asset.data.mimeType}`
                  : asset.data.mimeType
    return [
        asset.title,
        body,
        asset.note ?? '',
        asset.source ?? '',
        ASSET_CATEGORY_LABELS[asset.category ?? 'material'],
        LOCAL_ASSET_KIND_LABELS[asset.kind],
        asset.tags.join(' ')
    ]
        .join(' ')
        .toLowerCase()
}

export function formatLocalAssetBytes(bytes: number): string {
    if (!Number.isFinite(bytes) || bytes <= 0) return '0 B'
    if (bytes < 1024) return `${Math.round(bytes)} B`
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}

export function createLocalAssetId(prefix: string): string {
    const value =
        typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'
            ? crypto.randomUUID()
            : `${Date.now().toString(36)}-${Math.random().toString(36).slice(2)}`
    return `${prefix}-${value}`
}

export function formatLocalAssetTime(value: string): string {
    const date = new Date(value)
    if (!Number.isFinite(date.getTime())) return ''
    return i18n.formatDate(date, {month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hour12: false})
}

export function assetMediaUrl(asset: Asset): string {
    if (asset.kind === 'image') return asset.data.dataUrl || asset.coverUrl
    if (asset.kind === 'video' || asset.kind === 'audio' || asset.kind === 'model')
        return asset.data.url || asset.coverUrl
    return asset.coverUrl
}

export function assetBytes(asset: Asset): number {
    if (asset.kind === 'text') return asset.data.content.length
    if (asset.kind === 'entity') return 0
    return asset.data.bytes
}
