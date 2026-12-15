'use client'

import {translate as translateGlobal, useTranslation} from '@/locales'
import {useMemo} from 'react'
import {create} from 'zustand'
import type {EnumDictGroup, OfficialPromptItem} from '@/types/business-api'
import {userDictEnumList, userPromptOfficialCategoryList, userPromptOfficialItemList} from '@/utils/business-api'
import {resolveProjectStyleReference} from '@/utils/build-project-video-style-fields'
import {
    DEFAULT_SHOT_DENSITY,
    normalizeShotDensityValue,
    SHOT_DENSITY,
    SHOT_DENSITY_LOCALE_KEYS
} from '@/utils/storyboard-shot-density'
import {
    legacyLabelForKey,
    NONE,
    PROMPT_LABEL_KEYS,
    PROMPT_TYPE,
    type SettingSelectOption
} from './prompt-dictionary-vocabulary'

export * from './prompt-dictionary-vocabulary'

let loadInflight: Promise<void> | null = null
type Translate = ReturnType<typeof useTranslation>

function mapRowsToOptions(
    rows: OfficialPromptItem[],
    translate: Translate
): SettingSelectOption[] {
    return [...rows]
        .sort((a, b) => Number(a.sortOrder ?? 0) - Number(b.sortOrder ?? 0))
        .map((row) => {
            const itemName = (row.itemName ?? '').trim()
            return {
                key: String(row.id),
                value: itemName || translate(PROMPT_LABEL_KEYS.itemFallback, {p0: row.id}),
                label: itemName || translate(PROMPT_LABEL_KEYS.itemFallback, {p0: row.id}),
                image: (row.coverUrl ?? '').trim() || '',
                ...(row.promptText?.trim() ? {description: row.promptText.trim()} : {})
            }
        })
}

function optionsForType(
    all: OfficialPromptItem[],
    promptType: string,
    translate: Translate
): SettingSelectOption[] {
    const mapped = mapRowsToOptions(
        all.filter((p) => p.categoryCode === promptType),
        translate
    )
    if (mapped.length > 0) {
        return [{...NONE, label: translate(PROMPT_LABEL_KEYS.none)}, ...mapped]
    }
    return []
}

export const DICT_ENUM = {
    ProjectTypeEnum: 'ProjectTypeEnum',
    AspectRatioEnum: 'AspectRatioEnum',
    ScriptTypeEnum: 'ScriptTypeEnum',
    StoryboardShotDensityEnum: 'StoryboardShotDensityEnum',
    CreationModeEnum: 'CreationModeEnum',
    ModelTypeEnum: 'ModelTypeEnum',
    GenModeEnum: 'GenModeEnum',
    AudioSourceEnum: 'AudioSourceEnum'
} as const

export const FALLBACK_SHOT_DENSITY_ENUM_OPTIONS = [
    {
        value: SHOT_DENSITY.concise,
        labelKey: SHOT_DENSITY_LOCALE_KEYS.concise.label,
        descriptionKey: SHOT_DENSITY_LOCALE_KEYS.concise.description
    },
    {
        value: SHOT_DENSITY.standard,
        labelKey: SHOT_DENSITY_LOCALE_KEYS.standard.label,
        descriptionKey: SHOT_DENSITY_LOCALE_KEYS.standard.description
    },
    {
        value: SHOT_DENSITY.detailed,
        labelKey: SHOT_DENSITY_LOCALE_KEYS.detailed.label,
        descriptionKey: SHOT_DENSITY_LOCALE_KEYS.detailed.description
    }
]

export const ENUM_TYPE_CANDIDATES = [
    DICT_ENUM.ProjectTypeEnum,
    DICT_ENUM.ModelTypeEnum,
    DICT_ENUM.AspectRatioEnum,
    DICT_ENUM.ScriptTypeEnum,
    DICT_ENUM.StoryboardShotDensityEnum,
    DICT_ENUM.CreationModeEnum,
    DICT_ENUM.GenModeEnum,
    DICT_ENUM.AudioSourceEnum
] as const

export function resolveShotDensityValue(
    current: string | undefined,
    options: { value: string; label?: string }[]
): string {
    const values = options.map((o) => o.value)
    const fallback = values.includes(DEFAULT_SHOT_DENSITY)
        ? DEFAULT_SHOT_DENSITY
        : (values[0] ?? DEFAULT_SHOT_DENSITY)
    if (!current) return fallback
    if (values.includes(current)) return current
    const normalized = normalizeShotDensityValue(current)
    if (normalized) {
        const matched = options.find(
            (option) => option.value === normalized || normalizeShotDensityValue(option.value) === normalized
        )
        if (matched) return matched.value
    }
    return fallback
}

