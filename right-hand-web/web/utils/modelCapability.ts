import type { UserModelListItem } from '~/types/business-api'
import type { ModelParameter } from '~/types/modelParameters'
import { allowedParameterOptions, modelParameterConstraints } from '~/utils/modelParameterConstraints'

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
  /** 是否支持音画同出；仅 capability.supportsAudio === true 时为 true */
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

const MAX_STORYBOARD_VIDEO_COUNT = 4
const MAX_SCHEMA_DURATION_OPTIONS = 100
const MAX_SCHEMA_COUNT_OPTIONS = 100
const RATIO_FIELD_NAMES = ['aspect_ratio', 'ratio', 'aspectRatio'] as const
const VIDEO_QUALITY_FIELD_NAMES = ['resolution', 'quality', 'size'] as const
const IMAGE_QUALITY_FIELD_NAMES = ['size', 'resolution', 'quality', 'area'] as const
const DURATION_FIELD_NAMES = ['duration', 'durationSeconds'] as const
const AUDIO_FIELD_NAMES = ['audio', 'generate_audio', 'generate_audio_switch'] as const
const COUNT_FIELD_NAMES = ['n', 'expectedImageCount'] as const
const CONVENTIONAL_PIXEL_RATIO_LABELS: Readonly<Record<string, string>> = {
  '7:3': '21:9',
  '3:7': '9:21'
}

const CJK_SCRIPT_RE = /[\p{Script=Han}\p{Script=Hiragana}\p{Script=Katakana}\p{Script=Hangul}]/u

type AvailableCapability = NonNullable<UserModelListItem['availableCapabilities']>[number]

/**
 * 模型列表的顶层能力仅表示默认能力；业务入口必须同时检查 availableCapabilities。
 * listByFunc 与按 generateMode 查询都可能返回顶层 capabilityCode 为空的多能力模型。
 */
export function findModelCapability(
  item: UserModelListItem | null | undefined,
  capabilityCode: string
): AvailableCapability | undefined {
  return item?.availableCapabilities?.find((capability) =>
    capability.code === capabilityCode || capability.generateMode === capabilityCode
  )
}

export function modelSupportsCapability(
  item: UserModelListItem | null | undefined,
  capabilityCode: string
): item is UserModelListItem {
  return Boolean(item && (
    item.capabilityCode === capabilityCode
    || item.generateMode === capabilityCode
    || findModelCapability(item, capabilityCode)
  ))
}

/** 把当前业务能力的参数定义投影到顶层，供公共参数解析器按实际入口收窄选项。 */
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

const DEFAULT_AUDIO_OPTIONS: SelectOption<string>[] = [
  { value: 'silent', label: '无声视频' },
  { value: 'with_audio', label: '带音频' }
]

function normalizeSizeCode(raw: string): string {
  const t = String(raw || '').trim()
  if (!t) return ''
  if (/^\d+k$/i.test(t)) return t.toLowerCase()
  return t.toLowerCase()
}

