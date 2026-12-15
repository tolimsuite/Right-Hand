import type {MessageParams} from '@/locales'
import {localeMessageValues} from '@/locales/locale-values'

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
    [MEDIA_SOURCE.VIDEO_FRAME]: 'components.steps.media-source.video-frame'
}

const LEGACY_SOURCE_ALIASES: Record<string, string> = {}
for (const [source, key] of Object.entries(SOURCE_LABEL_KEYS)) {
    for (const value of localeMessageValues(key)) LEGACY_SOURCE_ALIASES[value] = source
}

const LIBRARY_SOURCES = new Set([
    MEDIA_SOURCE.ASSET_LIBRARY,
    MEDIA_SOURCE.RESOURCE_LIBRARY,
    ...localeMessageValues(SOURCE_LABEL_KEYS[MEDIA_SOURCE.ASSET_LIBRARY]),
    ...localeMessageValues(SOURCE_LABEL_KEYS[MEDIA_SOURCE.RESOURCE_LIBRARY])
])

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
