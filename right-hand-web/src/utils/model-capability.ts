import {translate as translateGlobal} from '@/locales'
import type {UserModelListItem} from '@/types/business-api'
import {allowedParameterOptions, modelParameterConstraints} from '@/utils/model-parameter-constraints'

export interface ModelCapabilitySnapshot {
    aspectRatioOptions: string[]
    aspectRatioFromPixelSize?: boolean
    fixedImageSizeRatios?: string[]
    sizeOptions: string[]
    maxOutputCount: number
    defaultAspectRatio: string
    defaultSize: string
    defaultOutputCount: number
    durationOptions: number[]
    defaultDurationSeconds: number
    supportsDuration: boolean
    supportsAudio: boolean
    countOptions?: number[]
    audioOptions?: string[]
}

export interface VideoGenerationSettingsState {
    aspectRatio: string
    count: number
    quality: string
    duration: string
    audio: string
}

export interface SelectOption<T extends string | number = string> {
    value: T
    label: string
}

const DEFAULT_ASPECT_RATIOS = ['16:9', '9:16', '1:1']
const DEFAULT_SIZE_OPTIONS = ['1k', '2k', '4k']
const DEFAULT_VIDEO_SIZE_OPTIONS = ['720p', '1080p']
const DEFAULT_DURATION_OPTIONS = [5, 10]
const DEFAULT_MAX_COUNT = 4
const MAX_STORYBOARD_VIDEO_COUNT = 4
const CONVENTIONAL_PIXEL_RATIO_LABELS: Readonly<Record<string, string>> = {
    '7:3': '21:9',
    '3:7': '9:21'
}

const CJK_SCRIPT_RE = /[\p{Script=Han}\p{Script=Hiragana}\p{Script=Katakana}\p{Script=Hangul}]/u

type AvailableCapability = NonNullable<UserModelListItem['availableCapabilities']>[number]

export function findModelCapability(
    item: UserModelListItem | null | undefined,
    capabilityCode: string
): AvailableCapability | undefined {
    return item?.availableCapabilities?.find(
        (capability) => capability.code === capabilityCode || capability.generateMode === capabilityCode
    )
}

export function modelSupportsCapability(
    item: UserModelListItem | null | undefined,
    capabilityCode: string
): item is UserModelListItem {
    return Boolean(
        item &&
        (item.capabilityCode === capabilityCode ||
            item.generateMode === capabilityCode ||
            findModelCapability(item, capabilityCode))
    )
}

export function modelForCapability(
    item: UserModelListItem | null | undefined,
    capabilityCode: string
): UserModelListItem | null {
    if (!item) return null
    const capability = findModelCapability(item, capabilityCode)
    return {
        ...item,
        capabilityCode,
        generateMode: capability?.generateMode ?? item.generateMode,
        parameterSchema: capability?.parameterSchema ?? item.parameterSchema,
        parameterRules: capability?.parameterRules ?? item.parameterRules,
        billing: capability?.billing ?? item.billing
    }
}

const AUDIO_LABEL_KEYS: Record<string, string> = {
    silent: 'components.supporting.model_capability.audio_silent',
    with_audio: 'components.supporting.model_capability.audio_with_audio'
}

function normalizeSizeCode(raw: string): string {
    const t = String(raw || '').trim()
    if (!t) return ''
    if (/^\d+k$/i.test(t)) return t.toLowerCase()
    return t.toLowerCase()
}

export function resolveCapabilityRecord(item?: UserModelListItem | null): Record<string, unknown> {
    const raw = item?.capability as unknown
    if (!raw) return {}
    if (typeof raw === 'string') {
        try {
            const parsed = JSON.parse(raw) as unknown
            return parsed && typeof parsed === 'object' && !Array.isArray(parsed)
                ? (parsed as Record<string, unknown>)
                : {}
        } catch {
            return {}
        }
    }
    if (typeof raw === 'object' && !Array.isArray(raw)) {
        return raw as Record<string, unknown>
    }
    return {}
}

