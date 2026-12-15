import {
    collectStoryboardPromptAssets,
    normalizePromptAssetPlaceholderName,
    type PromptAssetItem,
    promptAssetNamesMatch
} from '@/utils/storyboard-prompt-asset-ref'
import {ensureAudioNamePrefix} from '@/utils/storyboard-prompt-audio-ref'
import {promptPlaceholderRegex} from '@/utils/storyboard-prompt-protocol'

export type StripReferenceImage = {
    id?: string | number
    title?: string
    name?: string
    url?: string
    thumbnail?: string
}

export type StripReferenceAudio = StripReferenceImage & {
    referenceAudioId?: string | number
}

export type StripReferenceVideo = StripReferenceImage & {
    referenceVideoRecordId?: string | number
}

function stripAt(s: string): string {
    const t = String(s || '').trim()
    return t.startsWith('@') ? t.slice(1) : t
}

export function referenceImageIdentityKeys(img: StripReferenceImage): string[] {
    const keys: string[] = []
    const id = String(img?.id ?? '').trim()
    if (id) keys.push(`id:${id}`)
    const name = normalizePromptAssetPlaceholderName(img?.title || img?.name)
    if (name) keys.push(`name:${name}`)
    return keys
}

export function promptAssetIdentityKeys(asset: Pick<PromptAssetItem, 'assetId' | 'name'>): string[] {
    return referenceImageIdentityKeys({id: asset.assetId, name: asset.name})
}

export function extractPromptAssetRefIdentityKeysFromPlain(plain: string): Set<string> {
    const keys = new Set<string>()
    const text = String(plain || '')
    if (!text) return keys
    const re = promptPlaceholderRegex('image')
    let m: RegExpExecArray | null
    while ((m = re.exec(text))) {
        const name = stripAt(m[1] || '')
        if (name) keys.add(`name:${name}`)
    }
    return keys
}

export function extractPromptAssetRefIdentityKeysFromHtml(html: string): Set<string> {
    const keys = new Set<string>()
    if (!html) return keys
    if (typeof DOMParser !== 'undefined') {
        try {
            const doc = new DOMParser().parseFromString(`<div>${html}</div>`, 'text/html')
            doc.querySelectorAll('.scp-prompt-asset-ref').forEach((el) => {
                const node = el as HTMLElement
                const assetType = String(node.dataset.assetType || '').trim()
                if (assetType === 'audio' || assetType === 'video') return
                for (const k of referenceImageIdentityKeys({
                    id: node.dataset.assetId,
                    name: node.dataset.name
                })) {
                    keys.add(k)
                }
            })
        } catch {
        }
    }
    for (const k of extractPromptAssetRefIdentityKeysFromPlain(html)) {
        keys.add(k)
    }
    return keys
}

function normalizeAudioName(value: string): string {
    const raw = stripAt(String(value || '').trim())
    return raw ? ensureAudioNamePrefix(raw) : ''
}

export function referenceAudioIdentityKeys(audio: StripReferenceAudio): string[] {
    const keys: string[] = []
    const ids = [audio?.id, audio?.referenceAudioId]
        .map((value) => String(value ?? '').trim())
        .filter(Boolean)
    for (const id of new Set(ids)) keys.push(`audio-id:${id}`)
    const name = normalizeAudioName(String(audio?.title || audio?.name || ''))
    if (name) keys.push(`audio-name:${name}`)
    return keys
}

export function extractPromptAudioRefIdentityKeysFromHtml(html: string): Set<string> {
    const keys = new Set<string>()
    const source = String(html || '')
    if (!source) return keys

    if (typeof DOMParser !== 'undefined') {
        try {
            const doc = new DOMParser().parseFromString(`<div>${source}</div>`, 'text/html')
            doc.querySelectorAll('.scp-prompt-asset-ref').forEach((el) => {
                const node = el as HTMLElement
                if (String(node.dataset.assetType || '').trim() !== 'audio') return
                for (const key of referenceAudioIdentityKeys({
                    id: node.dataset.assetId,
                    name: node.dataset.name
                })) {
                    keys.add(key)
                }
            })
        } catch {
        }
    }

    const placeholderRe = promptPlaceholderRegex('audio')
    let match: RegExpExecArray | null
    while ((match = placeholderRe.exec(source))) {
        const name = normalizeAudioName(match[1] || '')
        if (name) keys.add(`audio-name:${name}`)
    }
    return keys
}

