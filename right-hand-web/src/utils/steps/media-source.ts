import type {MessageParams} from '@/locales'

type Translate = (key: string, params?: MessageParams) => string

export const MEDIA_SOURCE = {
    UPLOAD: 'upload',
    ASSET_LIBRARY: 'official-asset-library',
    RESOURCE_LIBRARY: 'official-resource-library',
    SCENE_LINK: 'official-scene-link',
    GENERATED: 'ai-generated',
    VIDEO_FRAME: 'official-video-frame'
} as const

const SOURCE_LABEL_KEYS: Record<string, string> = {
    [MEDIA_SOURCE.UPLOAD]: 'components.steps.media-source.upload',
    [MEDIA_SOURCE.ASSET_LIBRARY]: 'components.steps.media-source.asset-library',
    [MEDIA_SOURCE.RESOURCE_LIBRARY]: 'components.steps.media-source.resource-library',
    [MEDIA_SOURCE.SCENE_LINK]: 'components.steps.media-source.scene-link',
    [MEDIA_SOURCE.GENERATED]: 'components.steps.media-source.generated',
    [MEDIA_SOURCE.VIDEO_FRAME]: 'components.steps.media-source.video-frame',
    '\u672c\u5730\u4e0a\u4f20': 'components.steps.media-source.upload',
    '\u8d44\u4ea7\u5e93\u5bfc\u5165': 'components.steps.media-source.asset-library',
    '\u8d44\u6e90\u5e93\u5bfc\u5165': 'components.steps.media-source.resource-library',
    '\u573a\u666f\u5173\u8054': 'components.steps.media-source.scene-link',
    '\u751f\u6210\u8bb0\u5f55': 'components.steps.media-source.generated',
    '\u89c6\u9891\u5e27': 'components.steps.media-source.video-frame'
}

const LIBRARY_SOURCES = new Set([
    MEDIA_SOURCE.ASSET_LIBRARY,
    MEDIA_SOURCE.RESOURCE_LIBRARY,
    '\u8d44\u4ea7\u5e93\u5bfc\u5165',
    '\u8d44\u6e90\u5e93\u5bfc\u5165'
])

const LEGACY_SOURCE_ALIASES: Record<string, string> = {
    '\u672c\u5730\u4e0a\u4f20': MEDIA_SOURCE.UPLOAD,
    '\u8d44\u4ea7\u5e93\u5bfc\u5165': MEDIA_SOURCE.ASSET_LIBRARY,
    '\u8d44\u6e90\u5e93\u5bfc\u5165': MEDIA_SOURCE.RESOURCE_LIBRARY,
    '\u573a\u666f\u5173\u8054': MEDIA_SOURCE.SCENE_LINK,
    '\u751f\u6210\u8bb0\u5f55': MEDIA_SOURCE.GENERATED,
    '\u89c6\u9891\u5e27': MEDIA_SOURCE.VIDEO_FRAME
}

export function normalizeMediaSource(source: string | null | undefined): string {
    const raw = String(source ?? '').trim()
    return LEGACY_SOURCE_ALIASES[raw] ?? raw
}

export function resolveMediaSourceLabel(
    source: string | null | undefined,
    translate: Translate
): string {
    const raw = normalizeMediaSource(source)
    if (!raw) return ''
    const key = SOURCE_LABEL_KEYS[raw] ?? SOURCE_LABEL_KEYS[raw.toLowerCase()]
    return key ? translate(key) : raw
}

export function isLibraryMediaSource(source: string | null | undefined): boolean {
    const raw = String(source ?? '').trim()
    return LIBRARY_SOURCES.has(raw) || LIBRARY_SOURCES.has(raw.toLowerCase())
}
