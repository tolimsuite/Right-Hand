/** Canvas-only adapter from the raw Heart parameterSchema returned by /user/model/list. */
import type { UserModelListItem } from '~/types/business-api'
import type { ModelParameter } from '~/types/modelParameters'
import { modelParameterConstraints } from '~/utils/modelParameterConstraints'

export type CanvasSchemaChoice = { value: string | number | boolean; label: string }
export type CanvasSchemaField = {
  name: string
  label: string
  description?: string
  required: boolean
  type: ModelParameter['type']
  kind: 'select' | 'number' | 'text' | 'json'
  /** Raw Heart parameterSchema[].widget hint, normalized for presentation. */
  widget?: string
  choices?: CanvasSchemaChoice[]
  /** Coerced schema default, available for top-level and nested object fields. */
  defaultValue?: unknown
  /** Object properties declared by Heart/override metadata (rendered as nested visual controls). */
  properties?: CanvasSchemaField[]
  minimum?: number
  maximum?: number
  step?: number
  /** No min/max/step (nor choices) was supplied; never invent numeric bounds on the client. */
  numericConstraintsMissing?: boolean
  /** parameterRules currently forbid this field for the supplied parameter values. */
  forbidden?: boolean
  /** Control metadata hides this field from users; its schema default is still sent. */
  hidden?: boolean
}

export type CanvasVideoSchemaControl = 'aspect-ratio' | 'duration-slider' | 'audio-toggle' | 'choice-tiles' | 'basic'
export type CanvasVideoSchemaGroup = 'aspect-ratio' | 'duration' | 'audio' | 'quality' | 'other'
export type CanvasVideoDurationControl = {
  kind: 'fixed' | 'discrete' | 'range' | 'unsupported'
  values: number[]
  supportsAutomatic: boolean
  minimum?: number
  maximum?: number
  step?: number
}

const PROMPT_FIELDS = new Set(['prompt', 'text', 'ttsText'])
const CANVAS_INPUT_FIELDS = new Set([
  'image', 'images', 'image_list', 'image_url', 'imageUrl', 'referenceImageUrl', 'element_list', 'input', 'inputs',
  'first_frame', 'last_frame', 'first_frame_image', 'last_frame_image', 'first_frame_img', 'last_frame_img',
  'img_id', 'img_ids', 'image_references', 'subjects', 'submitted', 'videos',
])
const MEDIA_WIDGETS = new Set(['image', 'media', 'video', 'audio', 'file'])
// Protocol payload arrays built by the provider adapter from the user's prompt + canvas references.
// They are user inputs semantically, but never hand-written JSON in the parameter panel.
const PROTOCOL_MEDIA_FIELDS = new Set(['messages', 'contents', 'content'])
// Canvas owns the request transport. A model's stream flag must not switch the UI protocol.
const TRANSPORT_FIELDS = new Set(['stream'])
// Text nodes intentionally expose only text-generation parameters. Never reuse image/video UI fields.
const TEXT_PARAMETER_FIELDS = new Set([
  'reasoningEnabled', 'reasoningLevel', 'reasoningBudgetTokens', 'includeReasoning',
  'sourceLanguage', 'targetLanguage', 'temperature', 'topP', 'topK', 'maxTokens', 'stop',
])
const BOOLEAN_TRUE = new Set(['true', '1'])
const BOOLEAN_FALSE = new Set(['false', '0'])
const COUNT_FIELDS = new Set(['n', 'expectedImageCount'])
const VIDEO_ASPECT_RATIO_FIELDS = new Set(['ratio', 'aspect_ratio', 'aspectRatio'])
const VIDEO_DURATION_FIELDS = new Set(['duration'])
const VIDEO_AUDIO_FIELDS = new Set(['audio', 'generate_audio', 'generate_audio_switch'])
const VIDEO_QUALITY_FIELDS = new Set(['resolution', 'quality'])
const SCHEMA_RATIO_FIELDS = new Set(['ratio', 'aspect_ratio', 'aspectRatio'])
const SCHEMA_DURATION_FIELDS = new Set(['duration', 'durationSeconds'])
const SCHEMA_AUDIO_FIELDS = new Set(['audio', 'generate_audio', 'generate_audio_switch'])
const SCHEMA_COUNT_FIELDS = new Set(['n', 'expectedImageCount'])
const SCHEMA_QUALITY_FIELDS = new Set(['size', 'resolution', 'quality', 'area'])
const SCHEMA_BACKGROUND_FIELDS = new Set(['background'])
const SCHEMA_OUTPUT_FORMAT_FIELDS = new Set(['output_format'])
const SCHEMA_WATERMARK_FIELDS = new Set(['watermark', 'aigc_watermark'])
const SCHEMA_COMPRESSION_FIELDS = new Set(['output_compression'])

