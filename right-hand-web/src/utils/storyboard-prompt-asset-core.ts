import {translate as translateGlobal} from '@/locales'
import {
    promptAudioNamePrefix,
    promptAudioNamePrefixes,
    promptPlaceholderPrefix,
    promptPlaceholderRegex
} from './storyboard-prompt-protocol'

export type PromptAssetType = 'scene' | 'character' | 'prop' | 'other' | 'audio' | 'video'

export interface PromptAssetItem {
    assetId: string
    assetType: PromptAssetType
    name: string
    imageIndex: number
    url?: string
    label: string
}

export interface PromptAssetRefValue {
    assetId: string
    assetType: PromptAssetType
    name: string
    imageIndex: number
    url?: string
    label: string
}

const TYPE_LABEL_KEYS: Record<PromptAssetType, string> = {
    scene: 'components.supporting.utils.storyboard.prompt.asset.core.type.scene',
    character: 'components.supporting.utils.storyboard.prompt.asset.core.type.character',
    prop: 'components.supporting.utils.storyboard.prompt.asset.core.type.prop',
    other: 'components.supporting.utils.storyboard.prompt.asset.core.type.other',
    audio: 'components.supporting.utils.storyboard.prompt.asset.core.type.audio',
    video: 'components.supporting.utils.storyboard.prompt.asset.core.type.video'
}

function stripAt(s: string): string {
    return s.startsWith('@') ? s.slice(1) : s
}

function hasAudioNamePrefix(value: string): boolean {
    return promptAudioNamePrefixes().some((prefix) => value.startsWith(prefix))
}

function withoutAudioNamePrefix(value: string): string {
    const prefix = promptAudioNamePrefixes().find((candidate) => value.startsWith(candidate))
    return prefix ? value.slice(prefix.length) : value
}

export function normalizePromptAssetPlaceholderName(
    value: unknown,
    fallback = ''
): string {
    const raw = stripAt(String(value ?? '').trim())
    const normalized = raw
        .replace(/[\u0000-\u001f\u007f]+/g, ' ')
        .replace(/\[/g, '【')
        .replace(/\]/g, '】')
        .trim()
    return normalized || fallback
}

export function isEmptyPromptAssetUrl(url?: string): boolean {
    return !String(url || '').trim()
}

export function promptAssetNamesMatch(
    a: { name?: string; label?: string },
    b: { name?: string; label?: string }
): boolean {
    const na = normalizePromptAssetPlaceholderName(a.name || a.label)
    const nb = normalizePromptAssetPlaceholderName(b.name || b.label)
    return !!na && !!nb && na === nb
}

export function patchEmptyResolvedPromptAssets(
    resolved: PromptAssetItem[],
    local: PromptAssetItem[]
): PromptAssetItem[] {
    if (!resolved.length || !local.length) return resolved
    return resolved.map((item) => {
        if (!isEmptyPromptAssetUrl(item.url)) return item
        const matches = local.filter(
            (candidate) =>
                promptAssetMediaKind(candidate) === promptAssetMediaKind(item) &&
                promptAssetNamesMatch(item, candidate) &&
                !isEmptyPromptAssetUrl(candidate.url)
        )
        const match = matches.length === 1 ? matches[0] : undefined
        if (!match) return item
        return {
            ...item,
            assetId: match.assetId,
            assetType: match.assetType,
            url: match.url,
            label: item.label || match.label
        }
    })
}

function assetDisplayName(img: { title?: string; name?: string }, type: PromptAssetType, index: number): string {
    const raw = String(img?.title ?? img?.name ?? '').trim()
    if (raw) return normalizePromptAssetPlaceholderName(raw)
    return translateGlobal('components.supporting.utils.storyboard.prompt.asset.core.type_index', {
        p0: translateGlobal(TYPE_LABEL_KEYS[type]),
        p1: index + 1
    })
}

export function promptAssetDisplayLabel(
    assetType: PromptAssetType,
    name: string,
    label?: string
): string {
    const raw = stripAt(String(label || name || '').trim())
    if (assetType === 'audio') {
        const withoutPrefix = withoutAudioNamePrefix(raw)
        const display = normalizePromptAssetPlaceholderName(
            withoutPrefix,
            translateGlobal('components.supporting.utils.storyboard.prompt.asset.core.e62776b1')
        )
        return `@${display}`
    }
    const display = normalizePromptAssetPlaceholderName(
        raw,
        translateGlobal(
            assetType === 'video'
                ? 'components.supporting.utils.storyboard.prompt.asset.core.ce0d65d6'
                : 'components.supporting.utils.storyboard.prompt.asset.core.044b17cd'
        )
    )
    return `@${display}`
}

