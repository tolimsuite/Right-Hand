import type {Locale, MessageParams} from '@/locales'

export type AssetImageType =
    | 'scene'
    | 'character'
    | 'prop'
    | 'pose'
    | 'expression'
    | 'effect'
    | 'draft'
    | 'other'
    | 'reference'
    | 'multiParamReference'

type Translate = (key: string, params?: MessageParams) => string

export const ASSET_TYPE_TITLE_KEYS: Record<AssetImageType, string> = {
    scene: 'components.steps.select.asset.image.asset.groups.04034daa',
    character: 'components.steps.select.asset.image.asset.groups.9a7a5525',
    prop: 'components.steps.select.asset.image.asset.groups.3968afb0',
    pose: 'components.steps.select.asset.image.asset.groups.d0ae3dcb',
    expression: 'components.steps.select.asset.image.asset.groups.b60cdd06',
    effect: 'components.steps.select.asset.image.asset.groups.ac92cb05',
    draft: 'components.steps.select.asset.image.asset.groups.11d1adc2',
    other: 'components.steps.select.asset.image.asset.groups.3fa1e379',
    reference: 'components.steps.select.asset.image.asset.groups.b87a934d',
    multiParamReference: 'components.steps.select.asset.image.asset.groups.3a7b7e08'
}

export function dedupeAssetImages(images: any[]): any[] {
    const seen = new Set<string>()
    const out: any[] = []
    for (const img of images) {
        const key = String(img?.url || img?.thumbnail || img?.id || '').trim()
        if (!key || seen.has(key)) continue
        seen.add(key)
        out.push(img)
    }
    return out
}

export const TAB_OPTION_KEYS: Record<AssetImageType, { current: string; step: string }> = {
    scene: {
        current: 'components.steps.select.asset.image.asset.groups.581fc4ad',
        step: 'components.steps.select.asset.image.asset.groups.bedbbbfb'
    },
    character: {
        current: 'components.steps.select.asset.image.asset.groups.581fc4ad',
        step: 'components.steps.select.asset.image.asset.groups.bedbbbfb'
    },
    prop: {
        current: 'components.steps.select.asset.image.asset.groups.581fc4ad',
        step: 'components.steps.select.asset.image.asset.groups.bedbbbfb'
    },
    pose: {
        current: 'components.steps.select.asset.image.asset.groups.581fc4ad',
        step: 'components.steps.select.asset.image.asset.groups.bedbbbfb'
    },
    expression: {
        current: 'components.steps.select.asset.image.asset.groups.581fc4ad',
        step: 'components.steps.select.asset.image.asset.groups.bedbbbfb'
    },
    effect: {
        current: 'components.steps.select.asset.image.asset.groups.581fc4ad',
        step: 'components.steps.select.asset.image.asset.groups.bedbbbfb'
    },
    draft: {
        current: 'components.steps.select.asset.image.asset.groups.581fc4ad',
        step: 'components.steps.select.asset.image.asset.groups.bedbbbfb'
    },
    other: {
        current: 'components.steps.select.asset.image.asset.groups.581fc4ad',
        step: 'components.steps.select.asset.image.asset.groups.bedbbbfb'
    },
    reference: {
        current: 'components.steps.select.asset.image.asset.groups.581fc4ad',
        step: 'components.steps.select.asset.image.asset.groups.bedbbbfb'
    },
    multiParamReference: {
        current: 'components.steps.select.asset.image.asset.groups.581fc4ad',
        step: 'components.steps.select.asset.image.asset.groups.bedbbbfb'
    }
}

export const OTHER_TYPE_LABEL_KEYS: Record<string, string> = {
    pose: 'components.steps.select.asset.image.asset.groups.01e7b4cc',
    expression: 'components.steps.select.asset.image.asset.groups.e02bd0d9',
    effect: 'components.steps.select.asset.image.asset.groups.4b674b2c',
    draft: 'components.steps.select.asset.image.asset.groups.52c4de1c',
    other: 'components.steps.select.asset.image.asset.groups.469cabdd'
}

export type AssetGroup = { label: string; images: any[] }

export interface ProjectAssetGroupSources {
    sceneCharacter:
        | { scenes?: string[]; characters?: string[]; props?: string[] }
        | null
        | undefined
    sceneImages: Record<number, any[]>
    characterImages: Record<number, any[]>
    propImages: Record<number, any[]>
    characterForms: Record<number, any[]>
    propForms: Record<number, any[]>
    characterFormImages: Record<string, any[]>
    propFormImages: Record<string, any[]>
}

export function formatCategoryLabel(
    prefix: string,
    index: number,
    name: string | undefined,
    translate: Translate
) {
    const n = (name && String(name).trim()) || translate('components.steps.select.asset.image.asset.groups.e62776b1')
    return `${prefix}${index + 1}: ${n}`
}

export function hasDisplayableImage(img: any): boolean {
    return !!String(img?.url || img?.thumbnail || '').trim()
}

export function filterGroupsWithImages(groups: AssetGroup[]): AssetGroup[] {
    return groups.filter((g) => g.images.some(hasDisplayableImage))
}

export function buildSceneGroups(
    sources: ProjectAssetGroupSources,
    translate: Translate
): AssetGroup[] {
    const names = sources.sceneCharacter?.scenes || []
    if (!names.length) {
        return [{label: translate('components.steps.select.asset.image.asset.groups.755a9034'), images: []}]
    }
    return names.map((name, idx) => {
        const raw = sources.sceneImages[idx] || []
        const images = raw.map((img: any, j: number) => ({
            ...img,
            id: img.id || `proj-scene-${idx}-${j}-${img.url || j}`
        }))
        return {
            label: formatCategoryLabel(
                translate('components.steps.select.asset.image.asset.groups.9b3f6f21'),
                idx,
                name,
                translate
            ),
            images
        }
    })
}

