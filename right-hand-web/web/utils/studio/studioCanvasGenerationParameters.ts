import type { UserModelListItem } from '@/types/business-api'
import type { StudioCanvasNode } from '@/types/studio'
import type { ModelParameter } from '@/types/modelParameters'
import { parseModelCapability, resolveCapabilityRecord, resolveFixedImageSizeSelection } from '@/utils/modelCapability'
import { studioCameraMarkParameters, studioPromptForModel } from './studioCameraMark'
import {
  booleanFromSchemaValues,
  canvasModelDeclaresParameters,
  canvasModelEffectiveParameterValues,
  numberFromSchemaValues,
  stringFromSchemaValues,
} from './modelParameterSchema'
import { studioParameterRuleContext } from './studioParameterRuleContext'

function optionalText(value: string | undefined): string | undefined {
  return value?.trim() || undefined
}

export function studioImageOutputOptions(model?: UserModelListItem | null): ModelParameter[] {
  return (model?.parameterSchema?.find((parameter) => parameter.name === 'options')?.properties ?? [])
    .filter((parameter) => ['background', 'output_format', 'watermark'].includes(parameter.name))
}

/** 固定像素模型的历史选择在报价与提交时使用同一对比例和尺寸。 */
export function studioCanvasImageParameters(node: StudioCanvasNode, model?: UserModelListItem | null) {
  const options = node.data.generationOptions ?? {}
  if (canvasModelDeclaresParameters(model)) {
    const schema = canvasModelEffectiveParameterValues(model, (options as { modelParameters?: Record<string, unknown> }).modelParameters, studioParameterRuleContext(node.data))
    // Heart reads the raw capability field names. Only `size` is a transport field, and
    // `aspect_ratio` is the one existing parameter alias normalized to `aspectRatio`.
    const size = stringFromSchemaValues(schema, ['size'])
    const aspectRatio = stringFromSchemaValues(schema, ['aspect_ratio', 'aspectRatio', 'ratio'])
    const schemaCount = numberFromSchemaValues(schema, ['n', 'expectedImageCount'])
    const parameters: Record<string, unknown> = {}
    for (const [name, value] of Object.entries(schema)) {
      // Transport-level fields/aliases are emitted once below; never duplicate them under a second name.
      if (['size', 'aspect_ratio', 'aspectRatio', 'ratio', 'negative_prompt', 'negativePrompt', 'expectedImageCount'].includes(name) || value === undefined) continue
      parameters[name] = value
    }
    if ('n' in schema && schemaCount !== undefined) parameters.n = schemaCount
    const outputParameters: Array<[string, string | boolean | undefined]> = []
    return {
      size,
      expectedImageCount: schemaCount ?? 1,
      aspectRatio,
      negativePrompt: stringFromSchemaValues(schema, ['negative_prompt', 'negativePrompt']),
      styleId: optionalText(options.styleId),
      outputParameters,
      schemaParameters: parameters,
    }
  }
  const supportsSizePreset = model?.supportsSizePreset ?? resolveCapabilityRecord(model).supportsSizePreset
  const selectedQuality = optionalText(options.quality)
  const fixed = model && supportsSizePreset !== false
    && (!selectedQuality || /^(?:auto|\d+[kp]|\d+\s*[x×*]\s*\d+)$/i.test(selectedQuality))
    ? resolveFixedImageSizeSelection(parseModelCapability(model), options)
    : undefined
  const quality = fixed?.quality ?? selectedQuality
  const outputOptions = studioImageOutputOptions(model)
  const customSize = outputOptions.length && resolveCapabilityRecord(model).allowCustomWH
    ? optionalText(options.imageCustomSize) : undefined
  const size = customSize ?? (supportsSizePreset === false ? undefined
    : quality && /^\d+(?:\.\d+)?k$/i.test(quality) ? quality.toUpperCase() : quality)
  return {
    size,
    expectedImageCount: options.count ?? 1,
    aspectRatio: customSize ? undefined : fixed?.aspectRatio ?? optionalText(options.aspectRatio),
    negativePrompt: undefined,
    styleId: optionalText(options.styleId),
    outputParameters: outputOptions.map(({ name }): [string, string | boolean | undefined] => [name, options.imageParameters?.[name]]),
    schemaParameters: undefined,
  }
}

