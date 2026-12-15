import {translate as translateGlobal} from '@/locales'


export interface ResolveVideoDurationOptionInput {
    recommendedDurationSeconds?: number | null
    durationOptions?: number[] | null
    defaultDurationSeconds?: number | null
}

function toPositiveInt(raw: unknown): number | null {
    const n = Number(raw)
    if (!Number.isFinite(n) || n <= 0) return null
    return Math.floor(n)
}

export function readRecommendedDurationSeconds(
    row: { recommendedDurationSeconds?: number | null } | null | undefined
): number | null {
    return toPositiveInt(row?.recommendedDurationSeconds)
}

function normalizeDurationOptions(raw?: number[] | null): number[] {
    if (!Array.isArray(raw) || !raw.length) return []
    const list = raw
        .map((n) => toPositiveInt(n))
        .filter((n): n is number => n != null)
    return [...new Set(list)].sort((a, b) => a - b)
}

export function resolveVideoDurationOption(input: ResolveVideoDurationOptionInput): number {
    const options = normalizeDurationOptions(input.durationOptions)
    const recommended = toPositiveInt(input.recommendedDurationSeconds)
    const modelDefault = toPositiveInt(input.defaultDurationSeconds)

    if (recommended == null) {
        if (modelDefault != null) {
            if (!options.length) return modelDefault
            if (options.includes(modelDefault)) return modelDefault
            const ceilDefault = options.find((sec) => sec >= modelDefault)
            return ceilDefault ?? options[options.length - 1]!
        }
        return options[0] ?? 5
    }

    if (!options.length) return recommended
    if (options.includes(recommended)) return recommended
    const ceil = options.find((sec) => sec >= recommended)
    return ceil ?? options[options.length - 1]!
}

export function buildRecommendedDurationTipText(
    selectedSeconds: number | string | null | undefined,
    recommendedSeconds: number | null | undefined
): string {
    const recommended = toPositiveInt(recommendedSeconds)
    if (recommended == null) return ''
    const selected = toPositiveInt(selectedSeconds)
    if (selected != null && selected === recommended) return translateGlobal('components.supporting.utils.resolve.video.duration.option.03c707be')
    return translateGlobal('components.supporting.utils.resolve.video.duration.option.070cac1a', {p0: (recommended) ?? ''})
}