export function referenceVideoIdentityKeys(video: StripReferenceVideo): string[] {
    const keys: string[] = []
    const ids = [video?.id, video?.referenceVideoRecordId]
        .map((value) => String(value ?? '').replace(/^reference-video-/, '').trim())
        .filter(Boolean)
    for (const id of new Set(ids)) keys.push(`video-id:${id}`)
    const name = normalizePromptAssetPlaceholderName(video?.title || video?.name)
    if (name) keys.push(`video-name:${name}`)
    return keys
}

export function extractPromptVideoRefIdentityKeysFromHtml(html: string): Set<string> {
    const keys = new Set<string>()
    const source = String(html || '')
    if (!source) return keys
    if (typeof DOMParser !== 'undefined') {
        try {
            const doc = new DOMParser().parseFromString(`<div>${source}</div>`, 'text/html')
            doc.querySelectorAll('.scp-prompt-asset-ref').forEach((el) => {
                const node = el as HTMLElement
                if (String(node.dataset.assetType || '').trim() !== 'video') return
                for (const key of referenceVideoIdentityKeys({
                    id: node.dataset.assetId,
                    name: node.dataset.name
                })) {
                    keys.add(key)
                }
            })
        } catch {
        }
    }
    const placeholderRe = promptPlaceholderRegex('video')
    let match: RegExpExecArray | null
    while ((match = placeholderRe.exec(source))) {
        const name = normalizePromptAssetPlaceholderName(match[1] || '')
        if (name) keys.add(`video-name:${name}`)
    }
    return keys
}

export function diffIdentityKeySets(
    prev: Iterable<string>,
    next: Iterable<string>
): { added: string[]; removed: string[] } {
    const prevSet = prev instanceof Set ? prev : new Set(prev)
    const nextSet = next instanceof Set ? next : new Set(next)
    const added: string[] = []
    const removed: string[] = []
    for (const k of nextSet) {
        if (!prevSet.has(k)) added.push(k)
    }
    for (const k of prevSet) {
        if (!nextSet.has(k)) removed.push(k)
    }
    return {added, removed}
}

export function promptAssetItemKey(
    asset: Pick<PromptAssetItem, 'assetId' | 'name'> & Partial<Pick<PromptAssetItem, 'assetType'>>
): string {
    const mediaKind =
        asset.assetType === 'audio' ? 'audio' : asset.assetType === 'video' ? 'video' : 'image'
    const id = String(asset.assetId || '').trim()
    if (id) return `${mediaKind}:id:${id}`
    const name = normalizePromptAssetPlaceholderName(asset.name)
    return name ? `${mediaKind}:name:${name}` : ''
}

export function diffPromptAssetsByIdentity(
    prev: PromptAssetItem[],
    next: PromptAssetItem[]
): { added: PromptAssetItem[]; removed: PromptAssetItem[] } {
    const prevMap = new Map<string, PromptAssetItem>()
    for (const a of prev) {
        const k = promptAssetItemKey(a)
        if (k) prevMap.set(k, a)
    }
    const nextMap = new Map<string, PromptAssetItem>()
    for (const a of next) {
        const k = promptAssetItemKey(a)
        if (k) nextMap.set(k, a)
    }
    const added: PromptAssetItem[] = []
    const removed: PromptAssetItem[] = []
    for (const [k, a] of nextMap) {
        if (!prevMap.has(k)) added.push(a)
    }
    for (const [k, a] of prevMap) {
        if (!nextMap.has(k)) removed.push(a)
    }
    return {added, removed}
}

export function collectLocalStripImageAssets(
    sceneImages: unknown[],
    characterImages: unknown[],
    propImages: unknown[],
    otherImages: unknown[]
): PromptAssetItem[] {
    return collectStoryboardPromptAssets(
        sceneImages as any[],
        characterImages as any[],
        propImages as any[],
        otherImages as any[],
        1
    )
}

export function findStripIndexesMatchingIdentityKeys(
    images: StripReferenceImage[],
    identityKeys: Iterable<string>
): number[] {
    const keySet = identityKeys instanceof Set ? identityKeys : new Set(identityKeys)
    if (!keySet.size || !images.length) return []
    const hasStableIds = [...keySet].some((key) => key.startsWith('id:'))
    const indexes: number[] = []
    for (let i = 0; i < images.length; i++) {
        const imgKeys = referenceImageIdentityKeys(images[i]!)
        const comparableKeys = hasStableIds
            ? imgKeys.filter((key) => key.startsWith('id:'))
            : imgKeys
        if (comparableKeys.some((k) => keySet.has(k))) indexes.push(i)
    }
    return indexes.sort((a, b) => b - a)
}