function readPromptCharacterLimit(value: unknown): number | null {
    if (typeof value !== 'number' || !Number.isFinite(value)) return null
    const limit = Math.floor(value)
    return limit >= 0 ? limit : null
}

export function resolveModelPromptCharacterLimit(
    item: UserModelListItem | null | undefined,
    prompt: string,
    fallback: number
): number {
    const capability = resolveCapabilityRecord(item)
    if (CJK_SCRIPT_RE.test(String(prompt ?? ''))) {
        const cjkLimit = readPromptCharacterLimit(capability.maxPromptCharactersCjk)
        if (cjkLimit != null) return cjkLimit
    }
    return readPromptCharacterLimit(capability.maxPromptCharacters) ?? fallback
}

function readStringOptions(raw: unknown): string[] {
    if (!Array.isArray(raw)) return []
    return [...new Set(raw.map((v) => String(v ?? '').trim()).filter(Boolean))]
}

export function resolveModelSizeOptions(item?: UserModelListItem | null): string[] {
    const cap = resolveCapabilityRecord(item)
    const fromCap = readStringOptions(cap.sizeOptions)
    if (fromCap.length) return fromCap
    const root = item as (UserModelListItem & {sizeOptions?: unknown}) | null | undefined
    return readStringOptions(root?.sizeOptions)
}

export function resolveModelAspectRatioOptions(item?: UserModelListItem | null): string[] {
    const cap = resolveCapabilityRecord(item)
    return readStringOptions(cap.aspectRatioOptions)
}

export function pickMatchedOption(
    current: string | null | undefined,
    options: string[],
    fallback?: string | null
): string {
    if (!options.length) return String(fallback || current || '').trim()
    const cur = String(current || '').trim()
    if (cur) {
        const hit = options.find((o) => o.toLowerCase() === cur.toLowerCase())
        if (hit) return hit
    }
    const fb = String(fallback || '').trim()
    if (fb) {
        const hit = options.find((o) => o.toLowerCase() === fb.toLowerCase())
        if (hit) return hit
    }
    return options[0] || ''
}

export function resolveImageGenParamsForModel(
    current: {resolution?: string | null; aspectRatio?: string | null},
    item?: UserModelListItem | null,
    opts?: {forceModelDefaults?: boolean}
): {resolution: string; aspectRatio: string} {
    const cap = resolveCapabilityRecord(item)
    const sizeOpts = resolveModelSizeOptions(item)
    const ratioOpts = resolveModelAspectRatioOptions(item)
    const defaultSize = String(cap.defaultSize || item?.defaultSizeCode || '').trim()
    const defaultRatio = String(cap.defaultAspectRatio || item?.defaultAspectRatio || '').trim()
    const force = Boolean(opts?.forceModelDefaults)
    const fixed = resolveFixedImageSizeSelection(
        parseModelCapability(item),
        force
            ? {}
            : {
                  aspectRatio: current.aspectRatio,
                  quality: current.resolution
              }
    )
    if (fixed) return {resolution: fixed.quality, aspectRatio: fixed.aspectRatio}
    return {
        resolution: pickMatchedOption(force ? '' : current.resolution, sizeOpts, defaultSize),
        aspectRatio: pickMatchedOption(force ? '' : current.aspectRatio, ratioOpts, defaultRatio)
    }
}

export function resolveImageGenParamsFromAgentDefaults(
    current: {resolution?: string | null; aspectRatio?: string | null},
    item?: UserModelListItem | null
): {resolution: string; aspectRatio: string} {
    const modelDefaults = resolveImageGenParamsForModel({}, item, {
        forceModelDefaults: true
    })
    const fixed = resolveFixedImageSizeSelection(parseModelCapability(item), {
        aspectRatio: current.aspectRatio,
        quality: current.resolution
    })
    if (fixed) return {resolution: fixed.quality, aspectRatio: fixed.aspectRatio}
    return {
        resolution: String(current.resolution || '').trim() || modelDefaults.resolution,
        aspectRatio: String(current.aspectRatio || '').trim() || modelDefaults.aspectRatio
    }
}

