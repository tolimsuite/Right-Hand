'use client'

import { htmlPlainTextLength,isHtmlContentEmpty } from '~/utils/html-plain'
import { isStep3ListEditImageDisabledForSlot } from '~/utils/step3-edit-image-gate'
import { formAllowsAutoGenerateImage } from './scp-row-utils'
import { formatStep3TabTaskProgressText } from './scp-task-utils'
import type { ScpCtx,TabKey } from './types'

export function createScpDerivedViewOps(ctx: ScpCtx) {
  const isManualScene = (index: number) => ctx.manualScenes.get().has(index)
  const isManualCharacter = (index: number) => ctx.manualCharacters.get().has(index)
  const isManualProp = (index: number) => ctx.manualProps.get().has(index)

  function canAutoGenerateCharacterFormImage(characterIndex: number, formIndex: number): boolean {
    if (isManualCharacter(characterIndex)) return false
    return formAllowsAutoGenerateImage(ctx.characterForms.get()[characterIndex]?.[formIndex])
  }

  function canAutoGeneratePropFormImage(propIndex: number, formIndex: number): boolean {
    if (isManualProp(propIndex)) return false
    return formAllowsAutoGenerateImage(ctx.propForms.get()[propIndex]?.[formIndex])
  }

  function isCharacterFormEditImageDisabled(characterIndex: number, formIndex: number): boolean {
    const key = `${characterIndex}-${formIndex}`
    return isStep3ListEditImageDisabledForSlot({
      status: ctx.characterFormGenerationStatus.get()[key],
      formIdUnderActiveGen: ctx.characterSlotHasActiveFormImageGeneration(key)
    })
  }

  function isPropFormEditImageDisabled(propIndex: number, formIndex: number): boolean {
    const key = `${propIndex}-${formIndex}`
    return isStep3ListEditImageDisabledForSlot({
      status: ctx.propFormGenerationStatus.get()[key],
      formIdUnderActiveGen: ctx.propSlotHasActiveFormImageGeneration(key)
    })
  }

  function canAutoGenerateSceneImage(sceneIndex: number): boolean {
    return !isManualScene(sceneIndex)
  }

  function resolveSingleExtractTabLock(
    stages?: { scene: boolean; character: boolean; prop: boolean } | null
  ): TabKey | null {
    if (!stages) return null
    const active = (['scene', 'character', 'prop'] as const).filter((k) => stages[k])
    return active.length === 1 ? active[0]! : null
  }

  function shouldFollowExtractStageForActiveTab(): boolean {
    return ctx.singleExtractTabLock == null
  }

  const hasStory = () => htmlPlainTextLength(ctx.props().storyScriptContent ?? '') > 0

  const extractingStageLabel = () => {
    if (ctx.props().extractingStage === 'scene') return '场景'
    if (ctx.props().extractingStage === 'character') return '角色'
    return '道具'
  }

  const extractingLiveTitle = () => {
    const p = ctx.store().extractingTaskProgress
    const msg = String(p?.message || '').trim()
    const step = String(p?.stepTitle || '').trim()
    const live = msg || step
    return live || `正在为您提取${extractingStageLabel()}...`
  }

  const isExtracting = () => ctx.props().isExtracting
  const extractingProgressText = () => {
    const text = formatStep3TabTaskProgressText(ctx.step3TabTaskProgress.get()[ctx.activeTab.get()])
    if (text) return text
    const hasOngoingForTab = Object.values(ctx.step3TaskIdToTab.get()).includes(ctx.activeTab.get())
    return hasOngoingForTab ? '任务进行中…' : ''
  }
  const extractingStages = () =>
    ctx.props().extractingStages || {
      scene: false,
      character: false,
      prop: false
    }

  const emptyAssetTitle = () => {
    if (ctx.activeTab.get() === 'scene') return `场景（${ctx.localValue.get().scenes.length}）`
    if (ctx.activeTab.get() === 'character') return `角色（${ctx.localValue.get().characters.length}）`
    return `道具（${ctx.localValue.get().props.length}）`
  }

  const emptyAssetAddLabel = () => {
    if (ctx.activeTab.get() === 'scene') return '添加场景'
    if (ctx.activeTab.get() === 'character') return '添加角色'
    return '添加道具'
  }

  const emptyExtractTips = () => {
    if (ctx.activeTab.get() === 'scene') return '点击此按钮，为您智能提取场景'
    if (ctx.activeTab.get() === 'character') return '点击此按钮，为您智能提取角色'
    return '点击此按钮，为您智能提取道具'
  }

  const topbarAddDisabled = () => {
    if (isExtracting() || ctx.store().isExtractingAssets) return true
    if (!ctx.step3AssetBootstrapReady.get()) return true
    return ctx.tabAssetLoading.get()[ctx.activeTab.get()] || ctx.manualAssetAdding.get()
  }

  const activeTabPendingFormCards = () => {
    if (ctx.activeTab.get() === 'scene') return pendingSceneFormCards()
    if (ctx.activeTab.get() === 'character') return pendingCharacterFormCards()
    return pendingPropFormCards()
  }

  const showBatchGenerateTopbarBtn = () => {
    if (ctx.activeTab.get() === 'scene') return ctx.localValue.get().scenes.length > 0
    if (ctx.activeTab.get() === 'character') return ctx.localValue.get().characters.length > 0
    return ctx.localValue.get().props.length > 0
  }

  const batchFormGenerateMenuLabel = () => {
    if (ctx.activeTab.get() === 'scene') return '批量生成场景形态'
    if (ctx.activeTab.get() === 'character') return '批量生成角色形态'
    return '批量生成道具形态'
  }

  const batchImageGenerateMenuLabel = () => {
    if (ctx.activeTab.get() === 'scene') return '批量生成场景图'
    if (ctx.activeTab.get() === 'character') return '批量生成角色图'
    return '批量生成道具图'
  }

  const batchFormGenerateAlreadyGenerated = () => activeTabPendingFormCards().length === 0

  const batchFormGenerateBusyDisabled = () => {
    if (batchFormGenerateAlreadyGenerated()) return false
    if (ctx.batchFormGenerateSubmitting.get()) return true
    const cards = activeTabPendingFormCards()
    return cards.length > 0 && cards.every((c) => !!ctx.pendingFormGenBusy.get()[c.assetId])
  }

  const batchFormGenerateMenuDisabled = () =>
    batchFormGenerateAlreadyGenerated() || batchFormGenerateBusyDisabled()

  const batchImageGenerateMenuDisabled = () => {
    if (ctx.activeTab.get() === 'scene') return ctx.localValue.get().scenes.length === 0
    if (ctx.activeTab.get() === 'character') return ctx.localValue.get().characters.length === 0
    return ctx.localValue.get().props.length === 0
  }

  const batchDeleteMenuDisabled = () => batchImageGenerateMenuDisabled()

  const batchFormGenerateDisabledTooltip = () => {
    if (batchFormGenerateAlreadyGenerated()) return '当前已经生成过形态无法再次生成'
    if (batchFormGenerateBusyDisabled()) return '资产形态正在生成中，请稍候'
    return ''
  }

  const batchGenerateTopbarLoading = () => {
    if (ctx.batchFormGenerateSubmitting.get()) return true
    if (ctx.batchCardGenerateSubmitting.get() || ctx.isSettingCardBatchBusy()) return true
    return activeTabPendingFormCards().some((c) => !!ctx.pendingFormGenBusy.get()[c.assetId])
  }

  const batchCardGenerateMenuDisabled = () =>
    ctx.activeTab.get() !== 'character' ||
    ctx.batchCardGenerateSubmitting.get() ||
    ctx.isSettingCardBatchBusy() ||
    ctx.localValue.get().characters.length === 0

  const autoExtractEmptyButtonLabel = () => {
    if (ctx.activeTab.get() === 'scene') return '自动提取场景'
    if (ctx.activeTab.get() === 'character') return '自动提取角色'
    return '自动提取道具'
  }

  const manualScenesList = () => {
    return ctx.localValue.get().scenes.map((name, index) => ({ name, index }))
  }

  const manualCharactersList = () => {
    return ctx.localValue.get().characters.map((name, index) => ({ name, index }))
  }

  const manualPropsList = () => {
    return ctx.localValue.get().props.map((name, index) => ({ name, index }))
  }

  const pendingSceneFormCards = () =>
    ctx.store().pendingExtractFormAssets.filter((x) => x.assetType === 'scene')
  const pendingCharacterFormCards = () =>
    ctx.store().pendingExtractFormAssets.filter((x) => x.assetType === 'character')
  const pendingPropFormCards = () =>
    ctx.store().pendingExtractFormAssets.filter((x) => x.assetType === 'prop')

  const visibleManualScenesList = () => {
    const pending = new Set(pendingSceneFormCards().map((x) => x.assetId))
    return manualScenesList().filter((s) => {
      const formIds = ctx.sceneFormIdsByIndex.get()[s.index] ?? []
      if (formIds.some((id) => Number.isFinite(Number(id)) && Number(id) > 0)) return true
      const assetId = ctx.sceneAssetIds.get()[s.index]
      return !(assetId != null && Number.isFinite(Number(assetId)) && pending.has(Number(assetId)))
    })
  }

  const visibleManualCharactersList = () => {
    const pending = new Set(pendingCharacterFormCards().map((x) => x.assetId))
    return manualCharactersList().filter((c) => {
      const formIds = ctx.characterFormIdsByIndex.get()[c.index] ?? []
      if (formIds.some((id) => Number.isFinite(Number(id)) && Number(id) > 0)) return true
      const assetId = ctx.characterAssetIds.get()[c.index]
      return !(
        assetId != null && Number.isFinite(Number(assetId)) && pending.has(Number(assetId))
      )
    })
  }

  const visibleManualPropsList = () => {
    const pending = new Set(pendingPropFormCards().map((x) => x.assetId))
    return manualPropsList().filter((p) => {
      const formIds = ctx.propFormIdsByIndex.get()[p.index] ?? []
      if (formIds.some((id) => Number.isFinite(Number(id)) && Number(id) > 0)) return true
      const assetId = ctx.propAssetIds.get()[p.index]
      return !(assetId != null && Number.isFinite(Number(assetId)) && pending.has(Number(assetId)))
    })
  }

  const isGeneratingScene = () => {
    return Object.values(ctx.sceneGenerationStatus.get()).some((status) => status === 'generating')
  }

  const isGeneratingCharacterForm = () =>
    Object.values(ctx.characterFormGenerationStatus.get()).some((s) => s === 'generating')

  const isGeneratingPropForm = () =>
    Object.values(ctx.propFormGenerationStatus.get()).some((s) => s === 'generating')

  const isAnyStep3VisualGenerating = () =>
    isGeneratingScene() || isGeneratingCharacterForm() || isGeneratingPropForm()

  const showAssetBootstrapMask = () =>
    !ctx.step3AssetBootstrapReady.get() && !ctx.hasOngoingStep3VisualWork()

  const showActiveTabAssetLoading = () => {
    if (!ctx.step3AssetBootstrapReady.get() || ctx.props().isExtracting) return false
    if (!ctx.tabAssetLoading.get()[ctx.activeTab.get()]) return false
    if (ctx.activeTab.get() === 'scene') return ctx.localValue.get().scenes.length === 0
    if (ctx.activeTab.get() === 'character') return ctx.localValue.get().characters.length === 0
    return ctx.localValue.get().props.length === 0
  }

  const activeTabAssetLoadingText = () => {
    if (ctx.activeTab.get() === 'scene') return '正在加载场景列表…'
    if (ctx.activeTab.get() === 'character') return '正在加载角色列表…'
    return '正在加载道具列表…'
  }

  const assetLoadingMaskText = () =>
    showAssetBootstrapMask() ? '正在同步场景、角色与道具…' : activeTabAssetLoadingText()

  const batchGenerateDefaultModelCode = () => {
    if (ctx.batchGenerateMode.get() === 'setting-card') return ''
    return ctx.store().extractImageModelCodes[ctx.batchGenerateType.get()]
  }

  const batchGenerateItems = () => {
    const mode = ctx.batchGenerateMode.get()
    const type = ctx.batchGenerateType.get()
    if (mode === 'form') {
      return ctx.activeTabPendingFormCards().map((card) => {
        const index =
          card.assetType === 'scene'
            ? ctx.findSceneIndexByAssetId(card.assetId)
            : card.assetType === 'character'
              ? ctx.findCharacterIndexByAssetId(card.assetId)
              : ctx.findPropIndexByAssetId(card.assetId)
        const images =
          index < 0
            ? []
            : card.assetType === 'scene'
              ? ctx.sceneImages.get()[index] || []
              : ctx.collectInUseFormImagesForAsset(card.assetType, index)
        const busy = Boolean(ctx.pendingFormGenBusy.get()[card.assetId])
        return {
          id: card.assetId,
          name: card.title,
          images,
          billingIds: [card.assetId],
          selectable: !busy,
          disabledTooltip: busy ? '该资产形态正在生成中，请稍候' : ''
        }
      })
    }
    if (mode === 'delete') {
      const names =
        type === 'scene'
          ? ctx.localValue.get().scenes
          : type === 'character'
            ? ctx.localValue.get().characters
            : ctx.localValue.get().props
      const assetIds =
        type === 'scene'
          ? ctx.sceneAssetIds.get()
          : type === 'character'
            ? ctx.characterAssetIds.get()
            : ctx.propAssetIds.get()
      return names.map((name, index) => {
        const assetId = Number(assetIds[index])
        const saved = Number.isFinite(assetId) && assetId > 0
        const images =
          type === 'scene'
            ? ctx.sceneImages.get()[index] || []
            : ctx.collectInUseFormImagesForAsset(type, index)
        return {
          id: saved ? assetId : `unsaved-${type}-${index}`,
          name,
          images,
          selectable: saved,
          disabledTooltip: saved ? '' : '该资产尚未保存到服务器，无法批量删除'
        }
      })
    }
    if (ctx.batchGenerateMode.get() === 'setting-card') {
      return ctx.localValue.get().characters.flatMap((name, index) => {
        if (isManualCharacter(index)) return []
        const whiteBase = ctx.findFirstWhiteBaseImageForCharacter(index)
        const { imageIds: billingIds } =
          ctx.collectCharacterWhiteBaseImageIdsForSelectedCharacters([index])
        return [
          {
            id: `character-${index}`,
            name,
            images: whiteBase ? [whiteBase] : [],
            billingIds,
            settingCardReady: ctx.characterHasWhiteBaseImageForSettingCard(index)
          }
        ]
      })
    }
    if (ctx.batchGenerateType.get() === 'scene') {
      return ctx.localValue.get().scenes.flatMap((name, index) => {
        if (isManualScene(index)) return []
        return [
          {
            id: `scene-${index}`,
            name,
            images: ctx.sceneImages.get()[index] || [],
            billingIds: (ctx.sceneFormIdsByIndex.get()[index] || [])
              .map(Number)
              .filter((id) => Number.isFinite(id) && id > 0),
            hasSetting: !isHtmlContentEmpty(ctx.sceneSettings.get()[name]?.content || '')
          }
        ]
      })
    }
    if (ctx.batchGenerateType.get() === 'character') {
      return ctx.localValue.get().characters.flatMap((name, index) => {
        if (isManualCharacter(index)) return []
        return [
          {
            id: `character-${index}`,
            name,
            images: ctx.collectInUseFormImagesForAsset('character', index),
            billingIds: (ctx.characterFormIdsByIndex.get()[index] || [])
              .map(Number)
              .filter((id) => Number.isFinite(id) && id > 0),
            hasSetting: !isHtmlContentEmpty(ctx.characterSettings.get()[name]?.content || '')
          }
        ]
      })
    }
    return ctx.localValue.get().props.flatMap((name, index) => {
      if (isManualProp(index)) return []
      return [
        {
          id: `prop-${index}`,
          name,
          images: ctx.collectInUseFormImagesForAsset('prop', index),
          billingIds: (ctx.propFormIdsByIndex.get()[index] || [])
            .map(Number)
            .filter((id) => Number.isFinite(id) && id > 0),
          hasSetting: !isHtmlContentEmpty(ctx.propSettings.get()[name]?.content || '')
        }
      ]
    })
  }

  return {
    activeTabAssetLoadingText,
    activeTabPendingFormCards,
    assetLoadingMaskText,
    autoExtractEmptyButtonLabel,
    batchCardGenerateMenuDisabled,
    batchDeleteMenuDisabled,
    batchFormGenerateAlreadyGenerated,
    batchFormGenerateBusyDisabled,
    batchFormGenerateDisabledTooltip,
    batchFormGenerateMenuDisabled,
    batchFormGenerateMenuLabel,
    batchGenerateDefaultModelCode,
    batchGenerateItems,
    batchGenerateTopbarLoading,
    batchImageGenerateMenuDisabled,
    batchImageGenerateMenuLabel,
    canAutoGenerateCharacterFormImage,
    canAutoGeneratePropFormImage,
    canAutoGenerateSceneImage,
    emptyAssetAddLabel,
    emptyAssetTitle,
    emptyExtractTips,
    extractingLiveTitle,
    extractingProgressText,
    extractingStageLabel,
    extractingStages,
    hasStory,
    isAnyStep3VisualGenerating,
    isCharacterFormEditImageDisabled,
    isExtracting,
    isGeneratingCharacterForm,
    isGeneratingPropForm,
    isGeneratingScene,
    isManualCharacter,
    isManualProp,
    isManualScene,
    isPropFormEditImageDisabled,
    manualCharactersList,
    manualPropsList,
    manualScenesList,
    pendingCharacterFormCards,
    pendingPropFormCards,
    pendingSceneFormCards,
    resolveSingleExtractTabLock,
    shouldFollowExtractStageForActiveTab,
    showActiveTabAssetLoading,
    showAssetBootstrapMask,
    showBatchGenerateTopbarBtn,
    topbarAddDisabled,
    visibleManualCharactersList,
    visibleManualPropsList,
    visibleManualScenesList,
  }
}
