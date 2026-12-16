import {translate as translateGlobal} from '@/locales'
import {promptAudioNamePrefix, promptAudioNamePrefixes} from './storyboard-prompt-protocol'

export type ReferenceMediaKind = 'image' | 'audio' | 'video'
export type ReferenceAudioSource = 'voice_sample' | 'upload'

export interface ReferenceMediaItem {
    kind: ReferenceMediaKind
    name: string
    url?: string
    referenceAudioId?: number
    audioSource?: ReferenceAudioSource
    durationMs?: number
    audioFormat?: string
    referenceVideoRecordId?: number
    durationSeconds?: number
    id?: string | number
    thumbnail?: string
    title?: string
    source?: string
}

export function isReferenceAudioItem(item: ReferenceMediaItem | null | undefined): boolean {
    return item?.kind === 'audio'
}

export function isReferenceVideoItem(item: ReferenceMediaItem | null | undefined): boolean {
    return item?.kind === 'video'
}

export function collectReferenceVideoRecordIds(items: ReferenceMediaItem[] | null | undefined): number[] {
    if (!Array.isArray(items) || !items.length) return []
    const ids: number[] = []
    const seen = new Set<number>()
    for (const item of items) {
        if (item?.kind !== 'video') continue
        const id = Number(item.referenceVideoRecordId)
        if (!Number.isFinite(id) || id <= 0 || seen.has(id)) continue
        seen.add(id)
        ids.push(id)
    }
    return ids
}

export function collectReferenceAudioIds(items: ReferenceMediaItem[] | null | undefined): number[] {
    if (!Array.isArray(items) || !items.length) return []
    const ids: number[] = []
    const seen = new Set<number>()
    for (const item of items) {
        if (item?.kind !== 'audio' || item.audioSource !== 'upload') continue
        const id = Number(item.referenceAudioId)
        if (!Number.isFinite(id) || id <= 0 || seen.has(id)) continue
        seen.add(id)
        ids.push(id)
    }
    return ids
}

export function fromOfficialVoice(opts: {
    name: string
    previewUrl: string
    avatarUrl?: string
    voiceLibraryId?: number
    durationMs?: number
}): ReferenceMediaItem {
    const name =
        String(opts.name || '').trim() || translateGlobal('components.supporting.utils.reference.media.item.d7571f1e')
    const avatar = String(opts.avatarUrl || '').trim()
    return {
        kind: 'audio',
        name,
        title: name,
        url: String(opts.previewUrl || '').trim() || undefined,
        thumbnail: avatar || undefined,
        audioSource: 'voice_sample',
        id: opts.voiceLibraryId != null ? `voice-${opts.voiceLibraryId}` : `voice-${name}`,
        durationMs: opts.durationMs,
        audioFormat: undefined
    }
}

export function fromUploadedReferenceAudio(opts: {
    id: number
    audioName: string
    audioUrl: string
    durationMs?: number | null
    audioFormat?: string | null
}): ReferenceMediaItem {
    const name =
        String(opts.audioName || '').trim() ||
        translateGlobal('components.supporting.utils.reference.media.item.9499869f', {p0: opts.id ?? ''})
    return {
        kind: 'audio',
        name,
        title: name,
        url: String(opts.audioUrl || '').trim() || undefined,
        referenceAudioId: Number(opts.id),
        audioSource: 'upload',
        id: `upload-${opts.id}`,
        durationMs: opts.durationMs != null ? Number(opts.durationMs) : undefined,
        audioFormat: opts.audioFormat ? String(opts.audioFormat).toLowerCase() : undefined
    }
}

export function audioPlaceholderName(displayName: string): string {
    const raw = String(displayName || '').trim()
    if (!raw) {
        return `${promptAudioNamePrefix()}${translateGlobal('components.supporting.utils.reference.media.item.4bf748a2')}`
    }
    if (promptAudioNamePrefixes().some((prefix) => raw.startsWith(prefix))) return raw
    return `${promptAudioNamePrefix()}${raw}`
}