export function rankSizeCode(raw: string): number {
    const n = normalizeSizeCode(raw)
    if (!n) return -1
    const mk = n.match(/^(\d+)k$/)
    if (mk) return Number(mk[1])
    if (n === '720p') return 720
    if (n === '1080p') return 1080
    return 0
}

export function resolveUpscaleResolutionFromModel(
    item?: UserModelListItem | null,
    format: 'lower' | 'upper' = 'lower'
): string {
    const cap = resolveCapabilityRecord(item)
    const sizeOptions = resolveModelSizeOptions(item)

    let bestRaw = ''
    let bestRank = -1
    for (const raw of sizeOptions) {
        const rank = rankSizeCode(raw)
        if (rank > bestRank) {
            bestRank = rank
            bestRaw = raw
        }
    }
    if (!bestRaw) {
        bestRaw = String(item?.defaultSizeCode || cap.defaultSize || '').trim()
    }

    const fallback = format === 'upper' ? '2K' : '2k'
    if (!bestRaw) return fallback
    const normalized = normalizeSizeCode(bestRaw)
    if (format === 'upper') {
        return /^\d+k$/.test(normalized) ? normalized.toUpperCase() : bestRaw
    }
    return normalized || fallback
}

export function resolveMaxDefaultSizeCodeFromModels(
    models: UserModelListItem[],
    format: 'lower' | 'upper' = 'lower'
): string {
    let bestRaw = ''
    let bestRank = -1
    for (const item of models) {
        const code = resolveUpscaleResolutionFromModel(item, format)
        const rank = rankSizeCode(code)
        if (rank > bestRank) {
            bestRank = rank
            bestRaw = code
        }
    }
    const fallback = format === 'upper' ? '2K' : '2k'
    if (!bestRaw) return fallback
    const normalized = normalizeSizeCode(bestRaw)
    if (format === 'upper') {
        return /^\d+k$/.test(normalized) ? normalized.toUpperCase() : bestRaw
    }
    return normalized || fallback
}

function formatSizeLabel(code: string): string {
    const n = normalizeSizeCode(code)
    if (/^\d+k$/.test(n)) return n.toUpperCase()
    return code
}

