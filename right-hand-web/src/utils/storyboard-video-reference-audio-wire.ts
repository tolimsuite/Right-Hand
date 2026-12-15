import {collectReferenceAudioIds, type ReferenceMediaItem} from '@/utils/reference-media-item'
import {collectPromptAudioAssetsFromMedia, type PromptAssetItem} from '@/utils/storyboard-prompt-asset-ref'
import {appendAudioPlaceholderIfMissing, removeAudioPlaceholderByName} from '@/utils/storyboard-prompt-audio-ref'

export function isAudioMediaItem(item: unknown): item is ReferenceMediaItem {
    const x = item as ReferenceMediaItem
    return x?.kind === 'audio' || x?.audioSource === 'voice_sample' || x?.audioSource === 'upload'
}

export function isVideoMediaItem(item: unknown): item is ReferenceMediaItem {
    const x = item as ReferenceMediaItem
    return x?.kind === 'video' || Number(x?.referenceVideoRecordId) > 0
}

export function referenceAudioIdentityKey(a: ReferenceMediaItem): string {
    return String(a.referenceAudioId || a.id || a.url || a.name || '')
}

export function splitReferenceConfirmItems(items: unknown[]): {
    images: any[]
    audios: ReferenceMediaItem[]
    videos: ReferenceMediaItem[]
} {
    const images: any[] = []
    const audios: ReferenceMediaItem[] = []
    const videos: ReferenceMediaItem[] = []
    for (const item of items || []) {
        if (isAudioMediaItem(item)) audios.push(item as ReferenceMediaItem)
        else if (isVideoMediaItem(item)) videos.push(item as ReferenceMediaItem)
        else images.push(item)
    }
    return {images, audios, videos}
}

export function mergeReferenceAudioLists(
    prev: ReferenceMediaItem[],
    next: ReferenceMediaItem[]
): ReferenceMediaItem[] {
    const out = [...(prev || [])]
    const seen = new Set(out.map(referenceAudioIdentityKey))
    for (const a of next || []) {
        const k = referenceAudioIdentityKey(a)
        if (!k || seen.has(k)) continue
        seen.add(k)
        out.push(a)
    }
    return out
}

export function collectNewlyAddedPromptAudioAssets(
    prev: ReferenceMediaItem[],
    merged: ReferenceMediaItem[]
): PromptAssetItem[] {
    const prevKeys = new Set(
        (prev || []).map(referenceAudioIdentityKey).filter(Boolean)
    )
    const all = collectPromptAudioAssetsFromMedia(merged || [])
    return all.filter((_, i) => {
        const media = merged[i]
        if (!media) return false
        const k = referenceAudioIdentityKey(media)
        return Boolean(k) && !prevKeys.has(k)
    })
}

export function syncAudioPlaceholdersIntoPrompt(
    plain: string,
    audios: ReferenceMediaItem[]
): string {
    let next = String(plain || '')
    for (const a of audios || []) {
        if (a.kind !== 'audio') continue
        next = appendAudioPlaceholderIfMissing(next, a.name)
    }
    return next
}

export function removeAudioFromPromptAndList(
    plain: string,
    audios: ReferenceMediaItem[],
    index: number
): { plain: string; audios: ReferenceMediaItem[] } {
    const target = audios[index]
    if (!target) return {plain, audios}
    const nextAudios = audios.filter((_, i) => i !== index)
    return {
        plain: removeAudioPlaceholderByName(plain, target.name),
        audios: nextAudios
    }
}

export function buildGenerateReferenceAudioFields(audios: ReferenceMediaItem[]): {
    referenceAudioIds?: number[]
} {
    const ids = collectReferenceAudioIds(audios)
    return ids.length ? {referenceAudioIds: ids} : {}
}