function schemaOf(model?: UserModelListItem | null): ModelParameter[] {
  return Array.isArray(model?.parameterSchema) ? model.parameterSchema : []
}

/** A schema from Heart is authoritative even when it only declares prompt/reference inputs. */
export function canvasModelDeclaresParameters(model?: UserModelListItem | null): boolean {
  return schemaOf(model).length > 0
}

function normalizedWidget(field: Pick<CanvasSchemaField, 'widget'>): string {
  return String(field.widget ?? '').trim().toLowerCase()
}

/** Duration controls only use numeric choices or an explicit min/max/step range supplied by the schema. */
export function canvasVideoDurationControl(field: CanvasSchemaField): CanvasVideoDurationControl {
  if (field.type !== 'number' && field.type !== 'integer') {
    return { kind: 'unsupported', values: [], supportsAutomatic: false }
  }
  const choices = field.choices ?? []
  if (choices.length) {
    const numbers = choices.map((choice) => Number(choice.value)).filter((value) => Number.isFinite(value))
    if (!numbers.length) return { kind: 'unsupported', values: [], supportsAutomatic: false }
    const supportsAutomatic = numbers.includes(-1)
    const values = [...new Set(numbers.filter((value) => value !== -1))].sort((left, right) => left - right)
    return { kind: values.length <= 1 ? 'fixed' : 'discrete', values, supportsAutomatic }
  }
  const { minimum, maximum, step } = field
  if (minimum !== undefined && maximum !== undefined && step !== undefined
    && Number.isFinite(minimum) && Number.isFinite(maximum) && Number.isFinite(step)
    && step > 0 && maximum >= minimum) {
    return {
      kind: maximum === minimum ? 'fixed' : 'range',
      values: maximum === minimum ? [minimum] : [],
      supportsAutomatic: false,
      minimum,
      maximum,
      step,
    }
  }
  return { kind: 'unsupported', values: [], supportsAutomatic: false }
}

/** Video-only presentation decision. Widget hints win; field names only cover legacy schemas without widgets. */
export function canvasVideoSchemaControl(field: CanvasSchemaField): CanvasVideoSchemaControl {
  const widget = normalizedWidget(field)
  const hasChoices = Boolean(field.choices?.length)
  const numeric = field.type === 'number' || field.type === 'integer'
  if (widget === 'aspect-ratio') return hasChoices ? 'aspect-ratio' : 'basic'
  if (widget === 'duration-slider') {
    return numeric && canvasVideoDurationControl(field).kind !== 'unsupported' ? 'duration-slider' : 'basic'
  }
  if (widget === 'audio-toggle') {
    return field.type === 'boolean' && hasChoices ? 'audio-toggle' : hasChoices ? 'choice-tiles' : 'basic'
  }
  if (widget === 'choice-tiles') return hasChoices ? 'choice-tiles' : 'basic'
  if (VIDEO_ASPECT_RATIO_FIELDS.has(field.name) && hasChoices) return 'aspect-ratio'
  if (VIDEO_DURATION_FIELDS.has(field.name) && numeric && canvasVideoDurationControl(field).kind !== 'unsupported') return 'duration-slider'
  if (VIDEO_AUDIO_FIELDS.has(field.name) && field.type === 'boolean' && hasChoices) return 'audio-toggle'
  if (hasChoices) return 'choice-tiles'
  return 'basic'
}

