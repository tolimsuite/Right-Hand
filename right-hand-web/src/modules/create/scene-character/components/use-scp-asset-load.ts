'use client'

import type { UserAssetRpsRow } from '~/types/business-api'
import { resolveProjectIdFromRouteAndStore } from '~/utils/story-script-save-context'
import type { Mirrored } from './mirrored'
import { createScpAssetTabLoader } from './scp-asset-tab-loader'
import {
assetHasPersistedForm,
} from './scp-row-utils'
import type { CharacterFormItem,PropFormItem,ScpCtx,TabKey } from './types'
import {
  settingEditorStateFromRpsRow,
  type RpsSettingEditorState
} from './scp-setting-prompt-utils'

export interface ScpAssetLoadApi {
  resolveCurrentProjectId: () => number | null
  collectPersistedManualIndices: (kind: 'scene' | 'character' | 'prop', listLength: number) => Set<number>
  clearPersonalAssetPayload: () => void
  setTabAssetLoading: (tab: TabKey, loading: boolean) => void
  reconcilePendingExtractForTabFromRps: (tab: TabKey, sortedRps: UserAssetRpsRow[]) => void
  applyRpsSettingsToLocalMaps: (
    variant: TabKey,
    names: string[],
    sortedRps: UserAssetRpsRow[],
    mapRef: Mirrored<Record<string, RpsSettingEditorState>>
  ) => void
  loadPersonalAssetsForTab: (
    tab: TabKey,
    options?: { allowWhenExtracting?: boolean; background?: boolean }
  ) => Promise<boolean>
  ensureCharacterFormsPlaceholderForList: () => void
  ensurePropFormsPlaceholderForList: () => void
  ensureFormsPlaceholdersForActiveTab: () => void
  ensureCharacterPropFormsAndMigrateMainImages: () => void
}