export function parseApiImagePlaceholders(plain: string): Array<{ imageIndex: number; name: string }> {
    const list: Array<{ imageIndex: number; name: string }> = []
    const re = promptPlaceholderRegex('image')
    let m: RegExpExecArray | null
    while ((m = re.exec(plain)) !== null) {
        list.push({imageIndex: Number(m[1]), name: m[2]})
    }
    return list.sort((a, b) => a.imageIndex - b.imageIndex)
}

export function buildPromptAssetsFromResolve(
    plain: string,
    data: {
        referenceImageIds?: number[]
        referenceImageUrls?: string[]
        unresolvedNames?: string[]
        references?: Array<{
            n?: number | null;
            name?: string | null;
            imageId?: number | string | null;
            url?: string | null
        }> | null
    }
): PromptAssetItem[] {
    const refs = Array.isArray(data.references) ? data.references : []
    if (refs.length > 0) {
        return dedupePromptAssets(
            refs.map((ref, i) => {
                const name = normalizePromptAssetPlaceholderName(ref?.name, translateGlobal('components.supporting.utils.storyboard.prompt.asset.core.d2e28ec1', {p0: i + 1}))
                const imageIndex = Number(ref?.n) > 0 ? Number(ref.n) : i + 1
                const imageId = String(ref?.imageId ?? '')
                return {
                    assetId: isLibraryPromptAssetId(imageId)
                        ? imageId
                        : `resolved-${imageIndex}-${name}`,
                    assetType: 'other' as PromptAssetType,
                    name,
                    imageIndex,
                    url: String(ref?.url || '').trim(),
                    label: `@${name}`
                }
            })
        )
    }

    const placeholders = parseApiImagePlaceholders(plain)
    const ids = data.referenceImageIds || []
    const urls = data.referenceImageUrls || []
    return dedupePromptAssets(
        placeholders.map((ph, i) => ({
            assetId: String(ids[i] ?? `resolved-${ph.imageIndex}-${ph.name}`),
            assetType: 'other' as PromptAssetType,
            name: ph.name,
            imageIndex: ph.imageIndex,
            url: urls[i] || '',
            label: `@${ph.name}`
        }))
    )
}

function promptAssetMediaKind(asset: Pick<PromptAssetItem, 'assetType'>): 'audio' | 'video' | 'image' {
    if (asset.assetType === 'audio') return 'audio'
    if (asset.assetType === 'video') return 'video'
    return 'image'
}

function promptAssetStableIdentity(asset: PromptAssetItem): string {
    const id = String(asset.assetId || '').trim()
    if (id) return `${promptAssetMediaKind(asset)}:id:${id}`
    return `${promptAssetMediaKind(asset)}:fallback:${asset.imageIndex}:${normalizePromptAssetPlaceholderName(asset.name || asset.label)}`
}

function isProvisionalPromptAssetId(value: unknown): boolean {
    const id = String(value || '').trim()
    return !id || /^(?:resolved|placeholder|audio-placeholder|video-placeholder)-/.test(id)
}

export function dedupePromptAssets(assets: PromptAssetItem[]): PromptAssetItem[] {
    const seen = new Set<string>()
    const usedIndexes = {
        image: new Set<number>(),
        audio: new Set<number>(),
        video: new Set<number>()
    }
    const result: PromptAssetItem[] = []
    for (const item of assets) {
        const identity = promptAssetStableIdentity(item)
        if (seen.has(identity)) continue
        seen.add(identity)

        const kind = promptAssetMediaKind(item)
        const indexes = usedIndexes[kind]
        let imageIndex = Math.max(1, Math.floor(Number(item.imageIndex) || 1))
        if (indexes.has(imageIndex)) {
            imageIndex = 1
            while (indexes.has(imageIndex)) imageIndex += 1
        }
        indexes.add(imageIndex)
        result.push(imageIndex === item.imageIndex ? item : {...item, imageIndex})
    }
    return result
}