export function canvasVideoSchemaFieldGroup(field: CanvasSchemaField): CanvasVideoSchemaGroup {
  const widget = normalizedWidget(field)
  if (widget === 'aspect-ratio') return 'aspect-ratio'
  if (widget === 'duration-slider') return 'duration'
  if (widget === 'audio-toggle') return 'audio'
  if (widget === 'choice-tiles') return VIDEO_QUALITY_FIELDS.has(field.name) ? 'quality' : 'other'
  if (VIDEO_ASPECT_RATIO_FIELDS.has(field.name)) return 'aspect-ratio'
  if (VIDEO_DURATION_FIELDS.has(field.name)) return 'duration'
  if (VIDEO_AUDIO_FIELDS.has(field.name)) return 'audio'
  if (VIDEO_QUALITY_FIELDS.has(field.name)) return 'quality'
  return 'other'
}

/** Visual role driven only by the selected Heart schema field (never by a hardcoded model list). */
export type CanvasSchemaVisualRole = 'aspect-ratio' | 'duration' | 'duration-default' | 'audio' | 'count' | 'quality' | 'custom-size'
  | 'background' | 'output-format' | 'watermark' | 'compression' | 'model-options' | 'choice-tiles' | 'number' | 'text' | 'json'

export function canvasSchemaFieldAllowsCustomSize(model: UserModelListItem | null | undefined, field: CanvasSchemaField): boolean {
  if (model?.modelType !== 'image') return false
  if (String(field.widget ?? '').trim().toLowerCase() === 'custom-size') return true
  const text = `${field.description ?? ''} ${field.label ?? ''}`
  return /width\s*[x×*]\s*height|宽\s*[x×*]\s*高|w\s*[x×*]\s*h/i.test(text)
}

export function canvasSchemaVisualRole(model: UserModelListItem | null | undefined, field: CanvasSchemaField): CanvasSchemaVisualRole {
  const widget = String(field.widget ?? '').trim().toLowerCase()
  const name = field.name
  const hasChoices = Boolean(field.choices?.length)
  const numeric = field.type === 'number' || field.type === 'integer'
  const isImage = model?.modelType === 'image'
  const isVideo = model?.modelType === 'video'
  if ((isImage || isVideo) && SCHEMA_RATIO_FIELDS.has(name)) return hasChoices ? 'aspect-ratio' : 'text'
  if ((isImage || isVideo) && widget === 'aspect-ratio') return hasChoices ? 'aspect-ratio' : 'text'
  // A duration without choices or a complete min/max/step range must never fall back to a raw
  // number input. It stays in the duration slot as a consistent read-only default-value row.
  if (isVideo && (SCHEMA_DURATION_FIELDS.has(name) || widget === 'duration-slider') && numeric) {
    return canvasVideoDurationControl(field).kind === 'unsupported' ? 'duration-default' : 'duration'
  }
  if (SCHEMA_AUDIO_FIELDS.has(name) && field.type === 'boolean') return 'audio'
  if ((isImage || isVideo) && widget === 'audio-toggle' && field.type === 'boolean') return 'audio'
  if ((isImage || isVideo) && SCHEMA_COUNT_FIELDS.has(name) && (numeric || hasChoices)) return 'count'
  if ((isImage || isVideo) && widget === 'count-tiles' && (numeric || hasChoices)) return 'count'
  if (isImage && widget === 'custom-size') return 'custom-size'
  if (isImage && name === 'size' && !hasChoices) return 'custom-size'
  if ((isImage || isVideo) && SCHEMA_QUALITY_FIELDS.has(name)) return hasChoices ? 'quality' : 'text'
  if (widget === 'quality-tiles') return hasChoices ? 'quality' : numeric ? 'number' : 'text'
  if (isImage && SCHEMA_BACKGROUND_FIELDS.has(name) && hasChoices) return 'background'
  if (isImage && widget === 'background-tiles') return hasChoices ? 'background' : 'text'
  if (isImage && SCHEMA_OUTPUT_FORMAT_FIELDS.has(name) && hasChoices) return 'output-format'
  if (isImage && widget === 'output-format-tiles') return hasChoices ? 'output-format' : 'text'
  if (SCHEMA_WATERMARK_FIELDS.has(name) && field.type === 'boolean') return 'watermark'
  if ((isImage || isVideo) && widget === 'watermark-toggle' && hasChoices) return 'watermark'
  if (numeric && SCHEMA_COMPRESSION_FIELDS.has(name)) return 'compression'
  // Primary model-specific option groups (for example generation_mode) stay in the main area
  // before the generic "more parameters" section, using the same choice-tile control everywhere.
  if ((isImage || isVideo) && hasChoices && (name === 'generation_mode' || widget === 'model-options')) return 'model-options'
  if (field.type === 'object' || field.type === 'array') return 'json'
  if (hasChoices) return 'choice-tiles'
  if (numeric) return 'number'
  return 'text'
}