export function parseModelCapability(
    item?: UserModelListItem | null,
    parameters?: Record<string, unknown>,
    allowAutomaticDuration = false
): ModelCapabilitySnapshot {
    const cap = resolveCapabilityRecord(item)
    const aspectFromCap = resolveModelAspectRatioOptions(item)
    const sizeFromCap = resolveModelSizeOptions(item).map(normalizeSizeCode).filter(Boolean)

    const aspectRatioOptions =
        aspectFromCap.length > 0 ? aspectFromCap : item?.supportsAspectRatio === false ? [] : [...DEFAULT_ASPECT_RATIOS]

    const rawSizes =
        sizeFromCap.length > 0
            ? sizeFromCap
            : item?.defaultSizeCode
              ? [normalizeSizeCode(String(item.defaultSizeCode))]
              : [...DEFAULT_SIZE_OPTIONS]

    const sizeOptions = [...new Set(rawSizes.filter(Boolean))]
    const maxFromItem = Number(item?.maxOutputCount)
    const maxOutputCount =
        Number.isFinite(maxFromItem) && maxFromItem > 0 ? Math.min(Math.floor(maxFromItem), 9) : DEFAULT_MAX_COUNT

    const defaultAspectRatio =
        String(cap.defaultAspectRatio ?? item?.defaultAspectRatio ?? aspectRatioOptions[0] ?? '16:9').trim() || '16:9'

    const defaultSizeRaw = String(cap.defaultSize ?? item?.defaultSizeCode ?? sizeOptions[0] ?? '2k')
    const defaultSize = normalizeSizeCode(defaultSizeRaw) || sizeOptions[0] || '2k'

    const defaultOut = Number(item?.defaultOutputCount ?? cap.defaultOutputCount)
    const defaultOutputCount = Number.isFinite(defaultOut) && defaultOut > 0 ? Math.floor(defaultOut) : 1

    const durationFromCap = Array.isArray(cap.durationOptions)
        ? (cap.durationOptions as number[])
              .map((n) => Number(n))
              .filter((n) => Number.isFinite(n) && (n > 0 || (allowAutomaticDuration && n === -1)))
        : []
    const durationOptions =
        durationFromCap.length > 0
            ? [...new Set(durationFromCap)]
            : item?.supportsDuration === false
              ? []
              : [...DEFAULT_DURATION_OPTIONS]

    const defaultDur = Number(cap.defaultDurationSeconds ?? item?.defaultDurationSeconds)
    const defaultDurationSeconds =
        Number.isFinite(defaultDur) &&
        (defaultDur > 0 || (allowAutomaticDuration && defaultDur === -1)) &&
        durationOptions.includes(defaultDur)
            ? Math.floor(defaultDur)
            : (durationOptions[0] ?? 5)

    const supportsDuration = item?.supportsDuration !== false && durationOptions.length > 0
    const supportsAudio = resolveModelSupportsAudio(item)

    const snapshot: ModelCapabilitySnapshot = {
        aspectRatioOptions,
        aspectRatioFromPixelSize:
            item?.supportsAspectRatio === false && sizeOptions.some((size) => /^\d+x\d+$/.test(size)),
        sizeOptions: sizeOptions.length ? sizeOptions : [...DEFAULT_SIZE_OPTIONS],
        maxOutputCount,
        defaultAspectRatio,
        defaultSize,
        defaultOutputCount,
        durationOptions,
        defaultDurationSeconds,
        supportsDuration,
        supportsAudio
    }
    const constraints = modelParameterConstraints(item, parameters)
    const ratioConstraint = constraints.get('aspectRatio') ?? constraints.get('options.aspectRatio')
    snapshot.aspectRatioOptions = allowedParameterOptions(snapshot.aspectRatioOptions, ratioConstraint)
    if (item?.supportsAspectRatio !== false && (aspectFromCap.length || ratioConstraint?.choices?.length)) {
        const configured = aspectFromCap.length ? aspectFromCap : readStringOptions(ratioConstraint?.choices)
        snapshot.fixedImageSizeRatios = allowedParameterOptions(configured, ratioConstraint)
    }
    snapshot.sizeOptions = allowedParameterOptions(
        snapshot.sizeOptions,
        constraints.get('size') ?? constraints.get('options.size') ?? constraints.get('options.resolution')
    )
    snapshot.durationOptions = allowedParameterOptions(snapshot.durationOptions, constraints.get('durationSeconds'))
    snapshot.supportsDuration = item?.supportsDuration !== false && snapshot.durationOptions.length > 0
    if (!snapshot.durationOptions.includes(snapshot.defaultDurationSeconds))
        snapshot.defaultDurationSeconds = snapshot.durationOptions[0] ?? 5
    const countConstraint = constraints.get('expectedImageCount')
    if (countConstraint)
        snapshot.countOptions = allowedParameterOptions(
            Array.from({length: snapshot.maxOutputCount}, (_, index) => index + 1),
            countConstraint
        )
    const audioConstraint = constraints.get('audio')
    if (audioConstraint) {
        snapshot.audioOptions = allowedParameterOptions([false, true], audioConstraint).map((value) =>
            value ? 'with_audio' : 'silent'
        )
        if (audioConstraint.forbidden) snapshot.supportsAudio = false
    }
    return snapshot
}

export function resolveModelSupportsAudio(item?: UserModelListItem | null): boolean {
    const cap = resolveCapabilityRecord(item)
    return cap.supportsAudio === true
}

