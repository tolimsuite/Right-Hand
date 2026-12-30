/**
 * Canvas audio adaptation for the raw Heart parameterSchema returned by /user/model/list.
 * Legacy business models may still expose capability.audio; that contract is used unchanged.
 */
import type { UserModelListItem } from '@/types/business-api'
import type { AudioClientContract, AudioFileContract, AudioSchema } from '@/types/audio-model'
import type { ModelParameter, ModelParameterCondition, ModelParameterRule } from '@/types/modelParameters'
import { coerceSchemaChoice } from './modelParameterSchema'

export type CanvasAudioCapability = NonNullable<UserModelListItem['availableCapabilities']>[number]
export type CanvasAudioModeKind = 'speech' | 'music' | 'dubbing'

/** Ordinary canvas audio nodes create audio; recognition / realtime / interpretation models need their own flows. */
export const CANVAS_AUDIO_GENERATION_MODES: readonly string[] = ['text_to_speech', 'text_to_music', 'dubbing']
const GENERATION_MODES = new Set(CANVAS_AUDIO_GENERATION_MODES)
const PROMPT_FIELDS = ['prompt', 'text', 'ttsText', 'lyrics'] as const

const normalizeMode = (value: unknown) => String(value ?? '').trim().toLowerCase()

const AUDIO_MODE_LABELS: Record<string, string> = {
  text_to_speech: '语音合成',
  text_to_music: '音乐生成',
  dubbing: '配音',
}

/** Heart stores vendor API labels such as "Audio API: wand/..." — never show those in the audio capability menu. */
export function canvasAudioCapabilityDisplayLabel(capability: CanvasAudioCapability): string {
  const modeLabel = AUDIO_MODE_LABELS[normalizeMode(capability.generateMode)] ?? ''
  const code = String(capability.code ?? '').toLowerCase()
  if (code.includes('instrumental')) return '纯音乐生成'
  if (code.includes('easy_generation')) return '简易音乐生成'
  if (code.includes('clone')) return '音色克隆'
  if (code.includes('design')) return '音色设计'
  if (modeLabel) return modeLabel
  const raw = String(capability.label ?? '').trim()
  if (raw && !/API\s*:|wand[_-]|^[\x00-\x7F]+$/.test(raw)) return raw
  return raw.replace(/^.*?:\s*/, '') || String(capability.code ?? '')
}

export function canvasAudioModeKind(generateMode?: string | null): CanvasAudioModeKind | null {
  const mode = normalizeMode(generateMode)
  if (mode === 'text_to_speech') return 'speech'
  if (mode === 'text_to_music') return 'music'
  if (mode === 'dubbing') return 'dubbing'
  return null
}

/** Only enabled audio generation capabilities may be shown in the ordinary audio node. */
export function canvasAudioCapabilities(model?: UserModelListItem | null): CanvasAudioCapability[] {
  if (!model || model.modelType !== 'audio') return []
  const listed = (model.availableCapabilities ?? []).filter((cap) => GENERATION_MODES.has(normalizeMode(cap.generateMode)))
  if (listed.length) return listed
  if (model.availableCapabilities?.length) return []
  const mode = normalizeMode(model.generateMode)
  if (!GENERATION_MODES.has(mode)) return []
  return [{
    code: model.capabilityCode || mode,
    label: model.modelName,
    generateMode: mode,
    parameterSchema: model.parameterSchema,
    parameterRules: model.parameterRules,
    billing: model.billing,
  }]
}

export function canvasAudioModels(models: UserModelListItem[]): UserModelListItem[] {
  return (models ?? []).filter((model) => canvasAudioCapabilities(model).length > 0)
}

/** A stored capability code is authoritative: a stale value stays invalid instead of silently switching modes. */
export function canvasAudioCapabilityFor(
  model: UserModelListItem | undefined,
  requestedCode?: string | null
): CanvasAudioCapability | undefined {
  const capabilities = canvasAudioCapabilities(model)
  const requested = String(requestedCode ?? '').trim()
  if (requested) return capabilities.find((cap) => cap.code === requested)
  return capabilities.find((cap) => cap.code === model?.capabilityCode) ?? capabilities[0]
}

const inlineAudioDataField = (name: string) => name === 'data' || /_(?:data|base64)$/.test(name)

function audioMediaType(parameter: ModelParameter): AudioFileContract['mediaType'] | undefined {
  const widget = String(parameter.widget ?? '').toLowerCase()
  const namedMedia = ['audio_url', 'audioUrl', 'audio_data', 'input_url', 'video_url', 'videoUrl', 'image_url', 'imageUrl']
  if (widget !== 'media' && !namedMedia.includes(parameter.name)) return undefined
  const description = String(parameter.description ?? '')
  if (/video|视频|影片/i.test(description) && !/audio|音频|语音/i.test(description)) return 'VIDEO'
  if (/image|图片|图像/i.test(description) && !/audio|音频|语音/i.test(description)) return 'IMAGE'
  if (/input_url/i.test(parameter.name) && /video|视频|影片/i.test(`${parameter.label ?? ''} ${description}`)) return 'VIDEO'
  return 'AUDIO'
}

function audioPromptField(parameters: ModelParameter[]): string {
  for (const name of PROMPT_FIELDS) {
    const parameter = parameters.find((item) => item.name === name)
    if (parameter && parameter.type === 'string' && !audioMediaType(parameter)) return name
  }
  return ''
}

