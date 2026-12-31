import type { UserModelListItem } from '@/types/business-api'
import type { StudioCanvasNode } from '@/types/studio'
import { resolveCapabilityRecord } from '@/utils/modelCapability'
import {
  canvasVideoCapabilityAvailability,
  canvasVideoNodeLinks,
  type CanvasVideoNodeLinks
} from '@/utils/studio/canvasVideoLinkedNodes'

export type CanvasVisualKind = 'image' | 'video'

const VIDEO_CAPABILITY_LABELS: Record<string, string> = {
  text_to_video: '文生视频',
  image_to_video: '图生视频',
  start_end_to_video: '首尾帧',
  reference_to_video: '全能参考',
  video_to_video: '视频生视频',
  multi_param: '多参数'
}

type AvailableCapability = NonNullable<UserModelListItem['availableCapabilities']>[number]
type CanvasVideoCapabilityOption = AvailableCapability & { requestCapabilityCode?: string; inferred?: boolean }

export interface CanvasVideoCapabilityChoice {
  code: string
  label: string
  maxReferenceImages?: number
  supportsReferenceAudio?: boolean
  referenceAudioRequiresVisualInput?: boolean
  /** RightHand 按真实模型能力 code 解析报价/提交；`code` 只是 Canvas 归一化后的模式名。 */
  requestCapabilityCode?: string
  /** Canvas inferred this presentation mode from first-frame schema; it is not a declared Heart capability. */
  inferred?: boolean
}

export function canvasGenerationCapability(kind: CanvasVisualKind, hasImageReference: boolean): string {
  if (kind === 'image') return hasImageReference ? 'image_to_image' : 'text_to_image'
  return hasImageReference ? 'image_to_video' : 'text_to_video'
}

/** 普通视频节点可选的生成方式。工具能力（编辑、延长、高清）不进这道选择。 */
// Heart registry generateMode values are the capability semantics; the vendor API code
// (wand_*/.../*) is not the canvas capability. Map raw modes to the canvas contract.
const HEART_VIDEO_MODES: Record<string, string> = {
  text_to_video: 'text_to_video',
  image_to_video: 'image_to_video',
  first_last_frame_to_video: 'start_end_to_video',
  start_end_to_video: 'start_end_to_video',
  reference_to_video: 'reference_to_video',
  omni_video: 'reference_to_video',
  video_to_video: 'video_to_video',
}

export function canvasVideoCapabilityCode(code?: string | null, generateMode?: string | null, label?: string | null): string {
  const mode = String(generateMode || '').trim().toLowerCase()
  if (HEART_VIDEO_MODES[mode]) return HEART_VIDEO_MODES[mode]
  const value = String(code || generateMode || '').trim()
  const text = String(label || '').trim()
  if (VIDEO_CAPABILITY_LABELS[value] && value !== 'multi_param') return value
  if (/全能参考|参考生视频/.test(text) || /reference_to_video|omni_reference|multimodal_reference/.test(value)) return value || 'reference_to_video'
  if (/多参数|多参/.test(text)) return value || 'multi_param'
  if (/首尾帧/.test(text)) return value || 'start_end_to_video'
  if (/图生/.test(text)) return value || 'image_to_video'
  if (/文生/.test(text)) return value || 'text_to_video'
  if (/视频生视频/.test(text)) return value || 'video_to_video'
  return ''
}

export function canvasVideoCapabilityLabel(code: string, label?: string | null): string {
  if (VIDEO_CAPABILITY_LABELS[code]) return VIDEO_CAPABILITY_LABELS[code]
  const provided = label?.trim()
  return provided || code
}

const VIDEO_IMAGE_CONSUMING_MODES = new Set(['image_to_video', 'start_end_to_video', 'reference_to_video'])
const VIDEO_FIRST_FRAME_FIELDS = new Set([
  'first_frame', 'first_frame_image', 'first_frame_img', 'firstFrame', 'firstFrameImage', 'start_frame', 'startFrame'
])

export function canvasVideoSchemaDeclaresFirstFrame(model?: UserModelListItem | null): boolean {
  const schema = Array.isArray(model?.parameterSchema) ? model.parameterSchema : []
  return schema.some(parameter => VIDEO_FIRST_FRAME_FIELDS.has(parameter.name))
}

/**
 * Some models expose a single generic video capability (generateMode=text_to_video) while their
 * schema and presentation declare first-frame image input (for example HappyWan / Wan 3.0).
 * The provider capability code stays the same; Canvas only fills the missing image_to_video choice
 * so attached image references resolve and quote with the real capability code.
 */