export function parseVideoQualityOptions(item?: UserModelListItem | null): string[] {
    const snapshot = parseModelCapability(item)
    const sizes = snapshot.sizeOptions.map((s) => String(s || '').trim()).filter(Boolean)
    if (sizes.length) return sizes
    return [...DEFAULT_VIDEO_SIZE_OPTIONS]
}

export function buildAspectRatioSelectOptions(
    snapshot: ModelCapabilitySnapshot,
    size?: string
): SelectOption<string>[] {
    if (snapshot.aspectRatioFromPixelSize) {
        const ratio = imagePixelAspectRatio(size || snapshot.defaultSize)
        if (ratio) {
            const name = CONVENTIONAL_PIXEL_RATIO_LABELS[ratio] ?? ratio
            return [{value: name, label: name}]
        }
    }
    return snapshot.aspectRatioOptions.map((value) => ({value, label: value}))
}

function imagePixelDimensions(size: string): [number, number] | undefined {
    const match = /^(\d+)\s*[x×*]\s*(\d+)$/i.exec(size.trim())
    if (!match) return undefined
    const width = Number(match[1])
    const height = Number(match[2])
    return Number.isSafeInteger(width) && Number.isSafeInteger(height) && width > 0 && height > 0
        ? [width, height]
        : undefined
}

function imagePixelAspectRatio(size: string): string | undefined {
    const dimensions = imagePixelDimensions(size)
    if (!dimensions) return undefined
    const [width, height] = dimensions
    let a = width
    let b = height
    while (b) [a, b] = [b, a % b]
    return `${width / a}:${height / a}`
}

function imageRatioKey(ratio?: string | null): string | undefined {
    return ratio === 'auto' ? ratio : imagePixelAspectRatio(ratio?.replace(':', 'x') ?? '')
}

function imagePixelTier(size: string): string {
    const dimensions = imagePixelDimensions(size)
    if (!dimensions) return formatSizeLabel(size)
    const longEdge = Math.max(...dimensions)
    if (longEdge >= 3840) return '4K'
    if (longEdge >= 2048) return '2K'
    if (longEdge >= 1024) return '1K'
    return Math.min(...dimensions) === 480 ? '480p' : 'SD'
}

export function resolveFixedImageSizeSelection(
    snapshot: ModelCapabilitySnapshot,
    current: {aspectRatio?: string | null; quality?: string | null}
):
    | {
          aspectRatio: string
          quality: string
          ratioOptions: SelectOption[]
          qualityOptions: SelectOption[]
      }
    | undefined {
    const presets = snapshot.sizeOptions.filter((size) => size !== 'auto')
    if (!presets.length || presets.some((size) => !imagePixelDimensions(size))) return undefined

    const sizesByRatio = new Map<string, string[]>()
    const allowedRatios = snapshot.fixedImageSizeRatios
    const namesByRatio = new Map<string, string>()
    for (const name of allowedRatios ?? []) {
        const key = imageRatioKey(name)
        if (key && !namesByRatio.has(key)) namesByRatio.set(key, name)
    }
    const ratioName = (key: string) => namesByRatio.get(key) ?? CONVENTIONAL_PIXEL_RATIO_LABELS[key] ?? key
    for (const size of presets) {
        const ratio = imagePixelAspectRatio(size)!
        if (allowedRatios && !namesByRatio.has(ratio)) continue
        const sizes = sizesByRatio.get(ratio) ?? []
        sizes.push(size)
        sizesByRatio.set(ratio, sizes)
    }
    if (allowedRatios?.includes('auto') && snapshot.sizeOptions.includes('auto')) sizesByRatio.set('auto', ['auto'])
    if (!sizesByRatio.size) return undefined

    const ratios = [...sizesByRatio.keys()]
    const candidate = normalizeSizeCode(current.quality ?? '')
    const ratioFromSize = imagePixelAspectRatio(candidate)
    const selectedRatio = [
        imageRatioKey(current.aspectRatio),
        ratioFromSize,
        imageRatioKey(snapshot.defaultAspectRatio),
        ...ratios
    ].find((ratio): ratio is string => Boolean(ratio && sizesByRatio.has(ratio)))!
    const sizes = sizesByRatio.get(selectedRatio)!
    const tier = imagePixelTier(candidate)
    const quality = [
        candidate,
        sizes.find((size) => imagePixelTier(size) === tier),
        snapshot.defaultSize,
        ...sizes
    ].find((size): size is string => Boolean(size && sizes.includes(size)))!
    const tiers = sizes.map(imagePixelTier)

    return {
        aspectRatio: ratioName(selectedRatio),
        quality,
        ratioOptions: ratios.map((ratio) => {
            const value = ratioName(ratio)
            return {
                value,
                label:
                    value === 'auto' ? translateGlobal('components.supporting.utils.model.capability.34c3352a') : value
            }
        }),
        qualityOptions: sizes.map((value, index) => ({
            value,
            label:
                value === 'auto'
                    ? translateGlobal('components.supporting.utils.model.capability.34c3352a')
                    : tiers.indexOf(tiers[index]) === tiers.lastIndexOf(tiers[index])
                      ? tiers[index]
                      : `${tiers[index]} · ${value.replace(/[x×*]/, ' × ')}`
        }))
    }
}

