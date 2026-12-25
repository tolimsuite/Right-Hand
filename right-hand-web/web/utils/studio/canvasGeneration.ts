import type { CanvasMediaType } from '@/types/canvas-api'
import type {
  UserGenerationKind,
  UserGenerationNodeReference,
  UserGenerationReference,
  UserGenerationReferenceRole,
  UserImageGenerationRequest,
  UserTextGenerationRequest,
  UserVideoGenerationRequest
} from '@/types/generation-api'
import type { StudioCanvasNode, StudioComposerRef } from '@/types/studio'
import type { UserModelListItem } from '@/types/business-api'
import { CanvasGenerationInputError, validateCanvasGenerationReferenceLimits } from './canvasModelInputValidation'
import { canvasVideoUsesFirstFrame, canvasVideoUsesLastFrame } from './canvasGenerationModels'
import { CANVAS_VIDEO_REFERENCE_LIMIT_REASON } from './canvasVideoLinkedNodes'
import { studioCanvasImageParameters, studioCanvasImagePrompt, studioCanvasVideoParameters } from './studioCanvasGenerationParameters'
import {
  booleanFromSchemaValues,
  canvasModelDeclaresParameters,
  canvasModelEffectiveParameterValues,
  numberFromSchemaValues,
  stringFromSchemaValues,
} from './modelParameterSchema'

export { validateCanvasGenerationReferenceLimits } from './canvasModelInputValidation'

export type CanvasGenerationMediaType = CanvasMediaType | 'DOCUMENT'

export interface CanvasGenerationReferenceCandidate {
  resourceId: string
  title: string
  mediaType: CanvasGenerationMediaType
  role?: UserGenerationReferenceRole
}

export function canvasGenerationReferenceRole(kind: UserGenerationKind, node: StudioCanvasNode, ref: StudioComposerRef, mediaType: string) {
  if (ref.inputRole === 'first_frame' || ref.inputRole === 'last_frame') {
    if (kind !== 'video' || mediaType !== 'IMAGE') throw new Error('首尾帧引用必须是视频生成使用的图片素材')
    return ref.inputRole === 'first_frame' ? 'FIRST_FRAME' : 'LAST_FRAME'
  }
  if (ref.inputRole) return 'REFERENCE'
  const options = node.data.generationOptions ?? {}
  return kind === 'video' && mediaType === 'IMAGE'
    ? ref.previewUrl && ref.previewUrl === options.startFrameUrl ? 'FIRST_FRAME'
      : options.endFrameEnabled && ref.previewUrl && ref.previewUrl === options.endFrameUrl ? 'LAST_FRAME' : 'REFERENCE'
    : 'REFERENCE'
}

export function ensureCanvasGenerationFirstFrame(references: UserGenerationReference[], candidates: CanvasGenerationReferenceCandidate[]) {
  if (references.some(ref => ref.role === 'FIRST_FRAME')) return
  const first = references.find(ref => ref.role !== 'LAST_FRAME'
    && candidates.some(candidate => candidate.resourceId === ref.resourceId && candidate.mediaType === 'IMAGE'))
  if (first) first.role = 'FIRST_FRAME'
  else if (references.some(ref => ref.role === 'LAST_FRAME')) throw new CanvasGenerationInputError('已指定尾帧，还需要指定首帧图片')
}

export function ensureCanvasGenerationLastFrame(references: UserGenerationReference[], candidates: CanvasGenerationReferenceCandidate[]) {
  if (references.some(ref => ref.role === 'LAST_FRAME')) return
  const images = references.filter(ref =>
    candidates.some(candidate => candidate.resourceId === ref.resourceId && candidate.mediaType === 'IMAGE'))
  if (images.length < 2) return
  const last = images.find(ref => ref.role !== 'FIRST_FRAME')
  if (last) last.role = 'LAST_FRAME'
}