export function buildShotDensityEnumOptions(
    list: EnumDictGroup[],
    translate: Translate
): { value: string; label: string; description: string }[] {
    const group = list.find((item) => item.enumType === DICT_ENUM.StoryboardShotDensityEnum)
    const items = group?.items ?? []
    if (items.length === 0) {
        return FALLBACK_SHOT_DENSITY_ENUM_OPTIONS.map((option) => ({
            value: option.value,
            label: translate(option.labelKey),
            description: translate(option.descriptionKey)
        }))
    }
    return items.map((item) => {
        const density = normalizeShotDensityValue(item.value) ?? normalizeShotDensityValue(item.desc)
        if (density) {
            const keys = SHOT_DENSITY_LOCALE_KEYS[density]
            return {
                value: density,
                label: translate(keys.label),
                description: translate(keys.description)
            }
        }
        return {
            value: item.value,
            label: item.desc || item.value,
            description: ''
        }
    })
}

export function buildEnumOptionsList(
    list: EnumDictGroup[],
    enumType: string
): { value: string; label: string }[] {
    const group = list.find((e) => e.enumType === enumType)
    const items = group?.items ?? []
    return items.map((e) => ({value: e.value, label: e.desc || e.value}))
}

export function filterAspectRatiosForVideoModal(
    rows: { value: string; label: string }[]
): { value: string; label: string }[] {
    const allow = new Set(['16:9', '9:16', '4:3', '1:1'])
    return rows.filter((r) => allow.has(r.value))
}

export function resolvePromptSelection(
    current: { key: string; value: string } | null | undefined,
    options: SettingSelectOption[],
    promptType: string
): { key: string; value: string } | null {
    if (!current) return null
    if (!options.length) return current
    if (current.key === 'none') return current
    if (options.some((o) => o.key === current.key)) return current
    const label = legacyLabelForKey(promptType, current.key) ?? current.value
    const byLabel = options.find((o) => o.value === label)
    if (byLabel) return {key: byLabel.key, value: byLabel.value}
    const byValueOnly = options.find((o) => o.value === current.value)
    if (byValueOnly) return {key: byValueOnly.key, value: byValueOnly.value}
    return current
}

export type StyleLibraryCard = {
    id: string
    name: string
    thumbnail: string
    featured: boolean
    assetId?: number
    sourceFlag?: 'official' | 'custom'
    assetName?: string
    promptText?: string | null
}

export function buildStyleLibraryCardId(
    sourceFlag: string | null | undefined,
    rowId: number | string
): string {
    const source = String(sourceFlag || 'USER').toUpperCase()
    return `${source}-${rowId}`
}

export function dedupeStyleLibraryCards(list: StyleLibraryCard[]): StyleLibraryCard[] {
    const seen = new Set<string>()
    const out: StyleLibraryCard[] = []
    for (const item of list) {
        const key = item.id.trim() || `${item.name}::${String(item.promptText ?? '').trim()}`
        if (seen.has(key)) continue
        seen.add(key)
        out.push(item)
    }
    return out
}

export function dedupeStyleLibraryCardsPreferOfficial(list: StyleLibraryCard[]): StyleLibraryCard[] {
    return dedupeStyleLibraryCards(list)
}

export function reorderStyleListSelectedFirst(
    list: StyleLibraryCard[],
    selectedId: string | null | undefined
): StyleLibraryCard[] {
    if (!selectedId || !list.length) return list
    const idx = list.findIndex((s) => s.id === selectedId)
    if (idx <= 0) return list
    const next = list.slice()
    const [item] = next.splice(idx, 1)
    if (!item) return list
    next.unshift(item)
    return next
}

function findStyleCardByStoredId(
    currentId: string,
    list: StyleLibraryCard[]
): StyleLibraryCard | undefined {
    const exact = list.find((s) => s.id === currentId)
    if (exact) return exact
    const currentReference = resolveProjectStyleReference({id: currentId})
    if (currentReference) {
        return list.find((item) => {
            const itemReference = resolveProjectStyleReference(item)
            return itemReference?.styleSource === currentReference.styleSource
                && itemReference.styleAssetId === currentReference.styleAssetId
        })
    }
    if (/^\d+$/.test(currentId)) {
        const legacyMatches = list.filter(
            (s) =>
                s.id === `OFFICIAL-${currentId}` ||
                s.id === `USER-${currentId}` ||
                s.id.endsWith(`-${currentId}`)
        )
        return legacyMatches.length === 1 ? legacyMatches[0] : undefined
    }
    return undefined
}