export function buildCharacterGroups(
    sources: ProjectAssetGroupSources,
    translate: Translate
): AssetGroup[] {
    const names = sources.sceneCharacter?.characters || []
    if (!names.length) {
        return [{label: translate('components.steps.select.asset.image.asset.groups.4d3b2e12'), images: []}]
    }
    return names.map((name, charIdx) => {
        const forms = sources.characterForms[charIdx] || []
        const formImgs: any[] = []
        forms.forEach((_, fi) => {
            formImgs.push(...(sources.characterFormImages[`${charIdx}-${fi}`] || []))
        })
        const main = sources.characterImages[charIdx] || []
        const merged = dedupeAssetImages(formImgs.length > 0 ? formImgs : main)
        const images = merged.map((img: any, j: number) => ({
            ...img,
            id: img.id || `proj-char-${charIdx}-${j}-${img.url || j}`
        }))
        return {
            label: formatCategoryLabel(
                translate('components.steps.select.asset.image.asset.groups.f07d3c17'),
                charIdx,
                name,
                translate
            ),
            images
        }
    })
}

export function buildPropGroups(
    sources: ProjectAssetGroupSources,
    translate: Translate
): AssetGroup[] {
    const names = sources.sceneCharacter?.props || []
    if (!names.length) {
        return [{label: translate('components.steps.select.asset.image.asset.groups.7c91d53f'), images: []}]
    }
    return names.map((name, propIdx) => {
        const forms = sources.propForms[propIdx] || []
        const formImgs: any[] = []
        forms.forEach((_, fi) => {
            formImgs.push(...(sources.propFormImages[`${propIdx}-${fi}`] || []))
        })
        const main = sources.propImages[propIdx] || []
        const merged = dedupeAssetImages(formImgs.length > 0 ? formImgs : main)
        const images = merged.map((img: any, j: number) => ({
            ...img,
            id: img.id || `proj-prop-${propIdx}-${j}-${img.url || j}`
        }))
        return {
            label: formatCategoryLabel(
                translate('components.steps.select.asset.image.asset.groups.fc405cb4'),
                propIdx,
                name,
                translate
            ),
            images
        }
    })
}

export function buildReferenceGroups(
    sources: ProjectAssetGroupSources,
    storyboardScriptGroups: AssetGroup[],
    translate: Translate
): AssetGroup[] {
    const sceneGroups = filterGroupsWithImages(buildSceneGroups(sources, translate))
    const characterGroups = filterGroupsWithImages(buildCharacterGroups(sources, translate))
    const propGroups = filterGroupsWithImages(buildPropGroups(sources, translate))
    const storyboardGroups = filterGroupsWithImages(
        (storyboardScriptGroups || []).map((g) => ({
            label: g.label,
            images: (g.images || []).map((img: any, j: number) => ({
                ...img,
                id: img.id || `ref-sb-${j}-${img.url || img.thumbnail || j}`
            }))
        }))
    )

    const merged = [...sceneGroups, ...characterGroups, ...propGroups, ...storyboardGroups]
    if (merged.length > 0) return merged

    return [{label: translate('components.steps.select.asset.image.asset.groups.8a2c32f1'), images: []}]
}

export function buildProjectAssetGroups(
    type: AssetImageType,
    sources: ProjectAssetGroupSources,
    storyboardScriptGroups: AssetGroup[],
    translate: Translate
): AssetGroup[] {
    if (type === 'reference' || type === 'multiParamReference') {
        return buildReferenceGroups(sources, storyboardScriptGroups, translate)
    }
    if (type === 'scene') return buildSceneGroups(sources, translate)
    if (type === 'character') return buildCharacterGroups(sources, translate)
    if (type === 'prop') return buildPropGroups(sources, translate)
    const labelKey = OTHER_TYPE_LABEL_KEYS[type]
    const label = labelKey
        ? translate(labelKey)
        : translate('components.steps.select.asset.image.asset.groups.aa90484c')
    return [
        {
            label: translate('components.steps.select.asset.image.asset.groups.76f73a76', {p0: label}),
            images: [] as any[]
        }
    ]
}

export function isAudioPendingItem(item: any): boolean {
    return item?.kind === 'audio' || item?.audioSource === 'voice_sample' || item?.audioSource === 'upload'
}

export function isVideoPendingItem(item: any): boolean {
    return item?.kind === 'video' || Number(item?.referenceVideoRecordId) > 0
}

export function rowKey(item: any) {
    if (isAudioPendingItem(item)) {
        return `audio-${item.referenceAudioId || item.id || item.url || item.name}`
    }
    if (isVideoPendingItem(item)) {
        return `video-${item.referenceVideoRecordId || item.id || item.url || item.name}`
    }
    const u = item.url || item.thumbnail || ''
    return `img-${item.id}-${u}`
}

export function formatDate(str: string, locale: Locale) {
    if (!str) return ''
    const d = new Date(str)
    return d.toLocaleString(locale, {
        year: 'numeric',
        month: '2-digit',
        day: '2-digit',
        hour: '2-digit',
        minute: '2-digit'
    })
}

export function resolveAudioRelativePath(url: string): string {
    const raw = String(url || '').trim()
    if (!raw) return ''
    if (raw.startsWith('/')) return raw
    try {
        const u = new URL(raw)
        return u.pathname || raw
    } catch {
        return raw
    }
}