export function prepareCanvasVideoGenerationReferences(
  capabilityCode: string,
  model: UserModelListItem | undefined,
  references: UserGenerationReference[],
  candidates: CanvasGenerationReferenceCandidate[]
) {
  const referenceIds = new Set(references.map(ref => ref.resourceId))
  const videoIds = new Set(candidates.filter(candidate => candidate.mediaType === 'VIDEO'
    && referenceIds.has(candidate.resourceId)).map(candidate => candidate.resourceId))
  if (videoIds.size > 1) throw new CanvasGenerationInputError(CANVAS_VIDEO_REFERENCE_LIMIT_REASON)
  if (!capabilityCode) throw new CanvasGenerationInputError('请添加所选模型需要的素材，或切换视频模型')
  if (canvasVideoUsesFirstFrame(capabilityCode)) ensureCanvasGenerationFirstFrame(references, candidates)
  if (canvasVideoUsesLastFrame(capabilityCode)) ensureCanvasGenerationLastFrame(references, candidates)
  validateCanvasGenerationReferenceLimits(model, capabilityCode, references, candidates)
}

export function buildCanvasTextNodeReferences(input: {
  prompt: string
  candidates: Array<{ objectId: string; expectedVersion: number; title: string }>
  usedMentions?: string[]
}): { prompt: string; nodeReferences: UserGenerationNodeReference[] } {
  const usedIds = new Set<string>()
  const usedMentions = new Set(input.usedMentions ?? [])
  const aliases = new Map<string, string>()
  const nodeReferences: UserGenerationNodeReference[] = []
  for (const candidate of input.candidates) {
    if (usedIds.has(candidate.objectId)) continue
    usedIds.add(candidate.objectId)
    const mention = uniqueMention(candidate.title, nodeReferences.length + 1, usedMentions)
    nodeReferences.push({ objectId: candidate.objectId, expectedVersion: candidate.expectedVersion, mention })
    if (!aliases.has(candidate.title)) aliases.set(candidate.title, mention)
    if (nodeReferences.length >= 20) break
  }
  let prompt = input.prompt
  for (const [title, mention] of [...aliases.entries()].sort(([a], [b]) => b.length - a.length)) {
    if (title && title !== mention) prompt = prompt.split(`@${title}`).join(`@${mention}`)
  }
  return { prompt, nodeReferences }
}

export function normalizeCanvasGenerationMention(value: string, fallbackIndex = 1): string {
  const normalized = value.normalize('NFKC')
    .replace(/[^\p{L}\p{N}_-]+/gu, '_')
    .replace(/^[_-]+|[_-]+$/g, '')
  return normalized.slice(0, 32) || `素材${fallbackIndex}`
}

function uniqueMention(value: string, index: number, used: Set<string>): string {
  const base = normalizeCanvasGenerationMention(value, index)
  let mention = base
  let suffix = 2
  while (used.has(mention)) {
    const tail = `_${suffix}`
    mention = `${base.slice(0, Math.max(1, 32 - tail.length))}${tail}`
    suffix += 1
  }
  used.add(mention)
  return mention
}

// The request protocol limits accepted media independently of the selected model.
export function assertCanvasReferenceTransport(kind: UserGenerationKind, mediaType: string, title: string) {
  if (kind === 'image' && mediaType !== 'IMAGE') {
    throw new CanvasGenerationInputError(`图片节点无法提交「${title}」作为参考图，请选择图片素材。`)
  }
  if (kind === 'video' && !['IMAGE', 'VIDEO', 'AUDIO'].includes(mediaType)) {
    throw new CanvasGenerationInputError(`视频节点无法提交参考素材「${title}」，请选择图片、视频或音频素材。`)
  }
}

/**
 * 将 Composer 的展示标题转换为服务端允许的显式别名，并按资源编号去重。
 * 工作区 NODE 最多持久化 20 个 resourceIds，因此提交也只消费同一组可恢复资源。
 */