export function buildStyleCardsFromPromptLib(
    list: OfficialPromptItem[],
    translate: Translate = translateGlobal
): StyleLibraryCard[] {
    const rows = mapRowsToOptions(
        list.filter((p) => p.categoryCode === PROMPT_TYPE.style),
        translate
    )
    return rows.map((r, i) => ({
        id: r.key,
        name: r.label || r.value,
        thumbnail: r.image || '',
        featured: i < 3
    }))
}

export function resolveSelectedStyle(
    current: {
        id: string;
        name: string;
        thumbnail: string;
        assetId?: number;
        sourceFlag?: 'official' | 'custom';
        assetName?: string;
        promptText?: string | null
    } | null,
    list: StyleLibraryCard[]
): {
    id: string;
    name: string;
    thumbnail: string;
    assetId?: number;
    sourceFlag?: 'official' | 'custom';
    assetName?: string;
    promptText?: string | null
} | null {
    if (!current) return null
    if (!list.length) return current
    const byId = findStyleCardByStoredId(current.id, list)
    if (byId) {
        return {
            id: byId.id,
            name: byId.name,
            thumbnail: byId.thumbnail,
            ...(byId.assetId != null ? {assetId: byId.assetId} : {}),
            ...(byId.sourceFlag ? {sourceFlag: byId.sourceFlag} : {}),
            ...(byId.assetName != null && byId.assetName !== '' ? {assetName: byId.assetName} : {}),
            ...(byId.promptText != null ? {promptText: byId.promptText} : {})
        }
    }
    if (resolveProjectStyleReference(current)) return current
    const promptKey = String(current.promptText ?? '').trim()
    const nameMatches = list.filter((s) => {
        if (s.name !== current.name) return false
        return !promptKey || String(s.promptText ?? '').trim() === promptKey
    })
    const byName = nameMatches.length === 1 ? nameMatches[0] : null
    if (byName) {
        return {
            id: byName.id,
            name: byName.name,
            thumbnail: byName.thumbnail,
            ...(byName.assetId != null ? {assetId: byName.assetId} : {}),
            ...(byName.sourceFlag ? {sourceFlag: byName.sourceFlag} : {}),
            ...(byName.assetName != null && byName.assetName !== '' ? {assetName: byName.assetName} : {}),
            ...(byName.promptText != null ? {promptText: byName.promptText} : {})
        }
    }
    const assetKey = String(current.assetName ?? current.name ?? '').trim()
    if (assetKey) {
        const assetMatches = list.filter((s) => {
            const nameMatch = s.assetName === assetKey || s.name === assetKey
            if (!nameMatch) return false
            if (!promptKey) return true
            return String(s.promptText ?? '').trim() === promptKey
        })
        const byAsset = assetMatches.length === 1 ? assetMatches[0] : null
        if (byAsset) {
            return {
                id: byAsset.id,
                name: byAsset.name,
                thumbnail: byAsset.thumbnail,
                ...(byAsset.assetId != null ? {assetId: byAsset.assetId} : {}),
                ...(byAsset.sourceFlag ? {sourceFlag: byAsset.sourceFlag} : {}),
                ...(byAsset.assetName != null && byAsset.assetName !== '' ? {assetName: byAsset.assetName} : {}),
                ...(byAsset.promptText != null ? {promptText: byAsset.promptText} : {})
            }
        }
    }
    return current
}

interface PromptDictionaryState {
    promptLibList: OfficialPromptItem[]
    enumList: EnumDictGroup[]
    loaded: boolean
    loadError: boolean
}

const usePromptDictionaryStore = create<PromptDictionaryState>(() => ({
    promptLibList: [],
    enumList: [],
    loaded: false,
    loadError: false
}))

async function ensureLoaded() {
    const {loaded, loadError} = usePromptDictionaryStore.getState()
    if (loaded && !loadError) return
    if (loadInflight) {
        await loadInflight
        return
    }
    loadInflight = (async () => {
        let enumOk = false
        let promptOk = false
        try {
            const [enumResult, promptResult] = await Promise.allSettled([
                userDictEnumList({enumTypes: [...ENUM_TYPE_CANDIDATES]}),
                (async () => {
                    const categories = await userPromptOfficialCategoryList()
                    const categoryCodes = categories.map((item) => item.categoryCode).filter(Boolean)
                    if (!categoryCodes.length) return [] as OfficialPromptItem[]
                    return userPromptOfficialItemList({categoryCodes})
                })()
            ])

            if (enumResult.status === 'fulfilled') {
                usePromptDictionaryStore.setState({enumList: enumResult.value})
                enumOk = true
            } else {
                usePromptDictionaryStore.setState({enumList: []})
            }

            if (promptResult.status === 'fulfilled') {
                usePromptDictionaryStore.setState({promptLibList: promptResult.value})
                promptOk = true
            } else {
                usePromptDictionaryStore.setState({promptLibList: []})
            }

            usePromptDictionaryStore.setState({loadError: !enumOk && !promptOk})
        } catch {
            usePromptDictionaryStore.setState({loadError: true, promptLibList: [], enumList: []})
        } finally {
            usePromptDictionaryStore.setState({loaded: true})
            loadInflight = null
        }
    })()
    await loadInflight
}

