/** Canvas-only adapter from the raw Heart parameterSchema returned by /user/model/list. */
import type { UserModelListItem } from '~/types/business-api'
import type { ModelParameter } from '~/types/modelParameters'
import { modelParameterConstraints } from '~/utils/modelParameterConstraints'
import { parameterChoiceLabel, parameterNamedValueLabel } from '~/utils/studio/parameterChoiceLabels'
import { canvasParameterDescription } from './canvasParameterDescriptions'

export type CanvasSchemaChoice = { value: string | number | boolean; label: string }
export type CanvasParameterRuleContext = { materials?: Record<string, number> }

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
  /** choices were narrowed by parameterRules (not by the base schema). */
  constrained?: boolean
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

const ruleValues = (supplied: Record<string, unknown> | null | undefined, context?: CanvasParameterRuleContext): Record<string, unknown> =>
  context?.materials ? { ...(supplied ?? {}), materials: context.materials } : (supplied ?? {})
const sameChoice = (left: unknown, right: unknown): boolean => left === right
  || (left != null && right != null && typeof left !== 'object' && typeof right !== 'object' && String(left) === String(right))

const PROMPT_FIELDS = new Set(['prompt', 'text', 'ttsText'])
const CANVAS_INPUT_FIELDS = new Set([
  'image', 'images', 'image_list', 'image_url', 'imageUrl', 'referenceImageUrl', 'element_list', 'input', 'inputs',
  'first_frame', 'last_frame', 'first_frame_image', 'last_frame_image', 'first_frame_img', 'last_frame_img',
  'img_id', 'img_ids', 'image_references', 'submitted', 'videos',
  'audio_url',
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
const SCHEMA_AUDIO_FIELDS = new Set(['audio', 'audio_type', 'generate_audio', 'generate_audio_switch'])
const SCHEMA_MULTI_SHOT_FIELDS = new Set(['multi_shot', 'multiShot', 'generate_multi_clip_switch'])
const SCHEMA_COUNT_FIELDS = new Set(['n', 'expectedImageCount'])
const SCHEMA_QUALITY_FIELDS = new Set(['size', 'resolution', 'quality', 'area'])
const SCHEMA_BACKGROUND_FIELDS = new Set(['background'])
const SCHEMA_OUTPUT_FORMAT_FIELDS = new Set(['output_format'])
const SCHEMA_WATERMARK_FIELDS = new Set(['watermark', 'aigc_watermark'])
const SCHEMA_COMPRESSION_FIELDS = new Set(['output_compression'])

const SCHEMA_FIELD_TITLES: Record<string, string> = {
  size: '生成品质', resolution: '生成品质', quality: '生成品质', area: '生成品质',
  reasoningEnabled: '深度思考', reasoningLevel: '思考强度', reasoningBudgetTokens: '推理令牌上限', includeReasoning: '返回推理过程',
  aspect_ratio: '比例', ratio: '比例', aspectRatio: '比例',
  n: '生成数量', expectedImageCount: '生成数量', duration: '视频时长', durationSeconds: '视频时长',
  audio: '生成音频', audio_type: '音频类型', generate_audio: '生成音频', generate_audio_switch: '生成音频',
  background: '背景', output_format: '输出格式', watermark: '水印', aigc_watermark: '水印',
  negative_prompt: '反向提示词', negativePrompt: '反向提示词', seed: '随机种子',
  camera_movement: '镜头运动', response_format: '返回格式', output_compression: '输出压缩率',
  disable_prompt_enhanced: '关闭提示词增强', layer_decomposition: '图层拆分',
  optimize_prompt_options: '提示词优化选项', prompt_optimizer: '提示词优化',
  fast_pretreatment: '快速预处理', generate_multi_clip_switch: '多片段生成',
  motion: '运动强度', shootingTechnique: '拍摄手法', extra: '扩展参数',
  result_type: '生成类型', series_amount: '组图张数',
  gender: '音色性别', lyrics: '歌词',
  settings: '输出设置', options: '高级选项', skill: '长图场景', length: '页面长度',
  dynamic_range: '动态范围', multi_shot: '多镜头', character_orientation: '人物朝向',
  watermark_info: '水印',
  generation_mode: '生成模式', allow_auto_multi: '自动组图',
  enable_implicit_label: 'AIGC 标识', implicit_label: '自定义 AIGC 标识',
  moderation: '内容审核', input_moderation: '输入审核', skip_llm: '跳过模型改写',
  producer_id: '服务提供者编号', produce_id: '业务追踪标识',
  frame_rate: '生成帧率', logo_add: 'AI 生成标识', logo_param: '标识设置',
  enable_ir: '提示词优化',
  subjects: '主体参考',
}

export function canvasSchemaFieldTitle(field: CanvasSchemaField): string {
  return SCHEMA_FIELD_TITLES[field.name] || field.label || field.name
}

/** Visible Chinese explanation: authoritative schema text first, then the local fallback dictionary. */
export function canvasSchemaFieldDescription(field: Pick<CanvasSchemaField, 'name' | 'description'>): string | undefined {
  return canvasParameterDescription(field.name, field.description)
}

/** One required-empty message shape for both inline alerts and submit gating. */
export function canvasSchemaRequiredFieldMessage(field: CanvasSchemaField): string {
  const select = Boolean(field.choices?.length) || field.type === 'boolean'
  return (select ? '请选择' : '请填写') + canvasSchemaFieldTitle(field)
}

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
export type CanvasSchemaVisualRole = 'aspect-ratio' | 'duration' | 'duration-default' | 'audio' | 'multi-shot' | 'count' | 'quality' | 'custom-size'
  | 'background' | 'output-format' | 'watermark' | 'compression' | 'negative-prompt' | 'model-options' | 'choice-tiles' | 'number' | 'text' | 'subjects' | 'json'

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
  if ((isImage || isVideo) && SCHEMA_RATIO_FIELDS.has(name)) return 'aspect-ratio'
  if ((isImage || isVideo) && widget === 'aspect-ratio') return 'aspect-ratio'
  // A duration without choices or a complete min/max/step range must never fall back to a raw
  // number input. It stays in the duration slot as a consistent read-only default-value row.
  if (isVideo && (SCHEMA_DURATION_FIELDS.has(name) || widget === 'duration-slider') && numeric) {
    return canvasVideoDurationControl(field).kind === 'unsupported' ? 'duration-default' : 'duration'
  }
  if (SCHEMA_AUDIO_FIELDS.has(name) && (field.type === 'boolean' || hasChoices)) return 'audio'
  if ((isImage || isVideo) && widget === 'audio-toggle' && field.type === 'boolean') return 'audio'
  if (isVideo && (SCHEMA_MULTI_SHOT_FIELDS.has(name) || widget === 'multi-shot') && (hasChoices || field.type === 'boolean')) return 'multi-shot'
  if ((isImage || isVideo) && SCHEMA_COUNT_FIELDS.has(name) && (numeric || hasChoices)) return 'count'
  if ((isImage || isVideo) && widget === 'count-tiles' && (numeric || hasChoices)) return 'count'
  if (isImage && widget === 'custom-size') return 'custom-size'
  if (isImage && name === 'size' && !hasChoices) return 'custom-size'
  if ((isImage || isVideo) && SCHEMA_QUALITY_FIELDS.has(name)) return hasChoices ? 'quality' : 'text'
  if (widget === 'quality-tiles' && SCHEMA_QUALITY_FIELDS.has(name)) return hasChoices ? 'quality' : numeric ? 'number' : 'text'
  if (isImage && SCHEMA_BACKGROUND_FIELDS.has(name) && hasChoices) return 'background'
  if (isImage && widget === 'background-tiles') return hasChoices ? 'background' : 'text'
  if (isImage && SCHEMA_OUTPUT_FORMAT_FIELDS.has(name) && hasChoices) return 'output-format'
  if (isImage && widget === 'output-format-tiles') return hasChoices ? 'output-format' : 'text'
  if (SCHEMA_WATERMARK_FIELDS.has(name) && field.type === 'boolean') return 'watermark'
  if ((isImage || isVideo) && widget === 'watermark-toggle' && hasChoices) return 'watermark'
  if (numeric && SCHEMA_COMPRESSION_FIELDS.has(name)) return 'compression'
  if (isImage && (name === 'negative_prompt' || name === 'negativePrompt')) return 'negative-prompt'
  // Primary model-specific option groups (for example generation_mode) stay in the main area
  // before the generic "more parameters" section, using the same choice-tile control everywhere.
  if ((isImage || isVideo) && hasChoices && (name === 'generation_mode' || widget === 'model-options')) return 'model-options'
  if (field.type === 'array' && name === 'subjects') return 'subjects'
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

/** Chinese label for a value outside a declared choice list (used in chips/fallbacks). */
export function schemaNamedValueLabel(fieldName: string, value: unknown): string | undefined {
  return parameterNamedValueLabel(fieldName, value)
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
    result.push({ value, label: parameterChoiceLabel(parameter.name, value, explicit) })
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

export function canvasModelParameterFields(model?: UserModelListItem | null, supplied?: Record<string, unknown> | null, context?: CanvasParameterRuleContext): CanvasSchemaField[] {
  const hasVisibleRequiredDescendant = (fields: CanvasSchemaField[]): boolean => fields.some((field) =>
    (!field.hidden && !field.forbidden && field.required && field.defaultValue === undefined)
    || Boolean(field.properties?.length && hasVisibleRequiredDescendant(field.properties)))
  const constraints = model?.parameterRules?.length ? modelParameterConstraints(model, ruleValues(supplied, context)) : undefined
  const project = (parameter: ModelParameter, prefix: string, top: boolean): CanvasSchemaField | null => {
    if (!parameter.name) return null
    if (top && (TRANSPORT_FIELDS.has(parameter.name) || PROMPT_FIELDS.has(parameter.name) || isCanvasManagedInput(parameter))) return null
    if (top && model?.modelType === 'text' && !TEXT_PARAMETER_FIELDS.has(parameter.name)) return null
    const path = prefix + parameter.name
    const constraint = constraints?.get(path)
    const value = path.split('.').reduce<unknown>((current, key) => current && typeof current === 'object' && !Array.isArray(current) ? (current as Record<string, unknown>)[key] : undefined, supplied ?? {})
    // A forbidden optional field disappears; keep a stale explicit value visible so its error can be fixed.
    if (constraint?.forbidden && isEmptySchemaValue(value)) return null
    // The raw schema is authoritative. Legacy normalized capability option lists are not schema fallbacks.
    let choices: CanvasSchemaChoice[] = parameterChoices(parameter)
    if (constraint?.choices) {
      const allowed = constraint.choices.map((item) => coerceSchemaChoice(parameter, item))
      choices = choices.length
        ? choices.filter((option) => allowed.some((item) => item === option.value))
        : allowed.filter((item, index) => allowed.indexOf(item) === index).map((item) => ({ value: item, label: parameterChoiceLabel(parameter.name, item) }))
    }
    const numeric = parameter.type === 'number' || parameter.type === 'integer'
    const structured = parameter.type === 'object' || parameter.type === 'array'
    const widget = parameter.widget == null ? undefined : String(parameter.widget).trim().toLowerCase() || undefined
    const minimum = constraint?.minimum ?? parameter.minimum
    const maximum = constraint?.maximum ?? parameter.maximum
    const step = constraint?.step ?? parameter.step
    const properties = parameter.properties?.map((child) => project(child, path + '.', false)).filter((child): child is CanvasSchemaField => Boolean(child))
    const baseDefault = schemaFieldBase(model, parameter)?.defaultValue
    // Video generation mode is chosen by the composer capability chip; duplicate schema
    // fields are hidden, but their schema default still flows into effective request values.
    const redundantVideoMode = top && model?.modelType === 'video' && parameter.name === 'generation_mode'
      && (baseDefault !== undefined || !(parameter.required === true || constraint?.required === true))
    // A hidden optional container (for example implicit_label with producer_id/produce_id)
    // stays hidden: its children are only required when the container itself is supplied.
    // Only a required hidden container exposes its required-no-default leaves.
    const containerRequired = parameter.required === true || constraint?.required === true
    const hideField = (widget === 'hidden' || redundantVideoMode)
      && !(containerRequired && properties?.length && hasVisibleRequiredDescendant(properties))
    // A narrowed choice list must never present or send a default that the official rule excludes.
    const defaultValue = constraint?.choices && baseDefault !== undefined && baseDefault !== null
      && !choices.some((option) => sameChoice(option.value, baseDefault))
      ? (choices.some((option) => sameChoice(option.value, baseDefault)) ? baseDefault : choices[0]?.value)
      : baseDefault
    return {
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
      defaultValue,
      ...(properties?.length ? { properties } : {}),
      ...(numeric && !choices.length && minimum === undefined && maximum === undefined && step === undefined
        ? { numericConstraintsMissing: true } : {}),
      ...(constraint?.forbidden ? { forbidden: true } : {}),
      ...(constraint?.choices ? { constrained: true } : {}),
      ...(hideField ? { hidden: true } : {}),
    }
  }
  return schemaOf(model).map((parameter) => project(parameter, '', true)).filter((field): field is CanvasSchemaField => Boolean(field))
}

/** Values retained for a canvas node are raw backend names, never invented defaults. */
export function canvasModelParameterValues(model?: UserModelListItem | null, raw?: Record<string, unknown> | null, context?: CanvasParameterRuleContext): Record<string, unknown> {
  const fields = canvasModelParameterFields(model, raw, context).filter((field) => !field.hidden && !field.forbidden)
  const result: Record<string, unknown> = {}
  for (const [name, value] of Object.entries(raw ?? {})) {
    const field = fields.find((item) => item.name === name)
    if (!field || value === undefined) continue
    const pruned = pruneHiddenSchemaValue(field, value)
    if (pruned !== undefined) result[name] = pruned
  }
  return result
}

/** Removes stale values for hidden nested controls (for example a raw URL removed from a logo object). */
function pruneHiddenSchemaValue(field: CanvasSchemaField, value: unknown, sanitizeConstrained = true): unknown {
  // A legal option can disappear after another field changes (for example auto when references are removed).
  if (sanitizeConstrained && field.constrained && field.choices?.length && value != null && !field.choices.some((choice) => sameChoice(choice.value, value))) {
    return field.choices.some((choice) => sameChoice(choice.value, field.defaultValue)) ? field.defaultValue : field.choices[0]?.value
  }
  if (value === undefined || value === null || field.type !== 'object' || !field.properties?.length
    || typeof value !== 'object' || Array.isArray(value)) return value
  const source = value as Record<string, unknown>
  const result: Record<string, unknown> = {}
  for (const child of field.properties) {
    if (child.hidden || child.forbidden || !(child.name in source)) continue
    let childValue = source[child.name]
    // A resolution change can invalidate a previously selected sibling option. Never retain that stale
    // choice as the effective value: use the model default when still legal, otherwise the first legal option.
    if (child.choices?.length && childValue != null && !child.choices.some(choice => choice.value === childValue)) {
      childValue = child.choices.some(choice => choice.value === child.defaultValue)
        ? child.defaultValue : child.choices[0]?.value
    }
    const pruned = pruneHiddenSchemaValue(child, childValue, sanitizeConstrained)
    if (pruned !== undefined) result[child.name] = pruned
  }
  return Object.keys(result).length ? result : undefined
}

export function schemaFieldDefault(model: UserModelListItem | null | undefined, field: CanvasSchemaField): unknown {
  const legal = (candidate: unknown): unknown => {
    if (candidate === undefined || !field.choices?.length) return candidate
    if (field.choices.some((option) => sameChoice(option.value, candidate))) return candidate
    if (field.defaultValue !== undefined && field.choices.some((option) => sameChoice(option.value, field.defaultValue))) return field.defaultValue
    return field.choices[0]?.value
  }
  if (field.defaultValue !== undefined) return legal(field.defaultValue)
  const parameter = schemaOf(model).find((item) => item.name === field.name)
  const raw = parameter?.defaultValue
  if (raw !== undefined && raw !== null && !(typeof raw === 'string' && !raw.trim())) {
    if (field.type === 'object' || field.type === 'array') return raw
    return legal(parameter ? coerceSchemaChoice(parameter, raw) : raw)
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
  return parameterNamedValueLabel(field.name, value) ?? String(value)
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
      else if (group === 'audio') {
        if (typeof value === 'boolean') {
          if (!value) continue
          label = '生成音频'
        } else {
          const text = describeSchemaFieldValue(field, value)
          if (!text || text === '关闭' || text === 'false' || text === '0' || /^(关|否|关闭|不开启)$/.test(text)) continue
          label = text
        }
      }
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
export function canvasModelEffectiveParameterValues(model?: UserModelListItem | null, raw?: Record<string, unknown> | null, context?: CanvasParameterRuleContext): Record<string, unknown> {
  const result: Record<string, unknown> = {}
  for (const field of canvasModelParameterFields(model, raw, context)) {
    if (field.forbidden) continue
    // A hidden control is not user-editable: transmit the schema default even if an old
    // canvas node still carries a value from before the model metadata was updated.
    const explicit = field.hidden ? undefined : pruneHiddenSchemaValue(field, raw?.[field.name], false)
    const value = explicit === undefined ? schemaFieldDefault(model, field) : explicit
    if (value !== undefined && value !== null && value !== '') result[field.name] = value
  }
  return result
}

function validateSchemaValue(field: CanvasSchemaField, value: unknown, key: string, errors: Record<string, string>, maxOutputCount?: number, model?: UserModelListItem | null) {
  if (field.hidden) return
  if (isEmptySchemaValue(value)) {
    if (field.required) errors[key] = canvasSchemaRequiredFieldMessage(field)
    return
  }
  if (field.name === 'footnote' && typeof value === 'string' && Array.from(value).length > 16) {
    errors[key] = '水印文字最多 16 个 Unicode 字符'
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
        validateSchemaValue(child, isEmptySchemaValue(provided) ? child.defaultValue : provided, key + '.' + child.name, errors, undefined, model)
      }
    }
    if (field.type === 'array' && field.name === 'subjects') validateSubjectReferences(value, key, errors)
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
  // Some official image models expose resolution choices *and* support a custom W×H string.
  const customSize = field.name === 'size' && canvasSchemaFieldAllowsCustomSize(model, field)
    && typeof value === 'string' && /^\d+\s*[x×*]\s*\d+$/i.test(value.trim())
  if (field.choices && !field.choices.some((option) => option.value === value) && !customSize) {
    errors[key] = '请选择当前参数组合允许的选项'
    return
  }
  if (typeof value !== 'string') errors[key] = '请输入文本'
}

function validateSubjectReferences(value: unknown, key: string, errors: Record<string, string>) {
  if (!Array.isArray(value)) { errors[key] = '请输入主体引用列表'; return }
  const allowed = new Set(['name', 'images', 'videos', 'voice_id', 'voiceId'])
  const aliasError = (aliases: unknown): boolean => Array.isArray(aliases)
    ? aliases.some(alias => typeof alias !== 'string' || !alias.trim() || /^[a-z][a-z0-9+.-]*:/i.test(alias.trim()) || /[\\/]/.test(alias.trim()))
    : true
  for (const raw of value) {
    if (!raw || typeof raw !== 'object' || Array.isArray(raw)) { errors[key] = '主体引用结构有误'; return }
    const item = raw as Record<string, unknown>
    const unknown = Object.keys(item).find(name => !allowed.has(name))
    if (unknown) { errors[key] = `主体引用包含不支持的字段：${unknown}`; return }
    if (typeof item.name !== 'string' || !item.name.trim()) { errors[key] = '请填写主体名称'; return }
    if (item.images !== undefined && aliasError(item.images)) { errors[key] = '图片引用请填写画布素材名称，不要填写 URL 或路径'; return }
    if (item.videos !== undefined && aliasError(item.videos)) { errors[key] = '视频引用请填写画布素材名称，不要填写 URL 或路径'; return }
    const hasImages = Array.isArray(item.images) && item.images.length > 0
    const hasVideos = Array.isArray(item.videos) && item.videos.length > 0
    const hasVoice = typeof (item.voice_id ?? item.voiceId) === 'string' && String(item.voice_id ?? item.voiceId).trim().length > 0
    if (!hasImages && !hasVideos && !hasVoice) { errors[key] = '请为主体添加图片、视频引用或音色 ID'; return }
    if ((item.voice_id !== undefined && typeof item.voice_id !== 'string') || (item.voiceId !== undefined && typeof item.voiceId !== 'string')) {
      errors[key] = '音色 ID 请填写文本'; return
    }
  }
}

/** Client-side required / type / range / parameterRules check for the schema popover and submit button. */
export function canvasModelParameterErrors(model: UserModelListItem, raw?: Record<string, unknown> | null, context?: CanvasParameterRuleContext): Record<string, string> {
  const errors: Record<string, string> = {}
  const declared = new Set(canvasModelParameterFields(model, raw, context).map((field) => field.name))
  for (const key of Object.keys(raw ?? {})) {
    if (!declared.has(key)) errors['__unknown__'] = `当前模型不支持参数：${key}`
  }
  const values = canvasModelEffectiveParameterValues(model, raw, context)
  const maxOutputCount = typeof model.maxOutputCount === 'number' && Number.isFinite(model.maxOutputCount) && model.maxOutputCount > 0
    ? Math.floor(model.maxOutputCount) : undefined
  for (const field of canvasModelParameterFields(model, raw, context)) {
    if (field.hidden) continue
    if (field.forbidden) {
      if (!isEmptySchemaValue(raw?.[field.name])) errors[field.name] = '当前参数组合不支持此项，请恢复模型默认后重新选择'
      continue
    }
    validateSchemaValue(field, values[field.name], field.name, errors, maxOutputCount, model)
  }
  // Hy-Image-3.5 family (identified structurally: size + generate_max_pixels):
  // official width/height [256, 8192]; area ≤ 4194304 (non-preview / 2K) or 16777216 (preview / 4K).
  const allFields = canvasModelParameterFields(model, raw, context)
  const hyImageSize = model?.modelType === 'image'
    && allFields.some(f => f.name === 'size') && allFields.some(f => f.name === 'generate_max_pixels')
  if (hyImageSize && errors.size === undefined) {
    const rawSize = values.size
    if (typeof rawSize === 'string' && rawSize.trim()) {
      const match = rawSize.trim().match(/^(\d+)\s*[x×*]\s*(\d+)$/i)
      const maxArea = allFields.some(f => f.name === 'session') ? 16777216 : 4194304
      const width = match ? Number(match[1]) : 0
      const height = match ? Number(match[2]) : 0
      if (!match || width < 256 || width > 8192 || height < 256 || height > 8192 || width * height > maxArea) {
        errors.size = `尺寸须为 宽x高，宽高各 256~8192 像素，面积不超过 ${maxArea} 像素`
      }
    }
  }
  // Seedream family (identified structurally: size + layer_decomposition + images): official custom W×H
  // total pixels [921600, 4624220] and aspect ratio [1/16, 16]; layer decomposition accepts tiers only.
  const seedreamSize = model?.modelType === 'image'
    && allFields.some(f => f.name === 'size') && allFields.some(f => f.name === 'layer_decomposition')
  if (seedreamSize && errors.size === undefined && typeof values.size === 'string') {
    const sizeText = values.size.trim()
    const match = sizeText.match(/^(\d+)\s*[x×*]\s*(\d+)$/i)
    if (match) {
      const width = Number(match[1])
      const height = Number(match[2])
      const pixels = width * height
      const layer = values.layer_decomposition === true || String(values.layer_decomposition) === 'true'
      if (layer) errors.size = '图层拆分场景仅支持 1K、1.5K、2K 分辨率档位，不支持自定义宽高'
      else if (!(width > 0) || !(height > 0) || pixels < 921600 || pixels > 4624220 || width / height < 1 / 16 || width / height > 16) {
        errors.size = '自定义尺寸总像素须在 921600~4624220 之间，宽高比在 1:16~16:1 之间'
      }
    }
  }
  // Minimax H3-Image family (identified structurally: size + area + output_compression): official custom
  // W×H area [655360, 20000000], aspect ratio [1:3,3:1]; aspect_ratio X:Y with 1..300 integers, ratio [1:3,3:1].
  const minimaxImageSize = model?.modelType === 'image'
    && allFields.some(f => f.name === 'size') && allFields.some(f => f.name === 'area') && allFields.some(f => f.name === 'output_compression')
  if (minimaxImageSize) {
    if (errors.size === undefined && typeof values.size === 'string' && values.size.trim() && values.size.trim().toLowerCase() !== 'auto') {
      const sizeMatch = values.size.trim().match(/^(\d+)\s*[x×*]\s*(\d+)$/i)
      const width = sizeMatch ? Number(sizeMatch[1]) : 0
      const height = sizeMatch ? Number(sizeMatch[2]) : 0
      const pixels = width * height
      if (!sizeMatch || width <= 0 || height <= 0 || pixels < 655360 || pixels > 20000000 || width / height < 1 / 3 || width / height > 3) {
        errors.size = '自定义尺寸面积须在 655360~20000000 像素之间，宽高比在 1:3~3:1 之间'
      }
    }
    if (errors.aspect_ratio === undefined && typeof values.aspect_ratio === 'string' && values.aspect_ratio.trim() && values.aspect_ratio.trim().toLowerCase() !== 'auto') {
      const ratioMatch = values.aspect_ratio.trim().match(/^(\d+)\s*:\s*(\d+)$/)
      const rw = ratioMatch ? Number(ratioMatch[1]) : 0
      const rh = ratioMatch ? Number(ratioMatch[2]) : 0
      if (!ratioMatch || rw < 1 || rw > 300 || rh < 1 || rh > 300 || rw / rh < 1 / 3 || rw / rh > 3) {
        errors.aspect_ratio = '宽高比须为 X:Y（X、Y 为 1~300 整数），且比例在 1:3~3:1 之间'
      }
    }
  }
  return errors
}