export function buildCountSelectOptions(snapshot: ModelCapabilitySnapshot): SelectOption<number>[] {
    const max = Math.max(1, snapshot.maxOutputCount)
    return (snapshot.countOptions ?? Array.from({length: max}, (_, i) => i + 1)).map((value) => ({
        value,
        label: translateGlobal('components.supporting.utils.model.capability.b74d2b6a', {p0: value ?? ''})
    }))
}

export function buildQualitySelectOptions(
    snapshot: ModelCapabilitySnapshot,
    opts?: {include3k?: boolean}
): SelectOption<string>[] {
    const include3k = opts?.include3k ?? true
    return snapshot.sizeOptions
        .filter((code) => include3k || code !== '3k')
        .map((value) => ({value, label: formatSizeLabel(value)}))
}

export function buildVideoQualitySelectOptions(snapshot: ModelCapabilitySnapshot): SelectOption<string>[] {
    const sizes = snapshot.sizeOptions.map((s) => String(s || '').trim()).filter(Boolean)
    return sizes.map((value) => ({
        value: value.toLowerCase(),
        label: /^\d+p$/i.test(value) ? value.toUpperCase() : formatSizeLabel(value)
    }))
}

export function buildDurationSelectOptions(snapshot: ModelCapabilitySnapshot): SelectOption<string>[] {
    return snapshot.durationOptions.map((sec) => ({
        value: String(sec),
        label: sec === -1 ? translateGlobal('components.supporting.utils.model.capability.34c3352a') : `${sec} s`
    }))
}

export function buildVideoCountSelectOptions(snapshot: ModelCapabilitySnapshot): SelectOption<number>[] {
    const max = Math.min(MAX_STORYBOARD_VIDEO_COUNT, Math.max(1, snapshot.maxOutputCount || MAX_STORYBOARD_VIDEO_COUNT))
    return Array.from({length: max}, (_, i) => {
        const n = i + 1
        return {
            value: n,
            label: translateGlobal('components.supporting.utils.model.capability.774c283a', {p0: n ?? ''})
        }
    })
}

export function buildAudioSelectOptions(supportsAudio = true, allowed?: string[]): SelectOption<string>[] {
    if (!supportsAudio) return []
    return Object.entries(AUDIO_LABEL_KEYS)
        .filter(([value]) => allowed == null || allowed.includes(value))
        .map(([value, labelKey]) => ({value, label: translateGlobal(labelKey)}))
}

export function resolveGenerateAudioFlag(wantAudio: boolean, supportsAudio: boolean): boolean {
    return wantAudio && supportsAudio
}