function coerceAudioValue(parameter: ModelParameter, raw: unknown): unknown {
  if (parameter.type === 'boolean') {
    if (typeof raw === 'boolean') return raw
    const normalized = String(raw ?? '').trim().toLowerCase()
    if (['true', '1'].includes(normalized)) return true
    if (['false', '0'].includes(normalized)) return false
  }
  if (parameter.type === 'number' || parameter.type === 'integer') {
    const numeric = Number(raw)
    if (Number.isFinite(numeric)) return numeric
  }
  return coerceSchemaChoice(parameter, raw)
}

function audioSchemaFromParameter(parameter: ModelParameter): AudioSchema {
  const schema: AudioSchema = {
    type: parameter.type,
    title: parameter.label?.trim() || parameter.name,
    description: parameter.description,
  }
  if (parameter.defaultValue !== undefined) schema.default = coerceAudioValue(parameter, parameter.defaultValue)
  if (parameter.type === 'boolean') {
    // Heart writes boolean choices as strings. A boolean control already carries both legal states.
  } else if (Array.isArray(parameter.choices) && parameter.choices.length) {
    schema.enum = parameter.choices.map((choice) => coerceAudioValue(parameter, choice))
  }
  if (parameter.minimum !== undefined) schema.minimum = parameter.minimum
  if (parameter.maximum !== undefined) schema.maximum = parameter.maximum
  if (parameter.type === 'object' && parameter.properties?.length) {
    const properties: Record<string, AudioSchema> = {}
    const required: string[] = []
    for (const child of parameter.properties) {
      if (!child?.name) continue
      properties[child.name] = audioSchemaFromParameter(child)
      if (child.required === true) required.push(child.name)
    }
    schema.properties = properties
    if (required.length) schema.required = required
  }
  // Heart's array item descriptors are placeholders (usually type=string), not the real wire shape.
  // Keep raw arrays opaque so the user can enter the documented JSON and it is passed through as-is.
  return schema
}

type RulePath = 'options.' | 'materials.'
const scopedRuleField = (field: string | undefined): string | undefined => {
  if (!field) return field
  if (field.startsWith('options.') || field.startsWith('materials.')) return field
  return (`options.${field}`)
}

function normalizeAudioRuleCondition(condition: ModelParameterCondition): ModelParameterCondition {
  return {
    ...condition,
    ...(condition.field ? { field: scopedRuleField(condition.field) } : {}),
    ...(condition.conditions ? { conditions: condition.conditions.map(normalizeAudioRuleCondition) } : {}),
  }
}

function normalizeAudioRules(rules?: ModelParameterRule[] | null): ModelParameterRule[] | undefined {
  if (!rules?.length) return undefined
  return rules.map((rule) => ({
    ...rule,
    conditions: (rule.conditions ?? []).map(normalizeAudioRuleCondition),
    actions: (rule.actions ?? []).map((action) => ({
      ...action,
      field: scopedRuleField(action.field) ?? action.field,
      ...(action.valueField ? { valueField: scopedRuleField(action.valueField) } : {}),
    })),
  }))
}

function rawAudioContract(model: UserModelListItem, capability: CanvasAudioCapability): AudioClientContract {
  const parameters = capability.parameterSchema?.length ? capability.parameterSchema : (model.parameterSchema ?? [])
  const properties: Record<string, AudioSchema> = {}
  const required: string[] = []
  const files: Record<string, AudioFileContract> = {}
  const managedFields: string[] = []
  for (const parameter of parameters) {
    if (!parameter?.name) continue
    const widget = String(parameter.widget ?? '').trim().toLowerCase()
    if (widget === 'hidden' || parameter.name === 'stream' || inlineAudioDataField(parameter.name)) {
      managedFields.push(parameter.name)
      continue
    }
    properties[parameter.name] = audioSchemaFromParameter(parameter)
    if (parameter.required === true) required.push(parameter.name)
    const mediaType = audioMediaType(parameter)
    if (mediaType) {
      files[parameter.name] = {
        mediaType,
        ...(parameter.formats?.length ? { formats: parameter.formats } : {}),
        ...(parameter.maxFileSizeMb != null ? { maxFileSizeMb: parameter.maxFileSizeMb } : {}),
      }
    }
  }
  return {
    schema: { type: 'object', properties, required },
    promptPath: audioPromptField(parameters),
    resultKind: 'audio',
    managedFields: [...new Set(managedFields)],
    files,
    sharedChoices: {},
    initialParameters: {},
    ...(normalizeAudioRules(capability.parameterRules?.length ? capability.parameterRules : model.parameterRules)
      ? { rules: normalizeAudioRules(capability.parameterRules?.length ? capability.parameterRules : model.parameterRules) }
      : {}),
    rawSchema: true,
  }
}

/** The legacy contract stays authoritative; imported raw schema models get an equivalent form contract. */
export function canvasAudioClientContract(
  model: UserModelListItem | undefined,
  capability: CanvasAudioCapability | undefined | null
): AudioClientContract | undefined {
  if (!model || !capability) return undefined
  if (capability.audio) return capability.audio
  const declared = capability.parameterSchema?.length || model.parameterSchema?.length
  if (!declared) return undefined
  return rawAudioContract(model, capability)
}