export function useScpAssetLoad(ctx: ScpCtx): ScpAssetLoadApi {
  function resolveCurrentProjectId(): number | null {
    return resolveProjectIdFromRouteAndStore(ctx.store(), ctx.route())
  }

  function collectPersistedManualIndices(
    kind: 'scene' | 'character' | 'prop',
    listLength: number
  ): Set<number> {
    const localSet =
      kind === 'scene'
        ? ctx.manualScenes.get()
        : kind === 'character'
          ? ctx.manualCharacters.get()
          : ctx.manualProps.get()
    const fromStore =
      kind === 'scene'
        ? ctx.store().manualScenes
        : kind === 'character'
          ? ctx.store().manualCharacters
          : ctx.store().manualProps
    const merged = new Set<number>()
    localSet.forEach((i) => {
      if (i >= 0 && i < listLength) merged.add(i)
    })
    ;(fromStore || []).forEach((i) => {
      if (i >= 0 && i < listLength) merged.add(i)
    })
    return merged
  }

  function clearPersonalAssetPayload() {
    ctx.manualScenes.set(new Set())
    ctx.manualCharacters.set(new Set())
    ctx.manualProps.set(new Set())
    ctx.patchStore({
      manualScenes: [],
      manualCharacters: [],
      manualProps: [],
      manualSceneAssetIds: []
    })
    ctx.sceneImages.set({})
    ctx.characterImages.set({})
    ctx.propImages.set({})
    ctx.sceneAssetIds.set({})
    ctx.characterAssetIds.set({})
    ctx.propAssetIds.set({})
    ctx.sceneFormIdsByIndex.set({})
    ctx.characterFormIdsByIndex.set({})
    ctx.propFormIdsByIndex.set({})
    ctx.characterForms.set({})
    ctx.propForms.set({})
    ctx.sceneGenerationStatus.set({})
    ctx.characterFormGenerationStatus.set({})
    ctx.propFormGenerationStatus.set({})
    ctx.store().clearPendingExtractFormAssets()
    ctx.update({ scenes: [], characters: [], props: [] })
  }

  function setTabAssetLoading(tab: TabKey, loading: boolean) {
    ctx.tabAssetLoading.set({ ...ctx.tabAssetLoading.get(), [tab]: loading })
  }

  function reconcilePendingExtractForTabFromRps(tab: TabKey, sortedRps: UserAssetRpsRow[]) {
    const need = new Map<number, string>()
    for (const raw of sortedRps) {
      const id = Number(raw.id)
      if (!Number.isFinite(id) || id <= 0) continue
      if (assetHasPersistedForm(raw)) continue
      need.set(id, String(raw.assetName || '').trim() || '未命名')
    }
    const otherTabs = ctx.store().pendingExtractFormAssets.filter((x) => x.assetType !== tab)
    const prevThisTab = ctx.store().pendingExtractFormAssets.filter((x) => x.assetType === tab)
    const nextThisTab: Array<{ assetId: number; assetType: TabKey; title: string }> = []
    for (const [assetId, serverTitle] of need) {
      const prev = prevThisTab.find((x) => x.assetId === assetId)
      nextThisTab.push({
        assetId,
        assetType: tab,
        title: (prev?.title && prev.title.trim()) || serverTitle
      })
    }
    ctx.store().setPendingExtractFormAssets([...otherTabs, ...nextThisTab])
  }

  function applyRpsSettingsToLocalMaps(
    variant: TabKey,
    names: string[],
    sortedRps: UserAssetRpsRow[],
    mapRef: Mirrored<Record<string, RpsSettingEditorState>>
  ) {
    const next = { ...mapRef.get() }
    names.forEach((name, i) => {
      const raw = sortedRps[i]
      if (!raw) return
      next[name] = settingEditorStateFromRpsRow(raw, variant)
    })
    mapRef.set(next)
  }

  const { loadPersonalAssetsForTab } = createScpAssetTabLoader(ctx, {
    applyRpsSettingsToLocalMaps,
    collectPersistedManualIndices,
    reconcilePendingExtractForTabFromRps,
    setTabAssetLoading
  })

  function ensureCharacterFormsPlaceholderForList() {
    const n = ctx.localValue.get().characters.length
    if (n === 0) return
    const cur = ctx.characterForms.get()
    let changed = false
    const next: Record<number, CharacterFormItem[]> = { ...cur }
    const blankForm = (): CharacterFormItem => ({
      name: '形态1: 未命名',
      voiceover: undefined,
      voiceoverId: undefined,
      voiceoverAvatarUrl: undefined,
      voiceoverPreviewUrl: undefined,
      canAutoGenerateImage: false,
      createSource: 'manual'
    })
    for (let i = 0; i < n; i++) {
      if (!next[i]?.length) {
        next[i] = [blankForm()]
        changed = true
      }
    }
    if (changed) ctx.characterForms.set(next)
  }

  function ensurePropFormsPlaceholderForList() {
    const n = ctx.localValue.get().props.length
    if (n === 0) return
    const cur = ctx.propForms.get()
    let changed = false
    const next: Record<number, PropFormItem[]> = { ...cur }
    for (let i = 0; i < n; i++) {
      if (!next[i]?.length) {
        next[i] = [{ name: '形态1: 未命名', canAutoGenerateImage: false, createSource: 'manual' }]
        changed = true
      }
    }
    if (changed) ctx.propForms.set(next)
  }

  function ensureFormsPlaceholdersForActiveTab() {
    const tab = ctx.activeTab.get()
    if (tab === 'character') ensureCharacterFormsPlaceholderForList()
    else if (tab === 'prop') ensurePropFormsPlaceholderForList()
  }

  function ensureCharacterPropFormsAndMigrateMainImages() {
    const nc = ctx.localValue.get().characters.length
    const nextCharFormImgs = { ...ctx.characterFormImages.get() }
    let changed = false
    for (let i = 0; i < nc; i++) {
      const formIds = ctx.characterFormIdsByIndex.get()[i] ?? []
      if (formIds.length === 0) continue
      const key = `${i}-0`
      const main = ctx.characterImages.get()[i]
      const formImgs = ctx.characterFormImages.get()[key]
      if (main?.length && (!formImgs || formImgs.length === 0)) {
        nextCharFormImgs[key] = main.map((x: any) => ({ ...x }))
        changed = true
      }
    }
    const np = ctx.localValue.get().props.length
    const nextPropFormImgs = { ...ctx.propFormImages.get() }
    for (let i = 0; i < np; i++) {
      const formIds = ctx.propFormIdsByIndex.get()[i] ?? []
      if (formIds.length === 0) continue
      const key = `${i}-0`
      const main = ctx.propImages.get()[i]
      const formImgs = ctx.propFormImages.get()[key]
      if (main?.length && (!formImgs || formImgs.length === 0)) {
        nextPropFormImgs[key] = main.map((x: any) => ({ ...x }))
        changed = true
      }
    }
    if (!changed) return
    ctx.characterFormImages.set(nextCharFormImgs)
    ctx.propFormImages.set(nextPropFormImgs)
  }

  return {
    resolveCurrentProjectId,
    collectPersistedManualIndices,
    clearPersonalAssetPayload,
    setTabAssetLoading,
    reconcilePendingExtractForTabFromRps,
    applyRpsSettingsToLocalMaps,
    loadPersonalAssetsForTab,
    ensureCharacterFormsPlaceholderForList,
    ensurePropFormsPlaceholderForList,
    ensureFormsPlaceholdersForActiveTab,
    ensureCharacterPropFormsAndMigrateMainImages
  }
}