export function buildCanvasGenerationReferences(input: {
  kind: UserGenerationKind
  prompt: string
  candidates: CanvasGenerationReferenceCandidate[]
}): { prompt: string; references: UserGenerationReference[] } {
  const usedIds = new Set<string>()
  const usedMentions = new Set<string>()
  const titleAliases = new Map<string, string>()
  const references: UserGenerationReference[] = []

  for (const candidate of input.candidates) {
    const resourceId = String(candidate.resourceId || '').trim()
    if (!/^\d+$/.test(resourceId) || resourceId === '0' || usedIds.has(resourceId)) continue
    assertCanvasReferenceTransport(input.kind, candidate.mediaType, candidate.title)
    if (references.length === 20) throw new CanvasGenerationInputError('本画布节点一次最多可保存 20 个不同的素材引用，请移除多余素材。')
    usedIds.add(resourceId)
    const mention = uniqueMention(candidate.title, references.length + 1, usedMentions)
    if (!titleAliases.has(candidate.title)) titleAliases.set(candidate.title, mention)
    const requestedRole = candidate.role ?? 'REFERENCE'
    const role = input.kind === 'video' && candidate.mediaType === 'IMAGE'
      ? requestedRole
      : 'REFERENCE'
    references.push({ resourceId, mention, role })
  }

  let prompt = input.prompt
  const aliases = [...titleAliases.entries()].sort(([left], [right]) => right.length - left.length)
  for (const [title, mention] of aliases) {
    if (!title || title === mention) continue
    prompt = prompt.split(`@${title}`).join(`@${mention}`)
  }
  return { prompt, references }
}

function compactParameters(entries: Array<[string, unknown]>): Record<string, unknown> | undefined {
  const value = Object.fromEntries(entries.filter(([, item]) => item !== undefined && item !== null && item !== ''))
  return Object.keys(value).length ? value : undefined
}

export function buildCanvasGenerationRequest(input: {
  kind: UserGenerationKind
  projectId: string
  workspaceId: string
  clientRequestId: string
  canvasNode?: UserTextGenerationRequest['canvasNode']
  prompt: string
  node: StudioCanvasNode
  model?: UserModelListItem | null
  references: UserGenerationReference[]
  nodeReferences?: UserGenerationNodeReference[]
  capabilityCode?: string
  session?: UserTextGenerationRequest['session']
}): UserTextGenerationRequest | UserImageGenerationRequest | UserVideoGenerationRequest {
  const common = {
    modelName: input.node.data.model || undefined,
    capabilityCode: input.capabilityCode,
    projectId: input.projectId,
    workspaceId: input.workspaceId,
    clientRequestId: input.clientRequestId,
    canvasNode: input.canvasNode
  }
  if (input.kind === 'text') {
    const schema = input.model && canvasModelDeclaresParameters(input.model)
      ? canvasModelEffectiveParameterValues(input.model, input.node.data.generationOptions?.modelParameters) : {}
    const reasoningEnabled = booleanFromSchemaValues(schema, ['reasoningEnabled'])
    const includeReasoning = booleanFromSchemaValues(schema, ['includeReasoning'])
    const reasoningLevel = stringFromSchemaValues(schema, ['reasoningLevel'])
    const reasoningBudgetTokens = numberFromSchemaValues(schema, ['reasoningBudgetTokens'])
    const language = Object.fromEntries(['sourceLanguage', 'targetLanguage'].flatMap(name => {
      const value = stringFromSchemaValues(schema, [name])
      return value === undefined ? [] : [[name, value]]
    }))
    return {
      ...common,
      prompt: input.prompt,
      ...(input.node.data.imageDescribe ? { funcCode: 'canvas.text.image_describe' } : { session: input.session }),
      references: input.references.length ? input.references : undefined,
      nodeReferences: !input.node.data.imageDescribe && input.nodeReferences?.length ? input.nodeReferences : undefined,
      resultFormat: 'TEXT',
      reasoningEnabled: reasoningEnabled ?? false,
      includeReasoning: includeReasoning ?? false,
      ...(reasoningLevel !== undefined ? { reasoningLevel } : {}),
      ...(reasoningBudgetTokens !== undefined ? { reasoningBudgetTokens } : {}),
      ...(Object.keys(language).length ? { parameters: language } : {}),
    }
  }
  if (input.kind === 'image') {
    const settings = studioCanvasImageParameters(input.node, input.model)
    const parameters = compactParameters([
      ['aspectRatio', settings.aspectRatio],
      ['styleId', settings.styleId],
      ...Object.entries(settings.schemaParameters ?? {}),
      ...settings.outputParameters
    ])
    return {
      ...common,
      prompt: studioCanvasImagePrompt(input.node, input.prompt),
      nodeReferences: input.nodeReferences?.length ? input.nodeReferences : undefined,
      negativePrompt: settings.negativePrompt || input.node.data.negativePrompt || undefined,
      ...(settings.size ? { size: settings.size } : {}),
      expectedImageCount: settings.expectedImageCount,
      references: input.references.length ? input.references : undefined,
      ...(parameters ? { parameters } : {})
    }
  }
  if (input.kind === 'audio') return { ...common, prompt: input.prompt }
  const settings = studioCanvasVideoParameters(input.node, input.prompt, input.model)
  return {
    ...common,
    ...settings,
    nodeReferences: input.nodeReferences?.length ? input.nodeReferences : undefined,
    references: input.references.length ? input.references : undefined,
  }
}