export function mergePromptAssets(
    resolved: PromptAssetItem[],
    local: PromptAssetItem[]
): PromptAssetItem[] {
    const merged = dedupePromptAssets(resolved).map((asset) => ({...asset}))

    for (const item of local) {
        const kind = promptAssetMediaKind(item)
        const itemId = String(item.assetId || '').trim()
        const localName = normalizePromptAssetPlaceholderName(item.name)
        const exactIndex = itemId
            ? merged.findIndex(
                (candidate) =>
                    promptAssetMediaKind(candidate) === kind &&
                    String(candidate.assetId || '').trim() === itemId
            )
            : -1

        if (exactIndex >= 0) {
            if (isEmptyPromptAssetUrl(merged[exactIndex]!.url) && !isEmptyPromptAssetUrl(item.url)) {
                merged[exactIndex] = {
                    ...merged[exactIndex]!,
                    ...item,
                    imageIndex: merged[exactIndex]!.imageIndex,
                    name: merged[exactIndex]!.name,
                    label: merged[exactIndex]!.label || item.label
                }
            }
            continue
        }

        const sameName = localName
            ? merged
                .map((candidate, index) => ({candidate, index}))
                .filter(
                    ({candidate}) =>
                        promptAssetMediaKind(candidate) === kind &&
                        normalizePromptAssetPlaceholderName(candidate.name) === localName
                )
            : []
        const provisionalByName = sameName.filter(
            ({candidate}) =>
                isProvisionalPromptAssetId(candidate.assetId) && isEmptyPromptAssetUrl(candidate.url)
        )

        if (
            provisionalByName.length === 1 &&
            !isEmptyPromptAssetUrl(item.url)
        ) {
            const {candidate, index} = provisionalByName[0]!
            merged[index] = {
                ...item,
                imageIndex: candidate.imageIndex,
                name: candidate.name,
                label: candidate.label || item.label
            }
            continue
        }

        const usedIndexes = new Set(
            merged
                .filter((candidate) => promptAssetMediaKind(candidate) === kind)
                .map((candidate) => candidate.imageIndex)
        )
        let imageIndex = Math.max(1, Math.floor(Number(item.imageIndex) || 1))
        if (usedIndexes.has(imageIndex)) {
            imageIndex = 1
            while (usedIndexes.has(imageIndex)) imageIndex += 1
        }
        merged.push(imageIndex === item.imageIndex ? {...item} : {...item, imageIndex})
    }
    return dedupePromptAssets(merged)
}

export function collectStoryboardPromptAssets(
    sceneImages: any[],
    characterImages: any[],
    propImages: any[],
    otherImages: any[],
    startImageIndex = 1
): PromptAssetItem[] {
    const list: PromptAssetItem[] = []
    let imageIndex = startImageIndex

    const pushList = (images: any[], assetType: PromptAssetType) => {
        images.forEach((img, i) => {
            const name = normalizePromptAssetPlaceholderName(img?.promptReferenceName) || assetDisplayName(img, assetType, i)
            list.push({
                assetId: String(img?.id ?? `${assetType}-${i}-${name}`),
                assetType,
                name,
                imageIndex: imageIndex++,
                url: img?.url || img?.thumbnail || '',
                label: promptAssetDisplayLabel(assetType, name)
            })
        })
    }

    pushList(sceneImages, 'scene')
    pushList(characterImages, 'character')
    pushList(propImages, 'prop')
    pushList(otherImages, 'other')
    return list
}

export function formatAssetApiPlaceholder(imageIndex: number, name: string): string {
    const n = Math.max(1, Math.floor(Number(imageIndex) || 1))
    const safeName = normalizePromptAssetPlaceholderName(name, translateGlobal('components.supporting.utils.storyboard.prompt.asset.core.044b17cd'))
    return `${promptPlaceholderPrefix('image')}${n}[${safeName}]`
}

export function formatAudioApiPlaceholder(audioIndex: number, name: string): string {
    const n = Math.max(1, Math.floor(Number(audioIndex) || 1))
    const raw = normalizePromptAssetPlaceholderName(name, translateGlobal('components.supporting.utils.storyboard.prompt.asset.core.e62776b1'))
    const full = hasAudioNamePrefix(raw)
        ? raw
        : `${promptAudioNamePrefix()}${raw}`
    return `${promptPlaceholderPrefix('audio')}${n}[${full}]`
}

export function formatVideoApiPlaceholder(videoIndex: number, name: string): string {
    const n = Math.max(1, Math.floor(Number(videoIndex) || 1))
    const safeName = normalizePromptAssetPlaceholderName(name, translateGlobal('components.supporting.utils.storyboard.prompt.asset.core.ce0d65d6'))
    return `${promptPlaceholderPrefix('video')}${n}[${safeName}]`
}