export function mergeAspectRatioLabels(
    values: string[],
    enumLabels: {value: string; label: string}[]
): SelectOption<string>[] {
    const labelMap = new Map(enumLabels.map((o) => [o.value, o.label]))
    return values.map((value) => ({
        value,
        label: labelMap.get(value)
            ? translateGlobal('components.shared.5fbf78a8', {
                  p0: value,
                  p1: labelMap.get(value)
              })
            : value
    }))
}

export function coerceVideoGenerationSettings(
    current: VideoGenerationSettingsState,
    snapshot: ModelCapabilitySnapshot
): VideoGenerationSettingsState {
    const ratios = buildAspectRatioSelectOptions(snapshot)
    const counts = buildVideoCountSelectOptions(snapshot)
    const qualities = buildVideoQualitySelectOptions(snapshot)
    const durations = buildDurationSelectOptions(snapshot)
    const audios = buildAudioSelectOptions(snapshot.supportsAudio, snapshot.audioOptions)

    let aspectRatio = current.aspectRatio
    if (!ratios.some((o) => o.value === aspectRatio)) {
        aspectRatio = ratios.some((o) => o.value === snapshot.defaultAspectRatio)
            ? snapshot.defaultAspectRatio
            : (ratios[0]?.value ?? '16:9')
    }

    let count = current.count
    if (!counts.some((o) => o.value === count)) {
        count = counts.some((o) => o.value === snapshot.defaultOutputCount)
            ? Math.min(snapshot.defaultOutputCount, MAX_STORYBOARD_VIDEO_COUNT)
            : (counts[0]?.value ?? 1)
    }

    let quality = normalizeSizeCode(current.quality)
    if (!qualities.some((o) => o.value === quality)) {
        const def = normalizeSizeCode(snapshot.defaultSize)
        quality = qualities.some((o) => o.value === def) ? def : (qualities[0]?.value ?? '1080p')
    }

    let duration = current.duration
    if (!durations.length) {
        duration = String(snapshot.defaultDurationSeconds)
    } else if (!durations.some((o) => o.value === duration)) {
        const def = String(snapshot.defaultDurationSeconds)
        duration = durations.some((o) => o.value === def) ? def : (durations[0]?.value ?? '5')
    }

    let audio = current.audio
    if (!snapshot.supportsAudio) {
        audio = 'silent'
    } else if (!audios.some((o) => o.value === audio)) {
        audio = audios.some((option) => option.value === 'with_audio') ? 'with_audio' : (audios[0]?.value ?? 'silent')
    }

    return {aspectRatio, count, quality, duration, audio}
}

export function coerceGenerationSettings(
    current: {aspectRatio: string; count: number; quality: string},
    snapshot: ModelCapabilitySnapshot,
    opts?: {include3k?: boolean}
): {aspectRatio: string; count: number; quality: string} {
    const counts = buildCountSelectOptions(snapshot)
    const fixed = resolveFixedImageSizeSelection(snapshot, current)
    const qualities = buildQualitySelectOptions(snapshot, opts)
    const quality =
        fixed?.quality ??
        (qualities.length
            ? pickMatchedOption(
                  current.quality,
                  qualities.map((option) => option.value),
                  snapshot.defaultSize
              )
            : '2k')
    const ratios = buildAspectRatioSelectOptions(snapshot, quality)
    const aspectRatio =
        fixed?.aspectRatio ??
        (ratios.length
            ? pickMatchedOption(
                  current.aspectRatio,
                  ratios.map((option) => option.value),
                  snapshot.defaultAspectRatio
              )
            : '16:9')

    let count = current.count
    if (!counts.some((o) => o.value === count)) {
        count = counts.some((o) => o.value === snapshot.defaultOutputCount)
            ? snapshot.defaultOutputCount
            : (counts[0]?.value ?? 1)
    }

    return {aspectRatio, count, quality}
}