const GENERIC_CANVAS_TASK_MESSAGES = new Set([
  '生成失败', '任务执行异常', '本次生成未完成', '本次生成未完成，稍后重试', '生成未完成，请检查参数后重试',
])

/** 上游这类错误重试不会自愈，给用户明确、可操作的原因，避免只看到“稍后重试”。 */
const CANVAS_TASK_ERROR_MESSAGES: Record<string, string> = {
  MERCHANT_QUOTA_EXHAUSTED: '上游模型账户额度不足或已欠费，请联系管理员处理后重试',
  PROVIDER_FREE_TIER_EXHAUSTED: '上游模型的免费额度已用完，请联系管理员处理后重试',
  PROVIDER_BALANCE_INSUFFICIENT: '上游模型账户余额不足，请联系管理员处理后重试',
  PROVIDER_QUOTA_EXHAUSTED: '上游模型额度不足，请稍后重试或联系管理员',
  UPSTREAM_AUTH_INVALID: '模型服务凭证无效，请联系管理员处理',
  UPSTREAM_SERVICE_NOT_OPEN: '当前模型服务未开通，请联系管理员处理',
  MODEL_ACCOUNT_UNAVAILABLE: '当前模型服务暂不可用，请稍后重试或联系管理员',
  UPSTREAM_MODEL_ACCESS_DENIED: '当前账号未获该模型授权，请更换模型',
  UPSTREAM_MODEL_UNAVAILABLE: '当前模型暂无可用渠道，请更换模型或稍后重试',
  PROVIDER_BUSY: '当前模型较繁忙，请稍后重试',
  UPSTREAM_RATE_LIMITED: '当前模型请求较多，请稍后重试',
  UPSTREAM_TIMEOUT: '模型响应超时，请重新生成',
  UPSTREAM_SERVER_ERROR: '模型服务访问异常，请稍后重试',
  UPSTREAM_NETWORK_ERROR: '模型服务访问异常，请稍后重试',
  UPSTREAM_BAD_REQUEST: '模型参数不匹配，请调整参数或更换模型后重试',
}
const CANVAS_TASK_ERROR_ALWAYS_PREFERRED = new Set([
  'MERCHANT_QUOTA_EXHAUSTED', 'PROVIDER_FREE_TIER_EXHAUSTED', 'PROVIDER_BALANCE_INSUFFICIENT', 'PROVIDER_QUOTA_EXHAUSTED',
  'UPSTREAM_AUTH_INVALID', 'UPSTREAM_SERVICE_NOT_OPEN', 'MODEL_ACCOUNT_UNAVAILABLE', 'UPSTREAM_MODEL_ACCESS_DENIED', 'UPSTREAM_MODEL_UNAVAILABLE',
])

export function canvasGenerationTaskMessage(task: {
  userMessage?: string | null
  errorMessage?: string | null
  errorCode?: string | null
}, fallback = '生成失败'): string {
  const provided = String(task.userMessage || task.errorMessage || '').trim()
  const code = String(task.errorCode || '').trim().toUpperCase()
  const mapped = CANVAS_TASK_ERROR_MESSAGES[code]
  if (mapped && (CANVAS_TASK_ERROR_ALWAYS_PREFERRED.has(code) || !provided || GENERIC_CANVAS_TASK_MESSAGES.has(provided))) return mapped
  return provided || mapped || fallback
}