export function canvasVideoInfersImageToVideo(model?: UserModelListItem | null): boolean {
  if (!model || model.modelType !== 'video') return false
  const media = model as UserModelListItem & { supportsImageInput?: boolean | null; supportsFirstFrame?: boolean | null }
  if (media.supportsImageInput === false) return false
  if (!canvasVideoSchemaDeclaresFirstFrame(model) && media.supportsFirstFrame !== true) return false
  const declared = (model.availableCapabilities ?? []).map(option => canvasVideoCapabilityCode(option.code, option.generateMode, option.label))
  const own = canvasVideoCapabilityCode(model.capabilityCode, model.generateMode)
  if (own) declared.push(own)
  return !declared.some(code => VIDEO_IMAGE_CONSUMING_MODES.has(code))
}

function inferredVideoImageRequestCode(model: UserModelListItem, choices: CanvasVideoCapabilityChoice[]): string {
  const textChoice = choices.find(choice => choice.code === 'text_to_video')
  return textChoice?.requestCapabilityCode || choices[0]?.requestCapabilityCode || model.capabilityCode || model.generateMode || 'text_to_video'
}

export function canvasVideoUsesFirstFrame(capability: string): boolean {
  return capability === 'image_to_video' || capability === 'start_end_to_video'
}

export function canvasVideoUsesLastFrame(capability: string): boolean {
  return capability === 'start_end_to_video'
}

export function canvasVideoCapabilityChoices(model?: UserModelListItem | null): CanvasVideoCapabilityChoice[] {
  const seen = new Map<string, CanvasVideoCapabilityChoice>()
  const capability = resolveCapabilityRecord(model)
  const sceneRules = capability.sceneRules as Record<string, Record<string, unknown>> | undefined
  const add = (code?: string | null, generateMode?: string | null, label?: string | null,
    presentation?: AvailableCapability['presentation'], requestCapabilityCode?: string | null, inferred = false) => {
    const resolved = canvasVideoCapabilityCode(code, generateMode, label)
    if (!resolved || seen.has(resolved)) return
    const maxImages = presentation?.maxReferenceImages
    const maxReferenceImages = typeof maxImages === 'number' && Number.isSafeInteger(maxImages) && maxImages > 0 ? maxImages : undefined
    const scene = (generateMode || resolved).replace(/_([a-z])/g, (_, letter: string) => letter.toUpperCase())
    const settings = { ...capability, ...sceneRules?.[scene], ...presentation }
    seen.set(resolved, {
      code: resolved,
      label: canvasVideoCapabilityLabel(resolved, label),
      maxReferenceImages,
      supportsReferenceAudio: settings.supportsReferenceAudio === true,
      referenceAudioRequiresVisualInput: settings.referenceAudioRequiresVisualInput === true,
      ...(requestCapabilityCode?.trim() ? { requestCapabilityCode: requestCapabilityCode.trim() } : {}),
      ...(inferred ? { inferred: true } : {})
    })
  }
  for (const option of model?.availableCapabilities ?? []) {
    const requestCode = (option as CanvasVideoCapabilityOption).requestCapabilityCode || option.code
    add(option.code, option.generateMode, option.label, option.presentation, requestCode, (option as CanvasVideoCapabilityOption).inferred === true)
  }
  add(model?.capabilityCode, model?.generateMode, undefined, undefined,
    model?.capabilityCode || model?.generateMode)
  if (model && canvasVideoInfersImageToVideo(model) && !seen.has('image_to_video')) {
    const capability = resolveCapabilityRecord(model)
    const maxImages = capability.maxReferenceImages
    const maxReferenceImages = typeof maxImages === 'number' && Number.isSafeInteger(maxImages) && maxImages > 0 ? maxImages : undefined
    const requestCapabilityCode = inferredVideoImageRequestCode(model, [...seen.values()])
    seen.set('image_to_video', {
      code: 'image_to_video',
      label: canvasVideoCapabilityLabel('image_to_video'),
      ...(maxReferenceImages === undefined ? {} : { maxReferenceImages }),
      supportsReferenceAudio: capability.supportsReferenceAudio === true,
      referenceAudioRequiresVisualInput: capability.referenceAudioRequiresVisualInput === true,
      requestCapabilityCode,
      inferred: true,
    })
  }
  return [...seen.values()]
}