export function stripImageIsReferencedInPrompt(
    img: StripReferenceImage,
    promptRefKeys: Set<string>
): boolean {
    const keys = referenceImageIdentityKeys(img)
    const idKeys = keys.filter((key) => key.startsWith('id:'))
    const promptHasStableIds = [...promptRefKeys].some((key) => key.startsWith('id:'))
    if (idKeys.length && promptHasStableIds) {
        return idKeys.some((key) => promptRefKeys.has(key))
    }
    return keys.some((key) => promptRefKeys.has(key))
}

export function findStripIndexesLostFromPrompt(opts: {
    images: StripReferenceImage[]
    prevKeys: Iterable<string>
    nextKeys: Iterable<string>
    promptIsEmpty?: boolean
}): number[] {
    const prevKeys = opts.prevKeys instanceof Set ? opts.prevKeys : new Set(opts.prevKeys)
    const nextKeys = opts.nextKeys instanceof Set ? opts.nextKeys : new Set(opts.nextKeys)
    if (!opts.images.length) return []
    const indexes: number[] = []
    for (let i = 0; i < opts.images.length; i++) {
        const img = opts.images[i]!
        const wasReferenced = stripImageIsReferencedInPrompt(img, prevKeys)
        if (!wasReferenced) continue
        if (stripImageIsReferencedInPrompt(img, nextKeys)) continue
        indexes.push(i)
    }
    return indexes.sort((a, b) => b - a)
}

export function findAudioIndexesLostFromPrompt(opts: {
    audios: StripReferenceAudio[]
    prevKeys: Iterable<string>
    nextKeys: Iterable<string>
    promptIsEmpty?: boolean
}): number[] {
    const prevKeys = opts.prevKeys instanceof Set ? opts.prevKeys : new Set(opts.prevKeys)
    const nextKeys = opts.nextKeys instanceof Set ? opts.nextKeys : new Set(opts.nextKeys)
    if (!opts.audios.length) return []

    const audioIsReferenced = (keys: string[], refKeys: Set<string>) => {
        const idKeys = keys.filter((key) => key.startsWith('audio-id:'))
        const promptHasStableIds = [...refKeys].some((key) => key.startsWith('audio-id:'))
        if (idKeys.length && promptHasStableIds) {
            return idKeys.some((key) => refKeys.has(key))
        }
        return keys.some((key) => refKeys.has(key))
    }

    const indexes: number[] = []
    for (let index = 0; index < opts.audios.length; index += 1) {
        const keys = referenceAudioIdentityKeys(opts.audios[index]!)
        if (!audioIsReferenced(keys, prevKeys)) continue
        if (audioIsReferenced(keys, nextKeys)) continue
        indexes.push(index)
    }
    return indexes.sort((a, b) => b - a)
}

export function findVideoIndexesLostFromPrompt(opts: {
    videos: StripReferenceVideo[]
    prevKeys: Iterable<string>
    nextKeys: Iterable<string>
}): number[] {
    const previous = opts.prevKeys instanceof Set ? opts.prevKeys : new Set(opts.prevKeys)
    const next = opts.nextKeys instanceof Set ? opts.nextKeys : new Set(opts.nextKeys)
    const isReferenced = (keys: string[], refs: Set<string>) => {
        const idKeys = keys.filter((key) => key.startsWith('video-id:'))
        const hasStableIds = [...refs].some((key) => key.startsWith('video-id:'))
        if (idKeys.length && hasStableIds) return idKeys.some((key) => refs.has(key))
        return keys.some((key) => refs.has(key))
    }
    const indexes: number[] = []
    for (let index = 0; index < opts.videos.length; index += 1) {
        const keys = referenceVideoIdentityKeys(opts.videos[index]!)
        if (!isReferenced(keys, previous) || isReferenced(keys, next)) continue
        indexes.push(index)
    }
    return indexes.sort((a, b) => b - a)
}

export function pruneResolvedPromptAssetsForRemovedImage(
    assets: PromptAssetItem[],
    removed: StripReferenceImage
): PromptAssetItem[] {
    if (!assets.length) return assets
    const id = String(removed?.id ?? '').trim()
    const name = stripAt(String(removed?.title || removed?.name || ''))
    const hasExactId = id && assets.some((asset) => String(asset.assetId) === id)
    const provisionalNameMatches = name
        ? assets.filter(
            (asset) =>
                /^(?:resolved|placeholder)-/.test(String(asset.assetId || '')) &&
                promptAssetNamesMatch(asset, {name})
        )
        : []
    return assets.filter((a) => {
        if (hasExactId) return String(a.assetId) !== id
        if (id) {
            return provisionalNameMatches.length !== 1 || a !== provisionalNameMatches[0]
        }
        if (name && promptAssetNamesMatch(a, {name})) return false
        return true
    })
}
