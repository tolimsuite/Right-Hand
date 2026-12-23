import type { UserModelListItem } from '~/types/business-api'
import type { StudioCanvasNode, StudioNodeData } from '~/types/studio'
import { findModelByReference } from '~/utils/modelReference'
import { pickStudioComposerDefaultModel } from './studioComposerDefaultModel'

const trim = (value: unknown) => String(value ?? '').trim()

/** A node can be auto-normalized only before it has a produced result or a charged/settled attempt. */
export function canvasNodeHasProducedContent(data: Partial<StudioNodeData>): boolean {
  const resources = Array.isArray(data.canvasResourceIds) ? data.canvasResourceIds.filter(Boolean) : []
  const status = String(data.status ?? '').toLowerCase()
  const recordId = Number((data as { recordId?: unknown; genRecordId?: unknown }).recordId ?? (data as { genRecordId?: unknown }).genRecordId)
  return Boolean(
    trim(data.mediaUrl)
    || resources.length
    || trim(data.canvasPrimaryResourceId)
    || trim(data.canvasCurrentTaskId)
    || trim(data.canvasCurrentResultId)
    || trim(data.canvasLatestTaskStatus)
    || data.canvasGenerationRetry
    || trim(data.errorMessage)
    || ['queued', 'generating', 'success', 'failed'].includes(status)
    || (Number.isFinite(recordId) && recordId > 0)
  )
}

export interface CanvasComposerModelResolution {
  matched?: UserModelListItem
  legacyMatched?: UserModelListItem
  defaultModel?: UserModelListItem
  /** Patch for rendering the resolved model immediately (not yet persisted for missing defaults). */
  displayPatch?: Partial<StudioNodeData>
  /** Patch that should be auto-saved for an empty draft (legacy code migration or default fallback). */
  normalizePatch?: Partial<StudioNodeData>
  invalid: boolean
  invalidReason?: string
}

function invalidReasonFor(node: StudioCanvasNode): string {
  const data = node.data
  if (data.kind === 'image') {
    const hasImageReference = Boolean(data.mediaUrl || data.composerRefs?.some((ref) => ref.mediaKind === 'image'))
    return hasImageReference
      ? '当前模型不支持带参考图编辑，请重新选择'
      : '当前模型不在可用模型列表中，请重新选择'
  }
  if (data.kind === 'video') return '当前模型不支持当前视频生成方式，请重新选择'
  return '所选模型已不可用'
}

/**
 * Resolve the current canvas node model against the compatible option list.
 * - legacy alias -> canonical model (same model, safe even with content)
 * - empty draft with an unavailable/legacy model -> compatible default, clear old options
 * - node with content/fee history -> never swap silently; return a specific reason + default for recovery
 */
export function resolveCanvasComposerModelSelection(input: {
  node: StudioCanvasNode
  models: UserModelListItem[]
  preferredModelCode?: string
}): CanvasComposerModelResolution {
  const data = input.node.data
  const current = trim(data.model)
  const defaultModel = pickStudioComposerDefaultModel(input.models, [input.preferredModelCode])
  if (!current) return { defaultModel, invalid: false }
  const direct = input.models.find((model) => trim(model.modelCode) === current)
  const legacy = direct ? undefined : findModelByReference(input.models, current)
  const matched = direct ?? legacy ?? undefined
  const isEmptyDraft = !canvasNodeHasProducedContent(data)
  if (matched) {
    if (legacy && legacy.modelCode !== current) {
      const patch: Partial<StudioNodeData> = {
        model: legacy.modelCode, modelName: legacy.modelName,
        modelCostCredits: legacy.costCredits, modelIsFree: legacy.isFree,
      }
      if (isEmptyDraft) patch.generationOptions = undefined
      return { matched: legacy, legacyMatched: legacy, defaultModel, displayPatch: patch, normalizePatch: patch, invalid: false }
    }
    return { matched: direct, defaultModel, invalid: false }
  }
  if (isEmptyDraft && defaultModel) {
    const patch: Partial<StudioNodeData> = {
      model: defaultModel.modelCode, modelName: defaultModel.modelName,
      modelCostCredits: defaultModel.costCredits, modelIsFree: defaultModel.isFree,
      generationOptions: undefined,
    }
    return { defaultModel, displayPatch: patch, normalizePatch: patch, invalid: false }
  }
  return { defaultModel, invalid: true, invalidReason: invalidReasonFor(input.node) }
}