/**
 * RightHand 的模型能力解析以能力定义 code 为准（找不到时再按 generateMode 匹配）。
 * Canvas 把 Heart 的 first_last_frame_to_video 等模式归一成界面使用的 start_end_to_video；
 * 规范化后的名字若恰好是唯一能力声明的 generateMode，后端仍能解析，否则必须带回该选项
 * 原本的模型能力 code。
 */
export function canvasVideoCapabilityRequestCode(
  model: UserModelListItem | null | undefined,
  capability: string
): string {
  if (!capability) return capability
  const selected = canvasVideoCapabilityChoices(model).find((choice) => choice.code === capability)
  const requestCode = selected?.requestCapabilityCode || capability
  if (requestCode === capability) return capability
  // An inferred Canvas mode (for example image_to_video over a generic video_generation capability)
  // always quotes/submits the real declared capability code.
  if (selected?.inferred) return requestCode
  const options = (model?.availableCapabilities ?? []).filter((option) => (option as CanvasVideoCapabilityOption).inferred !== true)
  const rawCodes = new Set(options.map((option) =>
    (option as CanvasVideoCapabilityOption).requestCapabilityCode || option.code))
  // Only fall back to the top-level code when no option list exists: modelForCapability()
  // rewrites that field to the Canvas alias, while the options keep the real code.
  if (!options.length && model?.capabilityCode) rawCodes.add(model.capabilityCode)
  if (rawCodes.has(capability)) return capability
  const generateModes = options.map((option) => option.generateMode).filter(Boolean)
  if (!generateModes.length && model?.generateMode) generateModes.push(model.generateMode)
  return generateModes.filter((mode) => mode === capability).length === 1 ? capability : requestCode
}

/**
 * 同一模型可能按能力拆成多行。普通视频节点要看到全部生成方式，不能只留下上游图片推断出的那一种。
 */
export function canvasOrdinaryVideoModels(models: UserModelListItem[]): UserModelListItem[] {
  const grouped = new Map<string, UserModelListItem>()
  const capabilities = new Map<string, Map<string, AvailableCapability>>()
  for (const model of models) {
    const bucket = capabilities.get(model.modelCode) ?? new Map<string, AvailableCapability>()
    for (const capability of model.availableCapabilities ?? []) {
      const code = canvasVideoCapabilityCode(capability.code, capability.generateMode, capability.label)
      if (code && !bucket.has(code)) {
        bucket.set(code, {
          ...capability,
          code,
          requestCapabilityCode: (capability as CanvasVideoCapabilityOption).requestCapabilityCode || capability.code
        } as CanvasVideoCapabilityOption)
      }
    }
    const own = canvasVideoCapabilityCode(model.capabilityCode, model.generateMode)
    if (own && !bucket.has(own)) {
      bucket.set(own, {
        code: own,
        generateMode: model.generateMode || own,
        parameterSchema: model.parameterSchema,
        parameterRules: model.parameterRules,
        billing: model.billing,
        requestCapabilityCode: model.capabilityCode || model.generateMode || own
      } as CanvasVideoCapabilityOption)
    }
    if (canvasVideoInfersImageToVideo(model) && !bucket.has('image_to_video')) {
      const declared = [...bucket.values()] as CanvasVideoCapabilityOption[]
      const base = declared.find(item => item.code === 'text_to_video') ?? declared[0]
      const capability = resolveCapabilityRecord(model)
      const maxImages = capability.maxReferenceImages
      const maxReferenceImages = typeof maxImages === 'number' && Number.isSafeInteger(maxImages) && maxImages > 0 ? maxImages : undefined
      bucket.set('image_to_video', {
        ...(base ?? {}),
        code: 'image_to_video',
        generateMode: 'image_to_video',
        label: canvasVideoCapabilityLabel('image_to_video'),
        ...(maxReferenceImages === undefined ? {} : { presentation: { ...(base?.presentation ?? {}), maxReferenceImages } }),
        requestCapabilityCode: base?.requestCapabilityCode || model.capabilityCode || model.generateMode || 'text_to_video',
        inferred: true
      } as CanvasVideoCapabilityOption)
    }
    capabilities.set(model.modelCode, bucket)
    if (!grouped.has(model.modelCode)) grouped.set(model.modelCode, model)
  }
  return [...grouped.values()].flatMap((model) => {
    const available = [...(capabilities.get(model.modelCode)?.values() ?? [])]
    return available.length ? [{ ...model, availableCapabilities: available }] : []
  })
}