export function usePromptDictionary() {
    const translate = useTranslation()
    const promptLibList = usePromptDictionaryStore((s) => s.promptLibList)
    const enumList = usePromptDictionaryStore((s) => s.enumList)
    const loaded = usePromptDictionaryStore((s) => s.loaded)
    const loadError = usePromptDictionaryStore((s) => s.loadError)

    const cameraMovementOptions = useMemo(
        () => optionsForType(promptLibList, PROMPT_TYPE.camera_movement, translate),
        [promptLibList, translate]
    )
    const shootingTechniqueOptions = useMemo(
        () => optionsForType(promptLibList, PROMPT_TYPE.shooting_technique, translate),
        [promptLibList, translate]
    )
    const compositionOptions = useMemo(
        () => optionsForType(promptLibList, PROMPT_TYPE.composition, translate),
        [promptLibList, translate]
    )
    const shotSizeOptions = useMemo(
        () => optionsForType(promptLibList, PROMPT_TYPE.shot_size, translate),
        [promptLibList, translate]
    )
    const cameraAngleOptions = useMemo(
        () => optionsForType(promptLibList, PROMPT_TYPE.camera_angle, translate),
        [promptLibList, translate]
    )
    const focalLengthOptions = useMemo(
        () => optionsForType(promptLibList, PROMPT_TYPE.focal_length, translate),
        [promptLibList, translate]
    )
    const colorToneOptions = useMemo(
        () => optionsForType(promptLibList, PROMPT_TYPE.color_tone, translate),
        [promptLibList, translate]
    )
    const lightingOptions = useMemo(
        () => optionsForType(promptLibList, PROMPT_TYPE.lighting, translate),
        [promptLibList, translate]
    )
    const techniqueOptions = useMemo(
        () => optionsForType(promptLibList, PROMPT_TYPE.exposure_blur, translate),
        [promptLibList, translate]
    )

    const aspectRatioEnumOptions = useMemo(
        () => buildEnumOptionsList(enumList, DICT_ENUM.AspectRatioEnum),
        [enumList]
    )

    const scriptTypeEnumOptions = useMemo(
        () => buildEnumOptionsList(enumList, DICT_ENUM.ScriptTypeEnum),
        [enumList]
    )

    const creationModeEnumOptions = useMemo(
        () => buildEnumOptionsList(enumList, DICT_ENUM.CreationModeEnum),
        [enumList]
    )

    const storyboardShotDensityEnumOptions = useMemo(
        () => buildShotDensityEnumOptions(enumList, translate),
        [enumList, translate]
    )

    const modelTypeEnumOptions = useMemo(
        () => buildEnumOptionsList(enumList, DICT_ENUM.ModelTypeEnum),
        [enumList]
    )

    const genModeEnumOptions = useMemo(
        () => buildEnumOptionsList(enumList, DICT_ENUM.GenModeEnum),
        [enumList]
    )

    const audioSourceEnumOptions = useMemo(
        () => buildEnumOptionsList(enumList, DICT_ENUM.AudioSourceEnum),
        [enumList]
    )

    const styleLibraryCards = useMemo(
        () => buildStyleCardsFromPromptLib(promptLibList, translate),
        [promptLibList, translate]
    )

    function enumsByType(enumType: string) {
        return enumList.find((e) => e.enumType === enumType)?.items ?? []
    }

    return {
        ensureLoaded,
        loaded,
        loadError,
        promptLibList,
        enumList,
        cameraMovementOptions,
        shootingTechniqueOptions,
        compositionOptions,
        shotSizeOptions,
        cameraAngleOptions,
        focalLengthOptions,
        colorToneOptions,
        lightingOptions,
        techniqueOptions,
        aspectRatioEnumOptions,
        scriptTypeEnumOptions,
        creationModeEnumOptions,
        storyboardShotDensityEnumOptions,
        modelTypeEnumOptions,
        genModeEnumOptions,
        audioSourceEnumOptions,
        styleLibraryCards,
        enumsByType
    }
}
