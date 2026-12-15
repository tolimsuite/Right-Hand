import enUS from '@/locales/en-US/en-US'
import zhCN from '@/locales/zh-CN/zh-CN'

export const SHOT_DENSITY = {
    concise: 'concise',
    standard: 'standard',
    detailed: 'detailed'
} as const

export type ShotDensityValue = (typeof SHOT_DENSITY)[keyof typeof SHOT_DENSITY]

export const DEFAULT_SHOT_DENSITY: ShotDensityValue = SHOT_DENSITY.standard

export const SHOT_DENSITY_LOCALE_KEYS = {
    concise: {
        label: 'components.supporting.shot_density.concise',
        description: 'components.supporting.shot_density.concise_description'
    },
    standard: {
        label: 'components.supporting.shot_density.standard',
        description: 'components.supporting.shot_density.standard_description'
    },
    detailed: {
        label: 'components.supporting.shot_density.detailed',
        description: 'components.supporting.shot_density.detailed_description'
    }
} as const

const SHOT_DENSITY_VALUES = [
    SHOT_DENSITY.concise,
    SHOT_DENSITY.standard,
    SHOT_DENSITY.detailed
] as const

const SHOT_DENSITY_ALIASES = new Map<string, ShotDensityValue>()
for (const density of SHOT_DENSITY_VALUES) {
    SHOT_DENSITY_ALIASES.set(density, density)
    for (const dictionary of [zhCN, enUS]) {
        for (const key of [
            SHOT_DENSITY_LOCALE_KEYS[density].label,
            SHOT_DENSITY_LOCALE_KEYS[density].description
        ]) {
            const value = dictionary[key]
            if (value) SHOT_DENSITY_ALIASES.set(value.trim().toLowerCase(), density)
        }
    }
}

export function normalizeShotDensityValue(raw: unknown): ShotDensityValue | null {
    const value = String(raw ?? '').trim()
    if (!value) return null
    return SHOT_DENSITY_ALIASES.get(value.toLowerCase()) ?? null
}

export function shotDensityRequestMode(current: string | undefined): string {
    const density = normalizeShotDensityValue(current) ?? DEFAULT_SHOT_DENSITY
    return zhCN[SHOT_DENSITY_LOCALE_KEYS[density].label]
}