export function collectPromptAudioAssetsFromMedia(
    audios: Array<{
        id?: string | number
        name?: string
        title?: string
        url?: string
        referenceAudioId?: number
        audioSource?: string
    }>
): PromptAssetItem[] {
    const list: PromptAssetItem[] = []
    ;(audios || []).forEach((a, i) => {
        const nameRaw = normalizePromptAssetPlaceholderName(
            a?.name || a?.title,
            translateGlobal('components.supporting.utils.storyboard.prompt.asset.core.2c8382e5', {p0: i + 1})
        )
        const name = hasAudioNamePrefix(nameRaw)
            ? nameRaw
            : `${promptAudioNamePrefix()}${nameRaw}`
        list.push({
            assetId: String(a?.id ?? a?.referenceAudioId ?? `audio-${i}-${name}`),
            assetType: 'audio',
            name,
            imageIndex: i + 1,
            url: String(a?.url || '').trim() || undefined,
            label: promptAssetDisplayLabel('audio', name)
        })
    })
    return list
}

export function collectPromptVideoAssetsFromMedia(
    videos: Array<{
        id?: string | number
        name?: string
        title?: string
        url?: string
        thumbnail?: string
        referenceVideoRecordId?: number
    }>
): PromptAssetItem[] {
    return (videos || []).map((video, index) => {
        const name = normalizePromptAssetPlaceholderName(
            video?.name || video?.title,
            translateGlobal('components.supporting.utils.storyboard.prompt.asset.core.0167b776', {p0: index + 1})
        )
        return {
            assetId: String(
                video?.referenceVideoRecordId ?? video?.id ?? `video-${index}-${name}`
            ),
            assetType: 'video',
            name,
            imageIndex: index + 1,
            url: String(video?.url || video?.thumbnail || '').trim() || undefined,
            label: promptAssetDisplayLabel('video', name)
        }
    })
}

export function isLibraryPromptAssetId(assetId: string | number | undefined | null): boolean {
    const id = String(assetId ?? '').trim()
    return /^\d+$/.test(id) && Number(id) > 0
}

export function findPromptAssetWithUrl(
    assets: PromptAssetItem[],
    hint: { imageIndex?: number; name?: string }
): PromptAssetItem | undefined {
    const primary = findPromptAsset(assets, hint)
    if (primary && !isEmptyPromptAssetUrl(primary.url)) return primary

    if (hint.imageIndex != null && hint.imageIndex > 0) {
        const byIdx = assets.find(
            (a) => a.imageIndex === hint.imageIndex && !isEmptyPromptAssetUrl(a.url)
        )
        if (byIdx) return byIdx
    }

    const name = normalizePromptAssetPlaceholderName(hint.name)
    if (name) {
        const byName = assets.filter(
            (a) =>
                !isEmptyPromptAssetUrl(a.url) &&
                (normalizePromptAssetPlaceholderName(a.name) === name ||
                    normalizePromptAssetPlaceholderName(a.label) === name)
        )
        if (byName.length === 1) return byName[0]
    }

    return undefined
}

export function listUnresolvedPromptImagePlaceholders(
    plain: string,
    assets: PromptAssetItem[]
): Array<{ imageIndex: number; name: string }> {
    return parseApiImagePlaceholders(plain).filter(
        (ph) => !findPromptAssetWithUrl(assets, {imageIndex: ph.imageIndex, name: ph.name})
    )
}

export interface StoryboardReferenceImageItem {
    id: string
    url: string
    thumbnail: string
    title: string
    name: string
}

export function promptAssetToReferenceImageItem(
    asset: PromptAssetItem
): StoryboardReferenceImageItem | null {
    const url = String(asset.url || '').trim()
    if (!url) return null
    const id = String(asset.assetId || '').trim() || `resolved-${asset.imageIndex}-${asset.name}`
    const name = stripAt(String(asset.name || asset.label || '').trim()) || translateGlobal('components.supporting.utils.storyboard.prompt.asset.core.044b17cd')
    return {
        id,
        url,
        thumbnail: url,
        title: name,
        name
    }
}

function referenceImageItemKey(img: {
    id?: string
    url?: string
    thumbnail?: string
    name?: string
    title?: string
}): string {
    const id = String(img.id || '').trim()
    if (id && !id.startsWith('resolved-') && !id.startsWith('placeholder-')) return `id:${id}`
    const url = String(img.url || img.thumbnail || '').trim()
    if (url) return `url:${url}`
    const name = stripAt(String(img.name || img.title || '').trim())
    if (name) return `name:${name}`
    return ''
}

export function mergeReferenceImageItems<
    T extends { id?: string; url?: string; thumbnail?: string; name?: string; title?: string }
>(existing: T[], incoming: T[]): T[] {
    const seen = new Set(existing.map(referenceImageItemKey).filter(Boolean))
    const merged = [...existing]
    for (const item of incoming) {
        const key = referenceImageItemKey(item)
        if (!key || seen.has(key)) continue
        seen.add(key)
        merged.push(item)
    }
    return merged
}