export function videoAspectRatioDisplayLabel(value: unknown): string {
  const text = String(value ?? '')
  const normalized = text.trim().toLowerCase()
  if (normalized === 'adaptive') return '自适应'
  if (normalized === 'auto') return '自动'
  return text
}

export function videoSchemaChoiceDisplayLabel(field: CanvasSchemaField, choice: CanvasSchemaChoice): string {
  if (typeof choice.value === 'boolean') return choice.value ? '开启' : '关闭'
  if (canvasVideoSchemaFieldGroup(field) === 'aspect-ratio') return videoAspectRatioDisplayLabel(choice.value)
  return String(choice.label || choice.value).toUpperCase()
}

function isCanvasManagedInput(parameter: ModelParameter): boolean {
  if (CANVAS_INPUT_FIELDS.has(parameter.name)) return true
  // Model adapters translate the prompt + canvas references into these protocol arrays
  // (Hy-Image messages, Kling contents, MiniMax/WAND content). Never ask users to type JSON.
  if (PROTOCOL_MEDIA_FIELDS.has(parameter.name)
    && (parameter.type === 'array' || parameter.type === 'object')
    && (MEDIA_WIDGETS.has(String(parameter.widget || '').toLowerCase()) || parameter.type === 'array')) return true
  if (MEDIA_WIDGETS.has(String(parameter.widget || '').toLowerCase())) {
    return parameter.type !== 'array' && parameter.type !== 'object'
  }
  return false
}

/** True when the current schema declares a canvas-fed reference/input field. */
export function canvasModelDeclaresReferenceInput(model?: UserModelListItem | null): boolean {
  return schemaOf(model).some((parameter) => isCanvasManagedInput(parameter)
    && parameter.name !== 'prompt' && parameter.name !== 'text' && parameter.name !== 'ttsText')
}

function rawChoices(parameter: ModelParameter): unknown[] {
  if (Array.isArray(parameter.choices) && parameter.choices.length) return parameter.choices
  if (parameter.type === 'boolean') return [true, false]
  return []
}

/** A choice may be a raw value or an explicit `{value,label}` pair from a field-level override. */
function rawChoiceValue(choice: unknown): unknown {
  return choice && typeof choice === 'object' && !Array.isArray(choice) && 'value' in choice
    ? (choice as { value?: unknown }).value
    : choice
}

function rawChoiceLabel(choice: unknown): string | undefined {
  if (!choice || typeof choice !== 'object' || Array.isArray(choice) || !('value' in choice)) return undefined
  const label = (choice as { label?: unknown }).label
  return typeof label === 'string' && label.trim() ? label.trim() : undefined
}

