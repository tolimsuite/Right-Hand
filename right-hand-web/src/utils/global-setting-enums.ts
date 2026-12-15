import type {GlobalSettingData} from '@/types/creation'
import type {EnumDictGroup} from '@/types/business-api'

export type GlobalSettingScriptType = GlobalSettingData['scriptType']
export type GlobalSettingCreationMode = GlobalSettingData['creationMode']
export type GlobalSettingModelStrategy = GlobalSettingData['modelStrategy']

export type EnumChipOption<T extends string = string> = { value: T; label: string }

export function buildEnumChipOptions(groups: EnumDictGroup[], enumType: string): EnumChipOption[] {
    const group = groups.find((g) => g.enumType === enumType)
    return (group?.items ?? []).map((item) => ({
        value: String(item.value),
        label: String(item.desc || item.value)
    }))
}

export function normalizeScriptTypeValue(raw: string | null | undefined): GlobalSettingScriptType | null {
    if (raw === 'plot' || raw === 'story') return 'plot'
    if (raw === 'monologue' || raw === 'live-commentary') return 'monologue'
    return null
}

export function normalizeCreationModeValue(raw: string | null | undefined): GlobalSettingCreationMode | null {
    if (raw === 'i2v' || raw === 'image-to-video') return 'i2v'
    if (raw === 'multi' || raw === 'multi-parameter') return 'multi'
    if (raw === 'pro') return 'pro'
    if (raw === 'auto_grid' || raw === 'auto-grid') return 'auto_grid'
    return null
}

export function resolveProjectCreationMode(
    apiValue?: string | null,
    previous?: string | null
): GlobalSettingCreationMode {
    const fromApi = normalizeCreationModeValue(String(apiValue || '').trim())
    if (fromApi) return fromApi
    const fromPrevious = normalizeCreationModeValue(String(previous || '').trim())
    if (fromPrevious) return fromPrevious
    return 'i2v'
}

export function normalizeModelStrategyValue(raw: string | null | undefined): GlobalSettingModelStrategy | null {
    if (raw === 'economy' || raw === 'cost-saving') return 'economy'
    if (raw === 'performance' || raw === 'quality') return 'performance'
    return null
}