function isOmniChoice(choice: CanvasVideoCapabilityChoice): boolean {
  return choice.code === 'reference_to_video'
    || /全能参考|参考生视频|reference_to_video|omni_reference|multimodal_reference/.test(`${choice.code} ${choice.label}`)
}

function isMultiChoice(choice: CanvasVideoCapabilityChoice): boolean {
  return choice.code === 'multi_param' || /多参数|多参/.test(`${choice.code} ${choice.label}`)
}

/**
 * 用户明确选过、且当前模型和已连接节点都允许的方式优先。
 * 否则在允许的方式里默认全能参考；没有全能参考时默认多参数。
 * 空节点没有任何图片/视频连接时，只剩下文生视频。
 * 模型未声明的能力不会被选中。
 */
export function resolveCanvasVideoCapability(input: {
  node: Pick<StudioCanvasNode, 'data'>
  model?: UserModelListItem | null
  links?: CanvasVideoNodeLinks
}): string {
  const links = input.links ?? canvasVideoNodeLinks(input.node.data.composerRefs ?? [])
  const choices = canvasVideoCapabilityChoices(input.model)
  const allowed = (choice: CanvasVideoCapabilityChoice) => canvasVideoCapabilityAvailability(choice, links).allowed
  const explicitCode = input.node.data.generationOptions?.videoCapability?.trim()
  const explicit = explicitCode
    ? choices.find((choice) => choice.code === explicitCode) ?? { code: explicitCode, label: canvasVideoCapabilityLabel(explicitCode) }
    : undefined
  const referenceForAudio = links.audioCount
    ? choices.find(choice => choice.supportsReferenceAudio && isOmniChoice(choice) && allowed(choice))
    : undefined
  if (referenceForAudio && explicit?.code === 'text_to_video') return referenceForAudio.code
  // A text-only mode never consumes attached visual/audio material. If the model does expose a
  // reference-aware mode, adding a reference must re-resolve the stored text selection.
  const hasAttachedMaterial = links.imageCount + links.videoCount + (links.audioCount ?? 0) > 0
  const explicitConsumesMaterials = explicit?.code !== 'text_to_video' || !hasAttachedMaterial
    || !choices.some(choice => choice.code !== 'text_to_video' && allowed(choice))
  if (explicit && allowed(explicit) && explicitConsumesMaterials && (!choices.length || choices.some((choice) => choice.code === explicit.code))) return explicit.code
  const available = choices.filter(allowed)
  const omni = available.find(isOmniChoice)
  if (omni) return omni.code
  const multi = available.find(isMultiChoice)
  if (multi) return multi.code
  const inferred = canvasGenerationCapability('video', links.imageCount > 0)
  const inferredChoice = available.find((choice) => choice.code === inferred)
    ?? (!choices.length && allowed({ code: inferred, label: canvasVideoCapabilityLabel(inferred) })
      ? { code: inferred, label: canvasVideoCapabilityLabel(inferred) }
      : undefined)
  if (inferredChoice) return inferredChoice.code
  const text = available.find((choice) => choice.code === 'text_to_video')
    ?? (!choices.length ? { code: 'text_to_video', label: canvasVideoCapabilityLabel('text_to_video') } : undefined)
  if (text && allowed(text)) return text.code
  return available[0]?.code ?? ''
}

export function compatibleCanvasGenerationModels(
  models: UserModelListItem[],
  kind: CanvasVisualKind,
  hasImageReference: boolean
): UserModelListItem[] {
  const capability = canvasGenerationCapability(kind, hasImageReference)
  return models.filter((model) =>
    modelSupportsCanvasCapability(model, kind, capability)
    && !(kind === 'image' && hasImageReference && model.capability?.maxReferenceImages === 0)
  )
}

/** Capability matching must inspect availableCapabilities, not only the model's top-level default. */
export function modelSupportsCanvasCapability(
  model: UserModelListItem | null | undefined,
  kind: CanvasVisualKind,
  capability: string
): boolean {
  if (!model || !capability) return false
  if (kind === 'video') {
    if (canvasVideoCapabilityChoices(model).some((choice) => choice.code === capability)) return true
    return false
  }
  if (model.generateMode === capability || model.capabilityCode === capability) return true
  return (model.availableCapabilities ?? []).some((choice) => choice.generateMode === capability || choice.code === capability)
}