function parameterChoices(parameter: ModelParameter): CanvasSchemaChoice[] {
  const seen = new Set<string>()
  const result: CanvasSchemaChoice[] = []
  for (const raw of rawChoices(parameter)) {
    const value = coerceSchemaChoice(parameter, rawChoiceValue(raw))
    const key = `${typeof value}:${String(value)}`
    if (seen.has(key)) continue
    seen.add(key)
    const explicit = rawChoiceLabel(raw)
    result.push({ value, label: explicit ?? choiceLabel(value) })
  }
  return result
}

export function coerceSchemaChoice(parameter: ModelParameter, raw: unknown): string | number | boolean {
  if (parameter.type === 'boolean') {
    if (typeof raw === 'boolean') return raw
    const normalized = String(raw ?? '').trim().toLowerCase()
    if (BOOLEAN_TRUE.has(normalized)) return true
    if (BOOLEAN_FALSE.has(normalized)) return false
  }
  if (parameter.type === 'number' || parameter.type === 'integer') {
    const numeric = Number(raw)
    if (Number.isFinite(numeric)) return numeric
  }
  return String(raw ?? '')
}

function choiceLabel(value: string | number | boolean) {
  return typeof value === 'boolean' ? (value ? '开启' : '关闭') : String(value)
}

function isEmptySchemaValue(value: unknown) {
  return value === undefined || value === null || typeof value === 'string' && !value.trim() || Array.isArray(value) && value.length === 0
}

function schemaFieldBase(model: UserModelListItem | null | undefined, parameter: ModelParameter): CanvasSchemaField | null {
  if (!parameter.name) return null
  const choices: CanvasSchemaChoice[] = parameterChoices(parameter)
  const numeric = parameter.type === 'number' || parameter.type === 'integer'
  const structured = parameter.type === 'object' || parameter.type === 'array'
  const widget = parameter.widget == null ? undefined : String(parameter.widget).trim().toLowerCase() || undefined
  const raw = parameter.defaultValue
  const defaultValue = raw === undefined || raw === null || (typeof raw === 'string' && !raw.trim())
    ? undefined
    : structured ? raw : coerceSchemaChoice(parameter, raw)
  const properties = parameter.properties?.length
    ? parameter.properties.map((child) => schemaFieldBase(model, child)).filter((child): child is CanvasSchemaField => Boolean(child))
    : undefined
  return {
    name: parameter.name,
    label: parameter.label?.trim() || parameter.name.replaceAll('_', ' '),
    description: parameter.description,
    required: parameter.required === true,
    type: parameter.type,
    kind: structured ? 'json' : choices.length ? 'select' : numeric ? 'number' : 'text',
    widget,
    choices: choices.length ? choices : undefined,
    defaultValue,
    ...(properties?.length ? { properties } : {}),
    minimum: parameter.minimum,
    maximum: parameter.maximum,
    step: parameter.step,
    ...(numeric && !choices.length && parameter.minimum === undefined && parameter.maximum === undefined && parameter.step === undefined
      ? { numericConstraintsMissing: true } : {}),
    ...(widget === 'hidden' ? { hidden: true } : {}),
  }
}