export function splitResolvedPromptAssetsToReferenceBuckets(
    assets: PromptAssetItem[],
    inferType?: (item: StoryboardReferenceImageItem) => PromptAssetType
): {
    scene: StoryboardReferenceImageItem[]
    character: StoryboardReferenceImageItem[]
    prop: StoryboardReferenceImageItem[]
    other: StoryboardReferenceImageItem[]
} {
    const buckets = {
        scene: [] as StoryboardReferenceImageItem[],
        character: [] as StoryboardReferenceImageItem[],
        prop: [] as StoryboardReferenceImageItem[],
        other: [] as StoryboardReferenceImageItem[]
    }
    for (const asset of assets) {
        if (asset.assetType === 'audio' || asset.assetType === 'video') continue
        const item = promptAssetToReferenceImageItem(asset)
        if (!item) continue
        let type: PromptAssetType = asset.assetType
        if (type === 'other' && inferType) {
            type = inferType(item)
        }
        const bucketKey = (type in buckets ? type : 'other') as keyof typeof buckets
        buckets[bucketKey].push(item)
    }
    return buckets
}

export function buildStoryboardVideoReferenceOverrides(
    plain: string,
    assets: PromptAssetItem[]
): Record<string, string> {
    const overrides: Record<string, string> = {}
    for (const ph of parseApiImagePlaceholders(plain)) {
        const asset = findPromptAssetWithUrl(assets, {
            imageIndex: ph.imageIndex,
            name: ph.name
        })
        const url = String(asset?.url ?? '').trim()
        if (!url) continue
        overrides[ph.name] = url
    }
    return overrides
}

export function formatPromptAssetPlaceholder(
    assetType: PromptAssetType,
    imageIndex: number,
    name: string
): string {
    if (assetType === 'audio') return formatAudioApiPlaceholder(imageIndex, name)
    if (assetType === 'video') return formatVideoApiPlaceholder(imageIndex, name)
    return formatAssetApiPlaceholder(imageIndex, name)
}

export function promptAssetRefToPlaceholder(v: PromptAssetRefValue): string {
    return formatPromptAssetPlaceholder(v.assetType, v.imageIndex, v.name)
}

export function promptAssetItemToRefValue(item: PromptAssetItem): PromptAssetRefValue {
    const fallbackName =
        item.assetType === 'audio'
            ? translateGlobal('components.supporting.utils.storyboard.prompt.asset.core.4bf748a2')
            : item.assetType === 'video'
                ? translateGlobal('components.supporting.utils.storyboard.prompt.asset.core.ce0d65d6')
                : translateGlobal('components.supporting.utils.storyboard.prompt.asset.core.044b17cd')
    const normalizedName = normalizePromptAssetPlaceholderName(item.name || item.label, fallbackName)
    const name = item.assetType === 'audio' && !hasAudioNamePrefix(normalizedName)
        ? `${promptAudioNamePrefix()}${normalizedName}`
        : normalizedName
    const label = promptAssetDisplayLabel(item.assetType, name, item.label || name)
    return {
        assetId: item.assetId,
        assetType: item.assetType,
        name,
        imageIndex: item.imageIndex,
        url: item.url,
        label
    }
}

export function findPromptAsset(
    assets: PromptAssetItem[],
    hint: {
        assetId?: string
        assetType?: PromptAssetType
        name?: string
        label?: string
        imageIndex?: number
    }
): PromptAssetItem | undefined {
    const candidates = hint.assetType
        ? assets.filter((asset) => asset.assetType === hint.assetType)
        : assets
    if (hint.assetId) {
        const byId = candidates.find((a) => a.assetId === hint.assetId)
        if (byId) return byId
    }
    if (hint.imageIndex != null) {
        const byIdx = candidates.filter((a) => a.imageIndex === hint.imageIndex)
        if (byIdx.length === 1) return byIdx[0]
    }
    const name = normalizePromptAssetPlaceholderName(hint.name)
    if (name) {
        const byName = candidates.filter(
            (a) =>
                normalizePromptAssetPlaceholderName(a.name) === name ||
                normalizePromptAssetPlaceholderName(a.label) === name
        )
        if (byName.length === 1) return byName[0]
    }
    const label = normalizePromptAssetPlaceholderName(hint.label)
    if (label) {
        const byLabel = candidates.filter(
            (a) =>
                normalizePromptAssetPlaceholderName(a.label) === label ||
                normalizePromptAssetPlaceholderName(a.name) === label
        )
        if (byLabel.length === 1) return byLabel[0]
    }
    return undefined
}