/** capability 可能是对象，少数网关/缓存场景仍可能是 JSON 字符串 */
export function resolveCapabilityRecord(
  item?: UserModelListItem | null
): Record<string, unknown> {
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

/**
 * 与服务端 ModelCapabilityValidator.validatePrompt 保持同一字段优先级：
 * 内容含中日韩文字时优先 maxPromptCharactersCjk，否则读取 maxPromptCharacters。
 */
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

/** 清晰度下拉：legacy capability 优先，缺失时读取当前 parameterSchema 的真实 choices。 */
export function resolveModelSizeOptions(item?: UserModelListItem | null): string[] {
  const cap = resolveCapabilityRecord(item)
  const fromCap = readStringOptions(cap.sizeOptions)
  if (fromCap.length) return fromCap
  const root = item as (UserModelListItem & { sizeOptions?: unknown }) | null | undefined
  const fromRoot = readStringOptions(root?.sizeOptions)
  if (fromRoot.length) return fromRoot
  const schema = Array.isArray(item?.parameterSchema) ? item.parameterSchema : []
  if (!item || schema.length === 0) return []
  const qualityField = selectSchemaFields(item, schema).qualityField
  return [...new Set(readStringOptions(qualityField?.choices).map(normalizeSizeCode).filter(Boolean))]
}

/** 比例下拉：legacy capability 优先，缺失时读取 aspect_ratio/ratio/aspectRatio 的真实 choices。 */
export function resolveModelAspectRatioOptions(item?: UserModelListItem | null): string[] {
  const cap = resolveCapabilityRecord(item)
  const fromCap = readStringOptions(cap.aspectRatioOptions)
  if (fromCap.length) return fromCap
  const schema = Array.isArray(item?.parameterSchema) ? item.parameterSchema : []
  if (schema.length === 0) return []
  return readStringOptions(findSchemaField(schema, RATIO_FIELD_NAMES)?.choices)
}

/** 在选项中按忽略大小写匹配；未命中则回退 default → 首项 */
export function pickMatchedOption(
  current: string | null | undefined,
  options: string[],
  fallback?: string | null
): string {
  // 无选项列表时优先用模型默认值（如 defaultAspectRatio），不保留非法旧值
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

/**
 * 按模型 capability 解析清晰度 / 比例。
 * - 默认：保留仍合法的旧值（加载已保存配置）
 * - forceModelDefaults：忽略旧值，强制回落模型 defaultSize / defaultAspectRatio（切换模型）
 */
export function resolveImageGenParamsForModel(
  current: { resolution?: string | null; aspectRatio?: string | null },
  item?: UserModelListItem | null,
  opts?: { forceModelDefaults?: boolean }
): { resolution: string; aspectRatio: string } {
  const cap = resolveCapabilityRecord(item)
  const sizeOpts = resolveModelSizeOptions(item)
  const ratioOpts = resolveModelAspectRatioOptions(item)
  const defaultSize = String(cap.defaultSize || item?.defaultSizeCode || '').trim()
  const defaultRatio = String(cap.defaultAspectRatio || item?.defaultAspectRatio || '').trim()
  const force = Boolean(opts?.forceModelDefaults)
  const fixed = resolveFixedImageSizeSelection(parseModelCapability(item), force ? {} : {
    aspectRatio: current.aspectRatio,
    quality: current.resolution
  })
  if (fixed) return { resolution: fixed.quality, aspectRatio: fixed.aspectRatio }
  return {
    resolution: pickMatchedOption(force ? '' : current.resolution, sizeOpts, defaultSize),
    aspectRatio: pickMatchedOption(force ? '' : current.aspectRatio, ratioOpts, defaultRatio)
  }
}

/**
 * 生成配置 GET 的智能体级默认值优先于模型 capability 默认值。
 * 下拉选项仍由模型 capability 提供；这里只负责弹窗首次回显，不能因为
 * 智能体配置的值不等于模型 defaultSize/defaultAspectRatio 就将其覆盖。
 */
export function resolveImageGenParamsFromAgentDefaults(
  current: { resolution?: string | null; aspectRatio?: string | null },
  item?: UserModelListItem | null
): { resolution: string; aspectRatio: string } {
  const modelDefaults = resolveImageGenParamsForModel({}, item, {
    forceModelDefaults: true
  })
  const fixed = resolveFixedImageSizeSelection(parseModelCapability(item), {
    aspectRatio: current.aspectRatio,
    quality: current.resolution
  })
  if (fixed) return { resolution: fixed.quality, aspectRatio: fixed.aspectRatio }
  return {
    resolution: String(current.resolution || '').trim() || modelDefaults.resolution,
    aspectRatio: String(current.aspectRatio || '').trim() || modelDefaults.aspectRatio
  }
}

/** 图片清晰度档位排序（1k < 2k < 4k < 8k） */
export function rankSizeCode(raw: string): number {
  const n = normalizeSizeCode(raw)
  if (!n) return -1
  const mk = n.match(/^(\d+)k$/)
  if (mk) return Number(mk[1])
  if (n === '720p') return 720
  if (n === '1080p') return 1080
  return 0
}

/** 变清晰：按接口文档 priority 解析模型 resolution（优先 sizeOptions 最高档，否则 defaultSizeCode） */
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

/** 从 image_upscale 模型池取各模型最高 resolution 的最大值 */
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

/** 从 listByFunc / model/list 单项解析生成配置下拉数据源 */
export function parseModelCapability(item?: UserModelListItem | null, parameters?: Record<string, unknown>, allowAutomaticDuration = false): ModelCapabilitySnapshot {
  const schema = Array.isArray(item?.parameterSchema) ? item.parameterSchema : []
  return schema.length > 0 && item
    ? parseSchemaModelCapability(item, schema, parameters)
    : parseLegacyModelCapability(item ?? undefined, parameters, allowAutomaticDuration)
}

type SchemaFieldSelection = {
  ratioField?: ModelParameter
  qualityField?: ModelParameter
  durationField?: ModelParameter
  audioField?: ModelParameter
  countField?: ModelParameter
}

function isNumericSchemaField(field: ModelParameter): boolean {
  return field.type === 'number' || field.type === 'integer'
}

function readFiniteNumber(value: unknown): number | undefined {
  if (typeof value === 'number' && Number.isFinite(value)) return value
  if (typeof value === 'string' && value.trim() !== '') {
    const parsed = Number(value)
    if (Number.isFinite(parsed)) return parsed
  }
  return undefined
}

function readPositiveInteger(value: unknown): number | undefined {
  const parsed = readFiniteNumber(value)
  return parsed !== undefined && Number.isInteger(parsed) && parsed >= 1 ? parsed : undefined
}

function findSchemaField(schema: ModelParameter[], names: readonly string[]): ModelParameter | undefined {
  for (const name of names) {
    const field = schema.find((candidate) => candidate.name === name)
    if (field) return field
  }
  return undefined
}

function findSchemaQualityField(schema: ModelParameter[], names: readonly string[]): ModelParameter | undefined {
  for (const name of names) {
    const field = schema.find((candidate) => candidate.name === name)
    if (field && Array.isArray(field.choices) && field.choices.length > 0) return field
  }
  return findSchemaField(schema, names)
}

function audioFlagFromChoice(value: unknown): boolean | undefined {
  if (typeof value === 'boolean') return value
  if (typeof value === 'string') {
    const normalized = value.trim().toLowerCase()
    if (normalized === 'true') return true
    if (normalized === 'false') return false
  }
  return undefined
}

function normalizeAudioParameterValue(value: unknown): unknown {
  if (typeof value === 'boolean') return value
  if (typeof value === 'string') {
    const normalized = value.trim().toLowerCase()
    if (normalized === 'true' || normalized === 'with_audio') return true
    if (normalized === 'false' || normalized === 'silent') return false
  }
  return value
}

function isAudioSchemaField(field: ModelParameter): boolean {
  if (!(AUDIO_FIELD_NAMES as readonly string[]).includes(field.name)) return false
  if (field.type === 'boolean') return true
  return Array.isArray(field.choices) && field.choices.some((choice) => audioFlagFromChoice(choice) !== undefined)
}

function findSchemaAudioField(schema: ModelParameter[]): ModelParameter | undefined {
  for (const name of AUDIO_FIELD_NAMES) {
    const field = schema.find((candidate) => candidate.name === name && isAudioSchemaField(candidate))
    if (field) return field
  }
  return undefined
}

function readAudioFieldFlags(field?: ModelParameter): boolean[] | null {
  if (!field) return null
  const choices = Array.isArray(field.choices) ? field.choices : []
  if (!choices.length) return null
  const flags = new Set<boolean>()
  for (const choice of choices) {
    const flag = audioFlagFromChoice(choice)
    if (flag !== undefined) flags.add(flag)
  }
  return [false, true].filter((flag) => flags.has(flag))
}

function audioOptionsFromFlags(flags: boolean[]): string[] {
  return [false, true]
    .filter((flag) => flags.includes(flag))
    .map((flag) => (flag ? 'with_audio' : 'silent'))
}

function filterAudioFlags(flags: boolean[], constraint?: { forbidden?: boolean; choices?: unknown[] }): boolean[] {
  if (!constraint) return flags
  if (constraint.forbidden) return []
  if (constraint.choices == null) return flags
  const allowed = new Set<boolean>()
  for (const choice of constraint.choices) {
    const normalized = normalizeAudioParameterValue(choice)
    if (typeof normalized === 'boolean') allowed.add(normalized)
  }
  return flags.filter((flag) => allowed.has(flag))
}

function readNumericChoiceValues(field?: ModelParameter): number[] | null {
  if (!field || !Array.isArray(field.choices) || field.choices.length === 0) return null
  const values: number[] = []
  for (const raw of field.choices) {
    const value = readFiniteNumber(raw)
    if (value !== undefined) values.push(value)
  }
  return values
}

function enumerateSchemaNumbers(
  field: ModelParameter,
  minimum: number,
  maximum: number,
  limit: number
): number[] | null {
  const step = field.step == null ? 1 : field.step
  if (typeof step !== 'number' || !Number.isFinite(step) || step <= 0) return null
  if (!Number.isFinite(minimum) || !Number.isFinite(maximum) || maximum < minimum) return null
  const start = Math.max(minimum, 1)
  const offset = Math.ceil((start - minimum) / step - 1e-9)
  const first = minimum + Math.max(0, offset) * step
  if (first > maximum + 1e-9) return []
  const total = Math.floor((maximum - first) / step + 1e-9) + 1
  if (total > limit) return null
  const values: number[] = []
  for (let index = 0; index < total; index += 1) {
    const value = Math.round((first + index * step) * 1e9) / 1e9
    if (value >= 1 && value <= maximum + 1e-9) values.push(value)
  }
  return [...new Set(values)]
}

function readSchemaDefaultString(field?: ModelParameter): string {
  const raw = field?.defaultValue
  if (typeof raw === 'string') return raw.trim()
  if (typeof raw === 'number' && Number.isFinite(raw)) return String(raw)
  return ''
}

function findOptionIgnoreCase(options: string[], desired: string): string | undefined {
  if (!desired) return undefined
  const normalized = desired.toLowerCase()
  return options.find((option) => option.toLowerCase() === normalized)
}

function schemaLooksVideo(item: UserModelListItem, schema: ModelParameter[]): boolean {
  const modelType = String(item.modelType ?? '').toLowerCase()
  if (modelType === 'video') return true
  if (modelType === 'image') return false
  return Boolean(findSchemaField(schema, DURATION_FIELD_NAMES) ?? findSchemaAudioField(schema))
}

function selectSchemaFields(item: UserModelListItem, schema: ModelParameter[]): SchemaFieldSelection {
  const qualityNames = schemaLooksVideo(item, schema) ? VIDEO_QUALITY_FIELD_NAMES : IMAGE_QUALITY_FIELD_NAMES
  return {
    ratioField: findSchemaField(schema, RATIO_FIELD_NAMES),
    qualityField: findSchemaQualityField(schema, qualityNames),
    durationField: findSchemaField(schema, DURATION_FIELD_NAMES),
    audioField: findSchemaAudioField(schema),
    countField: findSchemaField(schema, COUNT_FIELD_NAMES)
  }
}

function schemaRuleValues(
  schema: ModelParameter[],
  parameters: Record<string, unknown> | undefined,
  fields: SchemaFieldSelection
): Record<string, unknown> {
  const source = parameters ?? {}
  const nested = source.options && typeof source.options === 'object' && !Array.isArray(source.options)
    ? source.options as Record<string, unknown>
    : {}
  const values: Record<string, unknown> = {}
  const hasSizeField = schema.some((field) => field.name === 'size')
  const firstDefined = (...candidates: unknown[]): unknown => {
    for (const candidate of candidates) {
      if (candidate !== undefined && candidate !== null) return candidate
    }
    return undefined
  }
  const direct = (name: string): unknown => {
    const own = Object.hasOwn(source, name) ? source[name] : undefined
    if (own !== undefined && own !== null) return own
    const fromOptions = Object.hasOwn(nested, name) ? nested[name] : undefined
    return fromOptions !== undefined && fromOptions !== null ? fromOptions : undefined
  }
  for (const field of schema) {
    let value = direct(field.name)
    if (value === undefined) {
      if (field === fields.ratioField || (RATIO_FIELD_NAMES as readonly string[]).includes(field.name)) {
        value = firstDefined(source.aspectRatio, nested.aspectRatio, source.ratio, nested.ratio, source.aspect_ratio, nested.aspect_ratio)
      } else if (field === fields.durationField || (DURATION_FIELD_NAMES as readonly string[]).includes(field.name)) {
        value = firstDefined(source.durationSeconds, nested.durationSeconds, source.duration, nested.duration)
      } else if (field === fields.audioField || (AUDIO_FIELD_NAMES as readonly string[]).includes(field.name)) {
        value = firstDefined(
          source.generate_audio_switch, nested.generate_audio_switch,
          source.generate_audio, nested.generate_audio,
          source.audio, nested.audio
        )
      } else if (field === fields.countField || (COUNT_FIELD_NAMES as readonly string[]).includes(field.name)) {
        value = firstDefined(source.expectedImageCount, nested.expectedImageCount, source.n, nested.n, source.count, nested.count)
      } else if (field === fields.qualityField) {
        value = firstDefined(source.quality, nested.quality, source.resolution, nested.resolution)
        if (value === undefined) {
          if (field.name === 'size') value = firstDefined(source.size, nested.size)
          else if (field.name === 'area') value = firstDefined(source.area, nested.area)
        }
        if (value === undefined && field.name !== 'size' && !hasSizeField) {
          value = firstDefined(source.size, nested.size)
        }
      }
    }
    if (value !== undefined && value !== null) {
      if (field === fields.audioField || (AUDIO_FIELD_NAMES as readonly string[]).includes(field.name)) {
        value = normalizeAudioParameterValue(value)
      }
      if (typeof value === 'string') {
        if (isNumericSchemaField(field)) {
          const numeric = readFiniteNumber(value)
          if (numeric !== undefined) value = numeric
        } else if (Array.isArray(field.choices)) {
          const canonical = field.choices.find((choice) => typeof choice === 'string' && choice.trim().toLowerCase() === String(value).trim().toLowerCase())
          if (typeof canonical === 'string') value = canonical
        }
      }
      values[field.name] = value
    }
  }
  return values
}

function resolveSchemaDefaultOutputCount(
  item: UserModelListItem,
  countField: ModelParameter | undefined,
  countOptions: number[] | undefined,
  maxOutputCount: number,
  countConstraint: { forbidden?: boolean; choices?: unknown[]; minimum?: number; maximum?: number; step?: number; stepBase?: number } | undefined
): number {
  const isAllowed = (value: number): boolean => {
    if (!Number.isInteger(value) || value < 1 || maxOutputCount < 1 || value > maxOutputCount) return false
    if (countOptions && !countOptions.includes(value)) return false
    if (countConstraint && allowedParameterOptions([value], countConstraint).length === 0) return false
    return true
  }
  for (const candidate of [item.defaultOutputCount, countField?.defaultValue]) {
    const value = readPositiveInteger(candidate)
    if (value !== undefined && isAllowed(value)) return value
  }
  if (countOptions && countOptions.length > 0) return countOptions[0] ?? 1
  if (maxOutputCount >= 1) {
    let fallback = 1
    const minimum = readFiniteNumber(countConstraint?.minimum) ?? readFiniteNumber(countField?.minimum)
    if (minimum !== undefined) fallback = Math.max(fallback, Math.ceil(minimum))
    if (fallback > maxOutputCount) fallback = Math.max(1, maxOutputCount)
    return fallback
  }
  return 1
}

function parseSchemaModelCapability(
  item: UserModelListItem,
  schema: ModelParameter[],
  parameters: Record<string, unknown> | undefined
): ModelCapabilitySnapshot {
  const fields = selectSchemaFields(item, schema)
  const { ratioField, qualityField, durationField, audioField, countField } = fields

  const initialRatioOptions = ratioField ? readStringOptions(ratioField.choices) : []
  let aspectRatioOptions = [...initialRatioOptions]
  let defaultAspectRatio = ''
  if (aspectRatioOptions.length > 0) {
    const configured = readSchemaDefaultString(ratioField)
    defaultAspectRatio = findOptionIgnoreCase(aspectRatioOptions, configured) ?? aspectRatioOptions[0] ?? ''
  }

  const initialSizeOptions = qualityField
    ? [...new Set(readStringOptions(qualityField.choices).map(normalizeSizeCode).filter(Boolean))]
    : []
  let sizeOptions = [...initialSizeOptions]
  let defaultSize = ''
  const normalizedDefaultSize = normalizeSizeCode(readSchemaDefaultString(qualityField))
  if (normalizedDefaultSize) {
    const matchedSize = findOptionIgnoreCase(sizeOptions, normalizedDefaultSize)
    if (matchedSize) defaultSize = matchedSize
    else if (!sizeOptions.length) defaultSize = normalizedDefaultSize
  }
  if (!defaultSize && sizeOptions.length > 0) defaultSize = sizeOptions[0] ?? ''

  let durationOptions: number[] = []
  if (durationField) {
    const numericChoices = readNumericChoiceValues(durationField)
    if (numericChoices !== null) {
      durationOptions = [...new Set(numericChoices.filter((value) => value > 0 || value === -1))]
    } else if (isNumericSchemaField(durationField)) {
      const minimum = readFiniteNumber(durationField.minimum)
      const maximum = readFiniteNumber(durationField.maximum)
      if (minimum !== undefined && maximum !== undefined) {
        durationOptions = enumerateSchemaNumbers(durationField, minimum, maximum, MAX_SCHEMA_DURATION_OPTIONS) ?? []
      }
    }
  }
  let defaultDurationSeconds = 0
  if (durationField && durationOptions.length > 0) {
    const configured = readFiniteNumber(durationField.defaultValue)
    defaultDurationSeconds = configured !== undefined && durationOptions.includes(configured)
      ? configured
      : durationOptions[0] ?? 0
  }
  let supportsDuration = Boolean(durationField) && durationOptions.length > 0 && item.supportsDuration !== false

  let audioFlags = audioField ? (readAudioFieldFlags(audioField) ?? [false, true]) : []
  let audioOptions: string[] | undefined = audioField ? audioOptionsFromFlags(audioFlags) : undefined
  let supportsAudio = Boolean(audioField)

  let maxOutputCount = 1
  const itemMax = readFiniteNumber(item.maxOutputCount)
  if (itemMax !== undefined && itemMax > 0) {
    maxOutputCount = Math.max(1, Math.floor(itemMax))
    const fieldMax = readFiniteNumber(countField?.maximum)
    if (fieldMax !== undefined && fieldMax > 0) maxOutputCount = Math.min(maxOutputCount, Math.floor(fieldMax))
  }
  let countOptions: number[] | undefined
  if (countField) {
    const numericChoices = readNumericChoiceValues(countField)
    const countChoices = numericChoices === null
      ? []
      : [...new Set(numericChoices.filter((value) => Number.isInteger(value) && value >= 1))]
    if (Array.isArray(countField.choices) && countField.choices.length > 0) {
      countOptions = countChoices.filter((value) => value <= maxOutputCount)
    } else if (isNumericSchemaField(countField)) {
      const minimum = readFiniteNumber(countField.minimum)
      const maximum = readFiniteNumber(countField.maximum)
      if (minimum !== undefined && maximum !== undefined) {
        const enumerated = enumerateSchemaNumbers(
          countField,
          minimum,
          Math.min(maximum, maxOutputCount),
          MAX_SCHEMA_COUNT_OPTIONS
        )
        if (enumerated) countOptions = enumerated.filter((value) => Number.isInteger(value))
      }
    }
  }

  const constraints = modelParameterConstraints(item, schemaRuleValues(schema, parameters, fields))
  const ratioConstraint = ratioField ? constraints.get(ratioField.name) : undefined
  if (ratioConstraint) {
    aspectRatioOptions = allowedParameterOptions(aspectRatioOptions, ratioConstraint)
    if (!aspectRatioOptions.includes(defaultAspectRatio)) defaultAspectRatio = aspectRatioOptions[0] ?? ''
  }

  const qualityConstraint = qualityField ? constraints.get(qualityField.name) : undefined
  if (qualityConstraint) {
    sizeOptions = allowedParameterOptions(sizeOptions, qualityConstraint)
    if (sizeOptions.length > 0) {
      if (!sizeOptions.includes(defaultSize)) defaultSize = sizeOptions[0] ?? ''
    } else if (initialSizeOptions.length > 0 || qualityConstraint.forbidden) {
      defaultSize = ''
    }
  }

  const durationConstraint = durationField ? constraints.get(durationField.name) : undefined
  if (durationConstraint) durationOptions = allowedParameterOptions(durationOptions, durationConstraint)
  supportsDuration = Boolean(durationField) && item.supportsDuration !== false && durationOptions.length > 0
  if (!durationOptions.includes(defaultDurationSeconds)) defaultDurationSeconds = durationOptions[0] ?? 0

  if (audioField) {
    const audioConstraint = constraints.get(audioField.name)
    if (audioConstraint) {
      if (audioConstraint.forbidden) {
        supportsAudio = false
        audioOptions = []
      } else {
        audioFlags = filterAudioFlags(audioFlags, audioConstraint)
        audioOptions = audioOptionsFromFlags(audioFlags)
      }
    }
  }

  const countConstraint = countField ? constraints.get(countField.name) : undefined
  if (countConstraint) {
    if (countConstraint.forbidden) {
      countOptions = []
      maxOutputCount = 0
    } else {
      if (countConstraint.maximum != null && Number.isFinite(countConstraint.maximum)) {
        const cappedMax = Math.floor(countConstraint.maximum)
        if (cappedMax >= 0) maxOutputCount = Math.min(maxOutputCount, cappedMax)
      }
      const constraintCountChoices = (countConstraint.choices ?? [])
        .map((choice) => readFiniteNumber(choice))
        .filter((value): value is number => value !== undefined && Number.isInteger(value) && value >= 1)
      if (constraintCountChoices.length > 0) {
        maxOutputCount = Math.min(maxOutputCount, Math.max(...constraintCountChoices))
      }
      if (countOptions) {
        countOptions = allowedParameterOptions(
          countOptions.filter((value) => value >= 1 && value <= maxOutputCount),
          countConstraint
        )
      } else {
        const hasCountConstraint = countConstraint.choices != null
          || countConstraint.minimum != null
          || countConstraint.maximum != null
          || countConstraint.step != null
        if (hasCountConstraint && maxOutputCount >= 1 && maxOutputCount <= MAX_SCHEMA_COUNT_OPTIONS) {
          const base = Array.from({ length: maxOutputCount }, (_, index) => index + 1)
          countOptions = allowedParameterOptions(base, countConstraint)
        }
      }
    }
  }
  const defaultOutputCount = resolveSchemaDefaultOutputCount(
    item,
    countField,
    countOptions,
    maxOutputCount,
    countConstraint
  )

  const snapshot: ModelCapabilitySnapshot = {
    aspectRatioOptions,
    aspectRatioFromPixelSize: item.supportsAspectRatio === false && sizeOptions.some((size) => /^\d+x\d+$/.test(size)),
    sizeOptions,
    maxOutputCount,
    defaultAspectRatio,
    defaultSize,
    defaultOutputCount,
    durationOptions,
    defaultDurationSeconds,
    supportsDuration,
    supportsAudio
  }
  if (countOptions !== undefined) snapshot.countOptions = countOptions
  if (audioOptions !== undefined) snapshot.audioOptions = audioOptions
  if (item.supportsAspectRatio !== false && initialRatioOptions.length > 0 && aspectRatioOptions.length > 0) {
    snapshot.fixedImageSizeRatios = [...aspectRatioOptions]
  }
  return snapshot
}

function parseLegacyModelCapability(
  item: UserModelListItem | undefined,
  parameters: Record<string, unknown> | undefined,
  allowAutomaticDuration: boolean
): ModelCapabilitySnapshot {
  const cap = resolveCapabilityRecord(item)
  const aspectFromCap = resolveModelAspectRatioOptions(item)
  const sizeFromCap = resolveModelSizeOptions(item).map(normalizeSizeCode).filter(Boolean)
  const aspectRatioOptions = aspectFromCap.length > 0 ? aspectFromCap : []
  const rawSizes = sizeFromCap.length > 0
    ? sizeFromCap
    : item?.defaultSizeCode ? [normalizeSizeCode(String(item.defaultSizeCode))] : []
  const sizeOptions = [...new Set(rawSizes.filter(Boolean))]
  const maxFromItem = Number(item?.maxOutputCount)
  const maxOutputCount = Number.isFinite(maxFromItem) && maxFromItem > 0
    ? Math.min(Math.floor(maxFromItem), 9)
    : 1
  const defaultAspectRatio = String(cap.defaultAspectRatio ?? item?.defaultAspectRatio ?? '').trim()
    || aspectRatioOptions[0]
    || ''
  const defaultSizeRaw = String(cap.defaultSize ?? item?.defaultSizeCode ?? sizeOptions[0] ?? '')
  const defaultSize = normalizeSizeCode(defaultSizeRaw) || sizeOptions[0] || ''
  const defaultOut = Number(item?.defaultOutputCount ?? cap.defaultOutputCount)
  const defaultOutputCount = Number.isFinite(defaultOut) && defaultOut > 0 ? Math.floor(defaultOut) : 1
  const durationFromCap = Array.isArray(cap.durationOptions)
    ? (cap.durationOptions as number[])
        .map((value) => Number(value))
        .filter((value) => Number.isFinite(value) && (value > 0 || allowAutomaticDuration && value === -1))
    : []
  const durationOptions = durationFromCap.length > 0 ? [...new Set(durationFromCap)] : []
  const defaultDur = Number(cap.defaultDurationSeconds ?? item?.defaultDurationSeconds)
  const defaultDurationSeconds = Number.isFinite(defaultDur)
    && (defaultDur > 0 || allowAutomaticDuration && defaultDur === -1)
    && durationOptions.includes(defaultDur)
    ? Math.floor(defaultDur)
    : durationOptions[0] ?? 0
  const supportsDuration = item?.supportsDuration !== false && durationOptions.length > 0
  const supportsAudio = resolveModelSupportsAudio(item)
  const snapshot: ModelCapabilitySnapshot = {
    aspectRatioOptions,
    aspectRatioFromPixelSize: item?.supportsAspectRatio === false && sizeOptions.some((size) => /^\d+x\d+$/.test(size)),
    sizeOptions,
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
  if (!snapshot.durationOptions.includes(snapshot.defaultDurationSeconds)) {
    snapshot.defaultDurationSeconds = snapshot.durationOptions[0] ?? 0
  }
  const countConstraint = constraints.get('expectedImageCount')
  if (countConstraint) {
    snapshot.countOptions = allowedParameterOptions(
      Array.from({ length: snapshot.maxOutputCount }, (_, index) => index + 1),
      countConstraint
    )
  }
  const audioConstraint = constraints.get('audio')
  if (audioConstraint) {
    snapshot.audioOptions = allowedParameterOptions([false, true], audioConstraint)
      .map((value) => (value ? 'with_audio' : 'silent'))
    if (audioConstraint.forbidden) snapshot.supportsAudio = false
  }
  return snapshot
}

/** 视频模型音画同出：schema 声明 audio 字段，或 legacy capability.supportsAudio === true */
export function resolveModelSupportsAudio(item?: UserModelListItem | null): boolean {
  const schema = Array.isArray(item?.parameterSchema) ? item.parameterSchema : []
  if (schema.length > 0) return Boolean(findSchemaAudioField(schema))
  const cap = resolveCapabilityRecord(item)
  return cap.supportsAudio === true
}

/** 视频画质：只返回模型当前真实声明的清晰度，不再补默认档 */
export function parseVideoQualityOptions(item?: UserModelListItem | null): string[] {
  const snapshot = parseModelCapability(item)
  return snapshot.sizeOptions
    .map((size) => String(size || '').trim())
    .filter(Boolean)
}

export function buildAspectRatioSelectOptions(
  snapshot: ModelCapabilitySnapshot,
  size?: string
): SelectOption<string>[] {
  if (snapshot.aspectRatioFromPixelSize) {
    const ratio = imagePixelAspectRatio(size || snapshot.defaultSize)
    if (ratio) {
      const name = CONVENTIONAL_PIXEL_RATIO_LABELS[ratio] ?? ratio
      return [{ value: name, label: name }]
    }
  }
  return snapshot.aspectRatioOptions.map((value) => ({ value, label: value }))
}

function imagePixelDimensions(size: string): [number, number] | undefined {
  const match = /^(\d+)\s*[x×*]\s*(\d+)$/i.exec(size.trim())
  if (!match) return undefined
  const width = Number(match[1])
  const height = Number(match[2])
  return Number.isSafeInteger(width) && Number.isSafeInteger(height) && width > 0 && height > 0 ? [width, height] : undefined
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
  // 与服务端 ResolutionUtil.parseResolution 的计费档位一致。
  if (longEdge >= 3840) return '4K'
  if (longEdge >= 2048) return '2K'
  if (longEdge >= 1024) return '1K'
  return Math.min(...dimensions) === 480 ? '480p' : 'SD'
}

/** 像素规格同时确定比例和清晰度。界面展示档位，报价与提交保留配置中的实际尺寸。 */
export function resolveFixedImageSizeSelection(
  snapshot: ModelCapabilitySnapshot,
  current: { aspectRatio?: string | null; quality?: string | null }
): {
  aspectRatio: string
  quality: string
  ratioOptions: SelectOption[]
  qualityOptions: SelectOption[]
} | undefined {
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
  const selectedRatio = [imageRatioKey(current.aspectRatio), ratioFromSize, imageRatioKey(snapshot.defaultAspectRatio), ...ratios]
    .find((ratio): ratio is string => Boolean(ratio && sizesByRatio.has(ratio)))!
  const sizes = sizesByRatio.get(selectedRatio)!
  const tier = imagePixelTier(candidate)
  const quality = [candidate, sizes.find((size) => imagePixelTier(size) === tier), snapshot.defaultSize, ...sizes]
    .find((size): size is string => Boolean(size && sizes.includes(size)))!
  const tiers = sizes.map(imagePixelTier)

  return {
    aspectRatio: ratioName(selectedRatio),
    quality,
    ratioOptions: ratios.map((ratio) => {
      const value = ratioName(ratio)
      return { value, label: value === 'auto' ? '自动' : value }
    }),
    qualityOptions: sizes.map((value, index) => ({
      value,
      label: value === 'auto' ? '自动' : tiers.indexOf(tiers[index]) === tiers.lastIndexOf(tiers[index])
        ? tiers[index]
        : `${tiers[index]} · ${value.replace(/[x×*]/, ' × ')}`
    }))
  }
}

export function buildCountSelectOptions(snapshot: ModelCapabilitySnapshot): SelectOption<number>[] {
  const max = Math.max(1, snapshot.maxOutputCount)
  return (snapshot.countOptions ?? Array.from({ length: max }, (_, i) => i + 1)).map((value) => ({ value, label: `${value}张` }))
}

export function buildQualitySelectOptions(
  snapshot: ModelCapabilitySnapshot,
  opts?: { include3k?: boolean }
): SelectOption<string>[] {
  // 默认保留接口返回的全部 sizeOptions（含 3K）；仅显式 include3k=false 时过滤
  const include3k = opts?.include3k ?? true
  return snapshot.sizeOptions
    .filter((code) => include3k || code !== '3k')
    .map((value) => ({ value, label: formatSizeLabel(value) }))
}

export function buildVideoQualitySelectOptions(
  snapshot: ModelCapabilitySnapshot
): SelectOption<string>[] {
  const sizes = snapshot.sizeOptions
    .map((s) => String(s || '').trim())
    .filter(Boolean)
  return sizes.map((value) => ({
    value: value.toLowerCase(),
    label: /^\d+p$/i.test(value) ? value.toUpperCase() : formatSizeLabel(value)
  }))
}

export function buildDurationSelectOptions(
  snapshot: ModelCapabilitySnapshot
): SelectOption<string>[] {
  return snapshot.durationOptions.map((sec) => ({
    value: String(sec),
    label: sec === -1 ? '自动' : `${sec} s`
  }))
}

/** 分镜图生视频数量：接口上限 4 */
export function buildVideoCountSelectOptions(snapshot: ModelCapabilitySnapshot): SelectOption<number>[] {
  const max = Math.min(
    MAX_STORYBOARD_VIDEO_COUNT,
    Math.max(1, snapshot.maxOutputCount || MAX_STORYBOARD_VIDEO_COUNT)
  )
  return Array.from({ length: max }, (_, i) => {
    const n = i + 1
    return { value: n, label: `${n}个` }
  })
}

/** 不支持音画同出时返回空列表，由 UI 隐藏音频下拉 */
export function buildAudioSelectOptions(supportsAudio = true, allowed?: string[]): SelectOption<string>[] {
  if (!supportsAudio) return []
  return DEFAULT_AUDIO_OPTIONS.filter((option) => allowed == null || allowed.includes(option.value))
}

/** 是否向生成接口传 generateAudio=true */
export function resolveGenerateAudioFlag(
  wantAudio: boolean,
  supportsAudio: boolean
): boolean {
  return wantAudio && supportsAudio
}

/** 用枚举字典为比例 value 补充中文 label */
export function mergeAspectRatioLabels(
  values: string[],
  enumLabels: { value: string; label: string }[]
): SelectOption<string>[] {
  const labelMap = new Map(enumLabels.map((o) => [o.value, o.label]))
  return values.map((value) => ({
    value,
    label: labelMap.get(value) ? `${value}（${labelMap.get(value)}）` : value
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
      : ratios[0]?.value ?? '16:9'
  }

  let count = current.count
  if (!counts.some((o) => o.value === count)) {
    count = counts.some((o) => o.value === snapshot.defaultOutputCount)
      ? Math.min(snapshot.defaultOutputCount, MAX_STORYBOARD_VIDEO_COUNT)
      : counts[0]?.value ?? 1
  }

  let quality = normalizeSizeCode(current.quality)
  if (!qualities.some((o) => o.value === quality)) {
    const def = normalizeSizeCode(snapshot.defaultSize)
    quality = qualities.some((o) => o.value === def) ? def : qualities[0]?.value ?? '1080p'
  }

  let duration = current.duration
  if (!durations.length) {
    duration = String(snapshot.defaultDurationSeconds)
  } else if (!durations.some((o) => o.value === duration)) {
    const def = String(snapshot.defaultDurationSeconds)
    duration = durations.some((o) => o.value === def) ? def : durations[0]?.value ?? '5'
  }

  let audio = current.audio
  if (!snapshot.supportsAudio) {
    audio = 'silent'
  } else if (!audios.some((o) => o.value === audio)) {
    audio = audios.some((option) => option.value === 'with_audio') ? 'with_audio' : audios[0]?.value ?? 'silent'
  }

  return { aspectRatio, count, quality, duration, audio }
}

/** 切换模型时校正当前选中值 */
export function coerceGenerationSettings(
  current: { aspectRatio: string; count: number; quality: string },
  snapshot: ModelCapabilitySnapshot,
  opts?: { include3k?: boolean }
): { aspectRatio: string; count: number; quality: string } {
  const counts = buildCountSelectOptions(snapshot)
  const fixed = resolveFixedImageSizeSelection(snapshot, current)
  const qualities = buildQualitySelectOptions(snapshot, opts)
  const quality = fixed?.quality ?? (qualities.length
    ? pickMatchedOption(current.quality, qualities.map((option) => option.value), snapshot.defaultSize)
    : '2k')
  const ratios = buildAspectRatioSelectOptions(snapshot, quality)
  const aspectRatio = fixed?.aspectRatio ?? (ratios.length
    ? pickMatchedOption(current.aspectRatio, ratios.map((option) => option.value), snapshot.defaultAspectRatio)
    : '16:9')

  let count = current.count
  if (!counts.some((o) => o.value === count)) {
    count = counts.some((o) => o.value === snapshot.defaultOutputCount)
      ? snapshot.defaultOutputCount
      : counts[0]?.value ?? 1
  }

  return { aspectRatio, count, quality }
}