export function canvasModelParameterFields(model?: UserModelListItem | null, supplied?: Record<string, unknown> | null): CanvasSchemaField[] {
  const result: CanvasSchemaField[] = []
  const constraints = model?.parameterRules?.length ? modelParameterConstraints(model, supplied ?? {}) : undefined
  for (const parameter of schemaOf(model)) {
    if (!parameter.name || TRANSPORT_FIELDS.has(parameter.name) || PROMPT_FIELDS.has(parameter.name) || isCanvasManagedInput(parameter)) continue
    if (model?.modelType === 'text' && !TEXT_PARAMETER_FIELDS.has(parameter.name)) continue
    const constraint = constraints?.get(parameter.name)
    // A forbidden optional field disappears; keep a stale explicit value visible so its error can be fixed.
    if (constraint?.forbidden && isEmptySchemaValue(supplied?.[parameter.name])) continue
    // The raw schema is authoritative. Legacy normalized capability option lists are not schema fallbacks.
    let choices: CanvasSchemaChoice[] = parameterChoices(parameter)
    if (constraint?.choices) {
      const allowed = constraint.choices.map((value) => coerceSchemaChoice(parameter, value))
      choices = choices.length
        ? choices.filter((option) => allowed.some((value) => value === option.value))
        : allowed.filter((value, index) => allowed.indexOf(value) === index).map((value) => ({ value, label: choiceLabel(value) }))
    }
    const numeric = parameter.type === 'number' || parameter.type === 'integer'
    const structured = parameter.type === 'object' || parameter.type === 'array'
    const widget = parameter.widget == null ? undefined : String(parameter.widget).trim().toLowerCase() || undefined
    const minimum = constraint?.minimum ?? parameter.minimum
    const maximum = constraint?.maximum ?? parameter.maximum
    const step = constraint?.step ?? parameter.step
    result.push({
      name: parameter.name,
      label: parameter.label?.trim() || parameter.name.replaceAll('_', ' '),
      description: parameter.description,
      required: parameter.required === true || constraint?.required === true,
      type: parameter.type,
      kind: structured ? 'json' : choices.length ? 'select' : numeric ? 'number' : 'text',
      widget,
      choices: choices.length ? choices : undefined,
      minimum,
      maximum,
      step,
      defaultValue: schemaFieldBase(model, parameter)?.defaultValue,
      ...(parameter.properties?.length ? { properties: schemaFieldBase(model, parameter)?.properties } : {}),
      ...(numeric && !choices.length && minimum === undefined && maximum === undefined && step === undefined
        ? { numericConstraintsMissing: true } : {}),
      ...(constraint?.forbidden ? { forbidden: true } : {}),
      ...(widget === 'hidden' ? { hidden: true } : {}),
    })
  }
  return result
}

/** Values retained for a canvas node are raw backend names, never invented defaults. */
export function canvasModelParameterValues(model?: UserModelListItem | null, raw?: Record<string, unknown> | null): Record<string, unknown> {
  const allowed = new Set(canvasModelParameterFields(model, raw).filter((field) => !field.hidden).map((field) => field.name))
  const result: Record<string, unknown> = {}
  for (const [name, value] of Object.entries(raw ?? {})) {
    if (!allowed.has(name) || value === undefined) continue
    result[name] = value
  }
  return result
}

export function schemaFieldDefault(model: UserModelListItem | null | undefined, field: CanvasSchemaField): unknown {
  if (field.defaultValue !== undefined) return field.defaultValue
  const parameter = schemaOf(model).find((item) => item.name === field.name)
  const raw = parameter?.defaultValue
  if (raw !== undefined && raw !== null && !(typeof raw === 'string' && !raw.trim())) {
    if (field.type === 'object' || field.type === 'array') return raw
    return parameter ? coerceSchemaChoice(parameter, raw) : raw
  }
  // Provider objects (for example Kling settings) have no single default map but their
  // declared child defaults are sent so the vendor body matches what the user sees.
  if (field.type === 'object' && field.properties?.length) {
    const nested: Record<string, unknown> = {}
    for (const child of field.properties) {
      if (child.hidden || child.forbidden || child.defaultValue === undefined) continue
      nested[child.name] = child.defaultValue
    }
    if (Object.keys(nested).length) return nested
  }
  return undefined
}

export function describeSchemaFieldValue(field: CanvasSchemaField, value: unknown): string {
  if (field.choices) return field.choices.find((option) => option.value === value)?.label ?? String(value)
  if (typeof value === 'boolean') return value ? '开启' : '关闭'
  if (typeof value === 'object') return JSON.stringify(value)
  return String(value)
}