export function studioCanvasImagePrompt(node: StudioCanvasNode, prompt: string): string {
  const options = node.data.generationOptions
  const style = optionalText(options?.stylePrompt)
  if ((options?.styleId || options?.styleName) && !style) {
    throw new Error('请重新选择风格，补齐后台中文提示词')
  }
  const text = studioPromptForModel(prompt)
  return style ? [text, `风格：${style}`].filter(Boolean).join('\n') : text
}

function declaresVideoOption(parameters: ModelParameter[] | null | undefined, name: string): boolean {
  return Boolean(parameters?.some(parameter => parameter.name === name
    || ((parameter.name === 'options' || parameter.name === 'parameters')
      && parameter.properties?.some(option => option.name === name))))
}

/** 运镜标记保留在创作正文；仅为明确声明对应字段的模型附加结构参数。 */
export function studioCanvasVideoParameters(node: StudioCanvasNode, prompt: string, model?: UserModelListItem | null) {
  const options = node.data.generationOptions ?? {}
  if (canvasModelDeclaresParameters(model)) {
    const schema = canvasModelEffectiveParameterValues(model, (options as { modelParameters?: Record<string, unknown> }).modelParameters, studioParameterRuleContext(node.data))
    const duration = numberFromSchemaValues(schema, ['duration'])
    const audio = booleanFromSchemaValues(schema, ['audio', 'generate_audio', 'generate_audio_switch'])
    const bgm = booleanFromSchemaValues(schema, ['bgm'])
    const managed = new Set(['prompt', 'text', 'duration', 'durationSeconds', 'aspectRatio', 'aspect_ratio', 'ratio', 'audio', 'generate_audio', 'generate_audio_switch', 'bgm', 'audio_type', 'audioType', 'voice_id', 'voiceId'])
    const parameters: Record<string, unknown> = {}
    for (const [name, value] of Object.entries(schema)) if (!managed.has(name) && value !== undefined) parameters[name] = value
    return {
      prompt: studioCanvasImagePrompt(node, prompt),
      durationSeconds: duration === undefined ? undefined : Math.trunc(duration),
      aspectRatio: stringFromSchemaValues(schema, ['aspect_ratio', 'aspectRatio', 'ratio']),
      audio,
      bgm,
      audioType: stringFromSchemaValues(schema, ['audio_type', 'audioType']),
      voiceId: stringFromSchemaValues(schema, ['voice_id', 'voiceId']),
      parameters: Object.keys(parameters).length ? parameters : undefined,
    }
  }
  const camera = studioCameraMarkParameters(prompt)
  const parameters = Object.fromEntries(Object.entries({
    resolution: optionalText(options.quality),
    motion: !model || declaresVideoOption(model.parameterSchema, 'motion')
      ? camera.motion || optionalText(options.motion) : undefined,
    shootingTechnique: !model || declaresVideoOption(model.parameterSchema, 'shootingTechnique')
      ? camera.shootingTechnique || optionalText(options.shootingTechnique) : undefined
  }).filter(([, value]) => value !== undefined))
  return {
    prompt: studioCanvasImagePrompt(node, prompt),
    // -1 等显式值原样交给当前能力的服务端校验；不可在报价时取整或静默删掉。
    durationSeconds: model?.supportsDuration === false ? undefined : options.duration,
    aspectRatio: optionalText(options.aspectRatio),
    ...(typeof options.audioEnabled === 'boolean' ? { audio: options.audioEnabled } : {}),
    parameters: Object.keys(parameters).length ? parameters : undefined
  }
}
