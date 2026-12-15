export const STUDIO_BENCH_TEXTURE_PRESET_IDS = {
    film: 'film',
    realistic: 'realistic',
    anime: 'anime',
    portrait: 'portrait',
    cinematicLighting: 'cinematic_lighting'
} as const

export const STUDIO_BENCH_SHOT_SIZE_IDS = {
    closeUp: 'close_up',
    medium: 'medium',
    wide: 'wide'
} as const

export const STUDIO_BENCH_CAMERA_HEIGHT_IDS = {
    low: 'low',
    eyeLevel: 'eye_level',
    high: 'high'
} as const

export const STUDIO_BENCH_MOOD_IDS = {
    tense: 'tense',
    warm: 'warm',
    lonely: 'lonely'
} as const

export const STUDIO_BENCH_TEXTURE_PRESET_OPTIONS = [
    {
        id: STUDIO_BENCH_TEXTURE_PRESET_IDS.film,
        labelKey: 'components.studio.composer.studio.bench.panel.b2548f4f',
        legacyValues: ['\u80f6\u7247']
    },
    {
        id: STUDIO_BENCH_TEXTURE_PRESET_IDS.realistic,
        labelKey: 'components.studio.composer.studio.bench.panel.f451d6f6',
        legacyValues: ['\u5199\u5b9e']
    },
    {
        id: STUDIO_BENCH_TEXTURE_PRESET_IDS.anime,
        labelKey: 'components.studio.composer.studio.bench.panel.2f768c00',
        legacyValues: ['\u52a8\u6f2b\u8d28\u611f']
    }
] as const

const TEXTURE_PRESET_LEGACY_ALIASES = new Map<string, string>([
    ...STUDIO_BENCH_TEXTURE_PRESET_OPTIONS.flatMap((option) =>
        option.legacyValues.map((value) => [value, option.id] as const)
    ),
    ['\u4eba\u50cf\u8d28\u611f', STUDIO_BENCH_TEXTURE_PRESET_IDS.portrait],
    ['\u7535\u5f71\u5149\u5f71', STUDIO_BENCH_TEXTURE_PRESET_IDS.cinematicLighting]
])

export const STUDIO_BENCH_SHOT_SIZE_OPTIONS = [
    {
        id: STUDIO_BENCH_SHOT_SIZE_IDS.closeUp,
        labelKey: 'components.studio.composer.studio.bench.panel.8f048c95',
        legacyValues: ['\u7279\u5199']
    },
    {
        id: STUDIO_BENCH_SHOT_SIZE_IDS.medium,
        labelKey: 'components.studio.composer.studio.bench.panel.0a4bddec',
        legacyValues: ['\u4e2d\u666f']
    },
    {
        id: STUDIO_BENCH_SHOT_SIZE_IDS.wide,
        labelKey: 'components.studio.composer.studio.bench.panel.a57551d0',
        legacyValues: ['\u5168\u666f']
    }
] as const

const SHOT_SIZE_LEGACY_ALIASES = new Map<string, string>(
    STUDIO_BENCH_SHOT_SIZE_OPTIONS.flatMap((option) =>
        option.legacyValues.map((value) => [value, option.id] as const)
    )
)

export const STUDIO_BENCH_CAMERA_HEIGHT_OPTIONS = [
    {
        id: STUDIO_BENCH_CAMERA_HEIGHT_IDS.low,
        labelKey: 'components.studio.composer.studio.bench.panel.5d47bf33',
        legacyValues: ['\u4f4e\u673a\u4f4d']
    },
    {
        id: STUDIO_BENCH_CAMERA_HEIGHT_IDS.eyeLevel,
        labelKey: 'components.studio.composer.studio.bench.panel.f3ceceba',
        legacyValues: ['\u5e73\u89c6']
    },
    {
        id: STUDIO_BENCH_CAMERA_HEIGHT_IDS.high,
        labelKey: 'components.studio.composer.studio.bench.panel.45d98f6c',
        legacyValues: ['\u4fef\u62cd']
    }
] as const

const CAMERA_HEIGHT_LEGACY_ALIASES = new Map<string, string>(
    STUDIO_BENCH_CAMERA_HEIGHT_OPTIONS.flatMap((option) =>
        option.legacyValues.map((value) => [value, option.id] as const)
    )
)

export const STUDIO_BENCH_MOOD_OPTIONS = [
    {
        id: STUDIO_BENCH_MOOD_IDS.tense,
        labelKey: 'components.studio.composer.studio.bench.panel.c953054a',
        legacyValues: ['\u7d27\u5f20']
    },
    {
        id: STUDIO_BENCH_MOOD_IDS.warm,
        labelKey: 'components.studio.composer.studio.bench.panel.f52b4355',
        legacyValues: ['\u6e29\u6696']
    },
    {
        id: STUDIO_BENCH_MOOD_IDS.lonely,
        labelKey: 'components.studio.composer.studio.bench.panel.fafdc294',
        legacyValues: ['\u5b64\u72ec']
    }
] as const

const MOOD_LEGACY_ALIASES = new Map<string, string>(
    STUDIO_BENCH_MOOD_OPTIONS.flatMap((option) =>
        option.legacyValues.map((value) => [value, option.id] as const)
    )
)

export function normalizeStudioBenchTexturePreset(value: string | undefined): string | undefined {
    if (!value) return undefined
    return TEXTURE_PRESET_LEGACY_ALIASES.get(value) ?? value
}

export function normalizeStudioBenchShotSize(value: string | undefined): string | undefined {
    if (!value) return undefined
    return SHOT_SIZE_LEGACY_ALIASES.get(value) ?? value
}

export function normalizeStudioBenchCameraHeight(value: string | undefined): string | undefined {
    if (!value) return undefined
    return CAMERA_HEIGHT_LEGACY_ALIASES.get(value) ?? value
}

export function normalizeStudioBenchMoods(values: readonly string[] | undefined): string[] {
    const normalized: string[] = []
    for (const value of values ?? []) {
        const next = MOOD_LEGACY_ALIASES.get(value) ?? value
        if (!normalized.includes(next)) normalized.push(next)
    }
    return normalized
}