/** Official pixel-area tiers may be displayed without exposing raw pixel counts. */
export function formatAreaTierLabel(value: unknown): string | undefined {
  const raw = String(value ?? '').trim()
  if (raw === '1048576') return '1K'
  if (raw === '2359296') return '1.5K'
  if (raw === '4194304') return '2K'
  return undefined
}

export function canvasSchemaChipLabel(model: UserModelListItem | null | undefined, fields: CanvasSchemaField[], values?: Record<string, unknown> | null): string {
  const parts: string[] = []
  for (const field of fields) {
    if (field.forbidden || field.hidden) continue
    const value = values?.[field.name] === undefined ? schemaFieldDefault(model, field) : values[field.name]
    if (value === undefined || value === '') continue
    parts.push(describeSchemaFieldValue(field, value))
    if (parts.length === 3) break
  }
  return parts.join(' · ') || '模型参数'
}

/** Video chip summary keeps ratio, clarity and duration visible even when the schema declares them later. */
export function canvasVideoSchemaChipLabel(model: UserModelListItem | null | undefined, fields: CanvasSchemaField[], values?: Record<string, unknown> | null): string {
  const parts: string[] = []
  for (const group of ['aspect-ratio', 'quality', 'duration', 'audio', 'other'] as const) {
    for (const field of fields) {
      if (field.forbidden || field.hidden || canvasVideoSchemaFieldGroup(field) !== group) continue
      const value = values?.[field.name] === undefined ? schemaFieldDefault(model, field) : values[field.name]
      if (value === undefined || value === null || value === '') continue
      let label: string
      if (group === 'aspect-ratio') label = videoAspectRatioDisplayLabel(value)
      else if (group === 'quality') label = describeSchemaFieldValue(field, value).toUpperCase()
      else if (group === 'duration') {
        label = Number(value) === -1
          ? canvasVideoDurationControl(field).supportsAutomatic ? '自动时长' : '-1 秒'
          : `${String(value)} 秒`
      }
      else if (group === 'audio' && typeof value === 'boolean') label = value ? '生成音频' : '无声视频'
      else label = describeSchemaFieldValue(field, value)
      parts.push(label)
      if (parts.length === 3) return parts.join(' · ')
    }
  }
  return parts.join(' · ') || '模型参数'
}

export function numberFromSchemaValues(values: Record<string, unknown>, names: string[]): number | undefined {
  for (const name of names) {
    const value = values[name]
    if (value === undefined || value === null || value === '' || typeof value === 'boolean') continue
    const numeric = Number(value)
    if (Number.isFinite(numeric)) return numeric
  }
  return undefined
}

export function booleanFromSchemaValues(values: Record<string, unknown>, names: string[]): boolean | undefined {
  for (const name of names) {
    if (typeof values[name] === 'boolean') return values[name] as boolean
  }
  return undefined
}

export function stringFromSchemaValues(values: Record<string, unknown>, names: string[]): string | undefined {
  for (const name of names) {
    const value = values[name]
    if (typeof value === 'string' && value.trim()) return value.trim()
  }
  return undefined
}

/** Defaults shown by the canvas plus the user's explicit overrides, limited to this capability's declared fields. */
export function canvasModelEffectiveParameterValues(model?: UserModelListItem | null, raw?: Record<string, unknown> | null): Record<string, unknown> {
  const result: Record<string, unknown> = {}
  for (const field of canvasModelParameterFields(model, raw)) {
    if (field.forbidden) continue
    // A hidden control is not user-editable: transmit the schema default even if an old
    // canvas node still carries a value from before the model metadata was updated.
    const explicit = field.hidden ? undefined : raw?.[field.name]
    const value = explicit === undefined ? schemaFieldDefault(model, field) : explicit
    if (value !== undefined && value !== null && value !== '') result[field.name] = value
  }
  return result
}

