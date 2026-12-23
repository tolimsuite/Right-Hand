'use client'

import { useEffect } from 'react'
import type { UserModelListItem } from '@/types/business-api'
import type { StudioCanvasNode, StudioNodeData } from '@/types/studio'
import { useStudioUiStore } from '@/stores/studioUi'
import { pickStudioComposerDefaultModel } from '@/utils/studio/studioComposerDefaultModel'
import { studioExplicitModelSelection } from '@/utils/studio/studioExplicitModelSelection'
import { resolveCanvasComposerModelSelection, type CanvasComposerModelResolution } from '~/utils/studio/canvasComposerModelResolution'

const trim = (value: unknown) => String(value ?? '').trim()

/** Default selection is a read-only projection until a parameter edit or submission. */
export function useCanvasComposerModel(
  original: StudioCanvasNode,
  models: UserModelListItem[],
  options: { enabled: boolean; loading: boolean; preferredModelCode?: string; capability?: string; draftPatch?: Partial<StudioNodeData> }
) {
  const scopeKey = useStudioUiStore((state) => state.scopeKey)
  const loading = options.loading
  const enabled = options.enabled && !loading
  const currentCode = trim(original.data.model)
  const fallbackDefault = pickStudioComposerDefaultModel(models, [options.preferredModelCode])
  const resolution: CanvasComposerModelResolution = enabled && currentCode
    ? resolveCanvasComposerModelSelection({ node: original, models, preferredModelCode: options.preferredModelCode })
    : { defaultModel: fallbackDefault, invalid: false }
  const missing = !currentCode
  const model = enabled && missing ? resolution.defaultModel ?? fallbackDefault : undefined
  const defaultPatch: Partial<StudioNodeData> | undefined = options.draftPatch ?? (model
    ? original.data.kind === 'image' || original.data.kind === 'video'
      ? studioExplicitModelSelection(original.data.kind, model, original.data.generationOptions ?? {}, Boolean(options.capability), !options.capability)
      : { model: model.modelCode, modelName: model.modelName, modelCostCredits: model.costCredits, modelIsFree: model.isFree }
    : undefined)
  const displayPatch = resolution.displayPatch ?? defaultPatch
  const node = displayPatch ? { ...original, data: { ...original.data, ...displayPatch } } : original

  // Empty drafts (no produced asset, result or settled attempt) are normalized automatically:
  // legacy model codes become their canonical code, incompatible models fall back to the
  // compatible default and stale generationOptions/modelParameters are cleared.
  const normalizePatch = resolution.normalizePatch
  const normalizeKey = normalizePatch ? JSON.stringify(normalizePatch) : ''
  useEffect(() => {
    if (!enabled || !normalizePatch) return
    const store = useStudioUiStore.getState()
    if (store.scopeKey !== scopeKey) return
    const latest = store.nodes.find((item) => item.id === original.id)
    if (!latest) return
    // The user may have selected another model while the catalog was loading.
    if (trim(latest.data.model) !== currentCode) return
    const targetCode = trim(normalizePatch.model)
    const hasOldOptions = Boolean(latest.data.generationOptions && Object.keys(latest.data.generationOptions).length > 0)
    const clearsOptions = Object.prototype.hasOwnProperty.call(normalizePatch, 'generationOptions')
    if (trim(latest.data.model) === targetCode
      && (!clearsOptions || !hasOldOptions)
      && latest.data.modelName === normalizePatch.modelName
      && latest.data.modelCostCredits === normalizePatch.modelCostCredits
      && latest.data.modelIsFree === normalizePatch.modelIsFree) return
    store.updateNodeData(original.id, normalizePatch)
  }, [enabled, normalizeKey, original.id, currentCode, scopeKey])

  const commit = (changes: Partial<StudioNodeData> = {}) => {
    const store = useStudioUiStore.getState()
    const latest = store.nodes.find((item) => item.id === original.id)
    if (store.scopeKey !== scopeKey || !latest) throw new Error('画布或节点已变化，请重新确认')
    if (displayPatch && JSON.stringify([
      latest.data.model, latest.data.generationOptions, latest.data.mediaUrl, latest.data.composerRefs,
      latest.data.videoPurpose, latest.data.imageDescribe
    ]) !== JSON.stringify([
      original.data.model, original.data.generationOptions, original.data.mediaUrl, original.data.composerRefs,
      original.data.videoPurpose, original.data.imageDescribe
    ])) throw new Error('节点配置已变化，请重新确认模型和参数')
    if (displayPatch || Object.keys(changes).length) store.updateNodeData(original.id, { ...displayPatch, ...changes })
  }

  const restoreDefault = () => {
    const target = resolution.defaultModel ?? fallbackDefault
    if (!target) return
    commit({
      model: target.modelCode, modelName: target.modelName,
      modelCostCredits: target.costCredits, modelIsFree: target.isFree,
      generationOptions: undefined,
    })
  }

  return {
    node, commit,
    invalidReason: resolution.invalid ? resolution.invalidReason || '所选模型已不可用' : undefined,
    restoreDefault,
  }
}