function validateSchemaValue(field: CanvasSchemaField, value: unknown, key: string, errors: Record<string, string>, maxOutputCount?: number) {
  if (field.hidden) return
  if (isEmptySchemaValue(value)) {
    if (field.required) errors[key] = '请填写此项'
    return
  }
  if (field.type === 'object' || field.type === 'array') {
    const expected = field.type === 'array' ? Array.isArray(value) : Boolean(value) && typeof value === 'object' && !Array.isArray(value)
    if (!expected) { errors[key] = field.type === 'array' ? '请输入 JSON 数组' : '请输入 JSON 对象'; return }
    if (field.type === 'object' && field.properties?.length) {
      for (const child of field.properties) {
        if (child.hidden) continue
        const record = value as Record<string, unknown>
        const provided = record[child.name]
        validateSchemaValue(child, isEmptySchemaValue(provided) ? child.defaultValue : provided, key + '.' + child.name, errors, undefined)
      }
    }
    return
  }
  if (field.type === 'boolean') {
    if (typeof value !== 'boolean') { errors[key] = '请选择开启或关闭'; return }
    if (field.choices?.length && !field.choices.some((option) => option.value === value)) errors[key] = '请选择当前参数组合允许的选项'
    return
  }
  if (field.type === 'number' || field.type === 'integer') {
    const numeric = typeof value === 'number' ? value : Number(value)
    const countField = COUNT_FIELDS.has(field.name)
    if (typeof value === 'boolean' || !Number.isFinite(numeric) || (field.type === 'integer' || countField) && !Number.isInteger(numeric)) {
      errors[key] = field.type === 'integer' || countField ? '请输入整数' : '请输入数字'
    } else if (field.minimum !== undefined && numeric < field.minimum) errors[key] = `不能小于 ${field.minimum}`
    else if (field.maximum !== undefined && numeric > field.maximum) errors[key] = `不能大于 ${field.maximum}`
    else if (countField && numeric <= 0) errors[key] = '生成数量必须大于 0'
    else if (countField && maxOutputCount !== undefined && numeric > maxOutputCount) errors[key] = `生成数量不能超过 ${maxOutputCount}`
    else if (field.choices && !field.choices.some((option) => option.value === numeric)) errors[key] = '请选择当前参数组合允许的选项'
    else if (field.step !== undefined && field.step > 0) {
      const steps = (numeric - (field.minimum ?? 0)) / field.step
      if (Math.abs(steps - Math.round(steps)) > 1e-9) errors[key] = `请输入步长 ${field.step} 的整数倍`
    }
    return
  }
  if (field.choices && !field.choices.some((option) => option.value === value)) {
    errors[key] = '请选择当前参数组合允许的选项'
    return
  }
  if (typeof value !== 'string') errors[key] = '请输入文本'
}

/** Client-side required / type / range / parameterRules check for the schema popover and submit button. */
export function canvasModelParameterErrors(model: UserModelListItem, raw?: Record<string, unknown> | null): Record<string, string> {
  const errors: Record<string, string> = {}
  const declared = new Set(canvasModelParameterFields(model, raw).map((field) => field.name))
  for (const key of Object.keys(raw ?? {})) {
    if (!declared.has(key)) errors['__unknown__'] = `当前模型不支持参数：${key}`
  }
  const values = canvasModelEffectiveParameterValues(model, raw)
  const maxOutputCount = typeof model.maxOutputCount === 'number' && Number.isFinite(model.maxOutputCount) && model.maxOutputCount > 0
    ? Math.floor(model.maxOutputCount) : undefined
  for (const field of canvasModelParameterFields(model, raw)) {
    if (field.hidden) continue
    if (field.forbidden) {
      if (!isEmptySchemaValue(raw?.[field.name])) errors[field.name] = '当前参数组合不支持此项，请恢复模型默认后重新选择'
      continue
    }
    validateSchemaValue(field, values[field.name], field.name, errors, maxOutputCount)
  }
  return errors
}
