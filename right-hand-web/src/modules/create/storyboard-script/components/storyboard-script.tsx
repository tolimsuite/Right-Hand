'use client'

import { HomeSegmented } from '~/components/home/theme/home-segmented'
import { FlowActionIcon } from '~/components/common/flow-action-icon'


import { Suspense, useContext, useEffect, useMemo, useRef, useState } from 'react'
import { Button, message } from 'antd'
import {
  DeleteOutlined,
  LoadingOutlined,
  PictureOutlined,
  PlusOutlined,
  StopOutlined,
  ThunderboltOutlined
} from '@ant-design/icons'
import listNorRaw from '~/assets/img/icon/list-nor.svg'
import listSelRaw from '~/assets/img/icon/list-sel.svg'
import cardNorRaw from '~/assets/img/icon/card-nor.svg'
import cardSelRaw from '~/assets/img/icon/card-sel.svg'
import emptyFjRaw from '~/assets/img/icon/empty-fj.svg'
import { assetUrl } from '~/utils/asset-url'
import { GENERATING_CENTER_ICON_URL as generatingCenterIcon } from '~/utils/generating-center-icon'
import { useCreationStore } from '~/stores/creation'
import { buildTaskResumeBillingRequest } from '~/utils/task-partial-failed'
import { createFlowShellContext } from '~/utils/create-flow-injection'
import { useOnboardingPrepareFlags } from '~/utils/onboarding-prepare-anchor'
import { getRouteLikeSnapshot } from '~/composables/use-route-like'
import {
  resolveStoryboardDesignProgressCounts,
  skipsStoryboardImageGeneration
} from '~/utils/creation-mode-ui-rules'
import {
  formatTaskSseLiveText,
  formatTaskSseLiveTextWithCounts
} from '~/utils/task-sse-progress-text'
import { getPersistedStoryboardScriptPanels } from '~/utils/storyboard-panel-map'
import {
  hasPersistedStoryboardImageBatchGenWork,
  hasPersistedStoryboardScriptBatchGenWork
} from '~/utils/storyboard-list-bootstrap'
import { getActiveImageBatchTargetIds } from '~/composables/use-storyboard-image-batch-generate'
import { clearModalImageGenUserDismissed } from '~/utils/storyboard-image-modal-gen-session'
import {
  consumeCreateFlowStepModalIntent,
  peekCreateFlowStepModalIntent,
  requestCreateFlowStepModal,
} from '~/utils/create-flow-step-modal-intent'
import { useCreateFlowStepModalIntent } from '~/hooks/use-create-flow-step-modal-intent'
import { parseServerStoryboardId } from '~/composables/use-storyboard-workbench-mutations'
import StoryboardToolbarOpsDropdown, {
  type StoryboardOpsMenuItem
} from '~/components/steps/storyboard-toolbar-ops-dropdown'
import { AsyncModalLoading } from '~/components/common/async-modal-loading'
import { StoryboardScriptModal } from '~/components/steps/storyboard-script-modal'
import { StoryboardGenerateModal } from '~/components/steps/storyboard-generate-modal'
import { BatchGenerateStoryboardModal } from '~/components/steps/batch-generate-storyboard-modal'
import { StoryboardScriptCardView } from './storyboard-script-card-view'
import { StoryboardScriptListView } from './storyboard-script-list-view'
import { useStoryboardScriptPanelOps } from './use-storyboard-script-panel-ops'
import { useStoryboardScriptGeneration } from './use-storyboard-script-generation'
import {
  EditStoryboardImageModalLazy,
  preloadStoryboardImageModalWhenIdle
} from './storyboard-script-image-modal-loader'
import {
  getPanelCoverImage,
  type StoryboardFailedPanelItem,
  type StoryboardPanel,
  type StoryboardScriptViewSharedProps
} from './storyboard-script-shared'
import './storyboard-script.css'

const listNorIcon = assetUrl(listNorRaw)
const listSelIcon = assetUrl(listSelRaw)
const cardNorIcon = assetUrl(cardNorRaw)
const cardSelIcon = assetUrl(cardSelRaw)
const emptyFjIcon = assetUrl(emptyFjRaw)

export interface StoryboardScriptProps {
  value: StoryboardPanel[]
  editScriptTooltipTargetIndex?: number | null
  editScriptTooltipKey?: number
  onChange: (value: StoryboardPanel[]) => void
  onGoStep: (stepIndex: number) => void
  onGenerationComplete: (panels: StoryboardPanel[]) => void
}

export function StoryboardScript({
  value,
  editScriptTooltipTargetIndex = null,
  editScriptTooltipKey = 0,
  onChange,
  onGoStep,
  onGenerationComplete
}: StoryboardScriptProps) {
  const createFlowShell = useContext(createFlowShellContext)
  const getStore = () => useCreationStore.getState()

  const storyboardListLoading = createFlowShell?.storyboardListLoading ?? false
  const storyboardListSyncReady = createFlowShell?.storyboardListSyncReady ?? true
  const storyboardListSyncReadyRef = useRef(storyboardListSyncReady)
  storyboardListSyncReadyRef.current = storyboardListSyncReady

  const isGenerating = useCreationStore((s) => s.isGeneratingStoryboard)
  const isGeneratingImageBatch = useCreationStore((s) => s.isGeneratingStoryboardImageBatch)
  const generationError = useCreationStore((s) => s.storyboardGenerationError)
  const progress = useCreationStore((s) => s.storyboardGenerationProgress)
  const imageBatchProgress = useCreationStore((s) => s.storyboardImageBatchProgress)
  const storyboardScriptPartialFailedData = useCreationStore(
    (s) => s.storyboardScriptPartialFailedData
  )
  const storyboardScriptActiveTaskId = useCreationStore((s) => s.storyboardScriptActiveTaskId)
  const storyboardPanelImageGenStatusByStoryboardId = useCreationStore(
    (s) => s.storyboardPanelImageGenStatusByStoryboardId
  )
  const storyboardImageBatchTargetStoryboardIds = useCreationStore(
    (s) => s.storyboardImageBatchTargetStoryboardIds
  )
  const step4PlusLiveGenByScope = useCreationStore((s) => s.step4PlusLiveGenByScope)
  const sceneCharacterScenes = useCreationStore((s) => s.formData.sceneCharacter?.scenes)

  useEffect(() => preloadStoryboardImageModalWhenIdle(), [])
  const creationMode = useCreationStore((s) => s.formData.globalSetting?.creationMode)
  const storyboardAgent = useCreationStore((s) => s.storyboardAgent)
  const storyboardGenerateSettings = useCreationStore((s) => s.storyboardGenerateSettings)
  const sbsOnboardingShowToolbar = useOnboardingPrepareFlags((s) => s.sbsOnboardingShowToolbar)

  const isProMode = skipsStoryboardImageGeneration(creationMode)

  const panels = useMemo(() => value || [], [value])
  const persistedPanels = getPersistedStoryboardScriptPanels(panels)

  const panelsRef = useRef(panels)
  panelsRef.current = panels
  const onChangeRef = useRef(onChange)
  onChangeRef.current = onChange
  const onGenerationCompleteRef = useRef(onGenerationComplete)
  onGenerationCompleteRef.current = onGenerationComplete

  const [viewMode, setViewMode] = useState<'list' | 'card'>('list')
  const [showAutoGenerateModal, setShowAutoGenerateModal] = useState(false)
  const [batchGenerateImageModalOpen, setBatchGenerateImageModalOpen] = useState(false)
  const [batchDeleteModalOpen, setBatchDeleteModalOpen] = useState(false)
  const scriptManualAgentModelPickRef = useRef(false)
  const [toolbarOpsOpen, setToolbarOpsOpen] = useState(false)
  const [isImageModalOpen, setIsImageModalOpen] = useState(false)
  const isImageModalOpenRef = useRef(isImageModalOpen)
  isImageModalOpenRef.current = isImageModalOpen
  const [currentPanelIndex, setCurrentPanelIndex] = useState(-1)
  const currentPanelIndexRef = useRef(currentPanelIndex)
  currentPanelIndexRef.current = currentPanelIndex
  const [showStoryboardScriptModal, setShowStoryboardScriptModal] = useState(false)
  const [currentScriptPanelIndex, setCurrentScriptPanelIndex] = useState(-1)
  const currentScriptPanelIndexRef = useRef(currentScriptPanelIndex)
  currentScriptPanelIndexRef.current = currentScriptPanelIndex
  const [editScriptTooltipVisibleIndex, setEditScriptTooltipVisibleIndex] = useState<
    number | null
  >(null)
  const editScriptTooltipVisibleIndexRef = useRef(editScriptTooltipVisibleIndex)
  editScriptTooltipVisibleIndexRef.current = editScriptTooltipVisibleIndex
  const editScriptTooltipConsumedKeyRef = useRef(0)
  const editScriptTooltipTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const editScriptTooltipKeyRef = useRef(editScriptTooltipKey)
  editScriptTooltipKeyRef.current = editScriptTooltipKey

  const stepRootRef = useRef<HTMLDivElement | null>(null)
  const listRef = useRef<HTMLDivElement | null>(null)
  const bottomAddBarRef = useRef<HTMLDivElement | null>(null)

  const listInteractive = true

  function clearEditScriptTooltipState() {
    setEditScriptTooltipVisibleIndex(null)
    editScriptTooltipConsumedKeyRef.current = editScriptTooltipKeyRef.current ?? 0
    if (editScriptTooltipTimerRef.current) {
      clearTimeout(editScriptTooltipTimerRef.current)
      editScriptTooltipTimerRef.current = null
    }
    createFlowShell?.clearStoryboardScriptJumpTooltip()
  }

  const clearEditScriptTooltipStateRef = useRef(clearEditScriptTooltipState)
  clearEditScriptTooltipStateRef.current = clearEditScriptTooltipState

  const gen = useStoryboardScriptGeneration({
    panelsRef,
    onChangeRef,
    onGenerationCompleteRef,
    isImageModalOpenRef,
    currentPanelIndexRef,
    setCurrentPanelIndex,
    setIsImageModalOpen,
    setToolbarOpsOpen,
    storyboardListSyncReadyRef,
    storyboardListSyncReady,
    scriptManualAgentModelPickRef
  })

  const ops = useStoryboardScriptPanelOps({
    panelsRef,
    onChangeRef,
    pageDisposedRef: gen.pageDisposedRef,
    stepRootRef,
    listRef,
    bottomAddBarRef,
    currentScriptPanelIndexRef,
    setShowStoryboardScriptModal,
    clearEditScriptTooltipStateRef
  })

  useEffect(() => {
    return () => {
      clearEditScriptTooltipStateRef.current()
    }

  }, [])


  const showStoryboardBootstrapMask =
    (storyboardListLoading || !storyboardListSyncReady) &&
    !gen.hasOngoingStoryboardScriptGenWork()

  const showStoryboardScriptGeneratingView =
    isGenerating ||
    (!storyboardListSyncReady &&
      hasPersistedStoryboardScriptBatchGenWork(getStore(), getRouteLikeSnapshot()))

  const showStoryboardEmptyState =
    !showStoryboardScriptGeneratingView &&
    !isGeneratingImageBatch &&
    !showStoryboardBootstrapMask &&
    persistedPanels.length === 0 &&
    !generationError

  const isPartialStoryboardError = (() => {
    const msg = String(generationError || '')
    if (!msg) return false
    if (msg.includes('部分') || msg.includes('续生')) return true
    return !!storyboardScriptPartialFailedData?.failedItems?.length
  })()
  const showStoryboardErrorBanner = !!generationError

  const storyboardScriptProgressMessage = formatTaskSseLiveText(
    progress,
    '正在按场次生成分镜脚本…'
  )

  const storyboardImageCompletedCount = panels.filter(
    (p) => !!getPanelCoverImage(p)?.url
  ).length
  const storyboardDesignProgress = resolveStoryboardDesignProgressCounts(
    creationMode,
    persistedPanels.length,
    storyboardImageCompletedCount
  )

  const progressText = (() => {
    if (isGenerating) {
      const live = formatTaskSseLiveText(progress, '')
      if (live) return live
      return `第 ${progress.completed}/${progress.total} 场次`
    }
    if (isGeneratingImageBatch) {
      return formatTaskSseLiveTextWithCounts(imageBatchProgress, '分镜图生成中')
    }
    return `${storyboardDesignProgress.completed}/${storyboardDesignProgress.total}`
  })()

  const imageBatchGeneratingTargetSet = useMemo(() => {
    const store = getStore()
    const routeSnap = getRouteLikeSnapshot()
    const batchActive =
      isGeneratingImageBatch || hasPersistedStoryboardImageBatchGenWork(store, routeSnap)
    if (!batchActive) return new Set<number>()
    return new Set(getActiveImageBatchTargetIds(store, routeSnap))
  }, [
    isGeneratingImageBatch,
    storyboardImageBatchTargetStoryboardIds,
    storyboardPanelImageGenStatusByStoryboardId,
    step4PlusLiveGenByScope
  ])

  function isPanelImageGenerating(panel: StoryboardPanel): boolean {
    const sid = parseServerStoryboardId(panel.id)
    if (sid == null) return false
    if (storyboardPanelImageGenStatusByStoryboardId[String(sid)] === 'generating') {
      return true
    }
    return imageBatchGeneratingTargetSet.has(sid)
  }

  const scriptAutoGenerateLabel = panels.length > 0 ? '重新生成分镜' : '自动生成分镜'

  const scriptToolbarOpsItems: StoryboardOpsMenuItem[] = [
    {
      key: 'auto-script',
      label: scriptAutoGenerateLabel,
      icon: ThunderboltOutlined,
      onboardingAnchor: 'btn-auto-storyboard'
    },
    {
      key: 'batch-image',
      label: '批量生成分镜图',
      icon: PictureOutlined,
      onboardingAnchor: 'sbs-batch-image',
      disabled: panels.length === 0 || isGeneratingImageBatch || isGenerating,
      disabledTooltip: panels.length === 0 ? '暂无分镜，请先添加或自动生成分镜' : undefined
    },
    {
      key: 'batch-delete',
      label: '批量删除分镜脚本',
      icon: DeleteOutlined,
      danger: true,
      disabled: panels.length === 0 || ops.batchDeleteSubmitting
    }
  ]

  const failedPanels: StoryboardFailedPanelItem[] = useMemo(() => {
    if (!generationError) return []

    const failedItems = storyboardScriptPartialFailedData?.failedItems
    if (Array.isArray(failedItems) && failedItems.length > 0) {
      const scenes = sceneCharacterScenes || []
      return failedItems.map((item, idx) => {
        const batchIndex = Number(item.batchIndex ?? idx)
        const sceneAtIndex = scenes[Number.isFinite(batchIndex) ? batchIndex : idx]
        const sceneName = String(item.sceneName ?? sceneAtIndex ?? '').trim()
        const failMessage = String(item.message ?? item.reason ?? '生成失败，请重试').trim()
        return {
          id: `failed-${String(item.sceneId ?? item.scene_id ?? item.batchId ?? batchIndex)}`,
          title: sceneName || `场次${(Number.isFinite(batchIndex) ? batchIndex : idx) + 1}`,
          message: failMessage
        }
      })
    }

    return []
  }, [generationError, storyboardScriptPartialFailedData, sceneCharacterScenes])

  const canResumePartialFailed =
    isPartialStoryboardError &&
    !!generationError &&
    Number.isFinite(Number(storyboardScriptActiveTaskId)) &&
    Number(storyboardScriptActiveTaskId) > 0
  const resumeBillingRequest = buildTaskResumeBillingRequest(storyboardScriptActiveTaskId)

  const currentScriptPanelTitle =
    currentScriptPanelIndex >= 0 && currentScriptPanelIndex < panels.length
      ? panels[currentScriptPanelIndex]?.title ?? ''
      : ''

  const currentScriptPanelContent =
    currentScriptPanelIndex >= 0 && currentScriptPanelIndex < panels.length
      ? panels[currentScriptPanelIndex]?.scriptContent ?? ''
      : ''

  const storyboardScenes = useMemo(
    () =>
      panels.map((panel) => ({
        name: panel.title,
        images: Array.isArray(panel.images) ? panel.images.map((img) => ({ ...img })) : [],
        scriptContent: panel.scriptContent ?? '',
        storyboardId: Number.isFinite(Number(panel.id)) ? Number(panel.id) : undefined
      })),
    [panels]
  )


  function openAutoGenerateModal() {
    setShowAutoGenerateModal(true)
  }

  function handleScriptToolbarOpsSelect(key: string) {
    if (key === 'auto-script') {
      openAutoGenerateModal()
      return
    }
    if (key === 'batch-image') {
      openBatchGenerateImageModal()
      return
    }
    if (key === 'batch-delete') {
      setBatchDeleteModalOpen(true)
    }
  }

  function openBatchGenerateImageModal() {
    if (panels.length === 0) {
      message.warning('暂无分镜，请先添加或自动生成分镜')
      return
    }
    setBatchGenerateImageModalOpen(true)
  }

  async function handleBatchGenerateImageConfirm(payload: {
    mode: 'image' | 'video'
    selectedStoryboardIds: number[]
    agent?: string
    model?: string
  }) {
    if (payload.mode !== 'image') return
    setBatchGenerateImageModalOpen(false)
    const overwrite =
      panelsRef.current.filter((p) => !!getPanelCoverImage(p)?.url).length > 0
    await gen.handleBatchGenerateStoryboardImages({
      selectedStoryboardIds: payload.selectedStoryboardIds,
      manualAgentModelPick: true,
      agentCode: payload.agent,
      modelCode: payload.model,
      overwrite
    })
  }

  function handleConfirmAutoGenerate(settings: {
    agentId: string
    shotDensity: string
    modelCode?: string
    manualAgentModelPick?: boolean
  }) {
    scriptManualAgentModelPickRef.current = settings.manualAgentModelPick === true
    getStore().setStoryboardGenerateSettings({
      shotDensity: settings.shotDensity,
      ...(scriptManualAgentModelPickRef.current
        ? { agentId: settings.agentId, modelCode: settings.modelCode }
        : { agentId: '', modelCode: '' })
    })
    void gen.startGeneration()
  }

  function openStoryboardImage(index: number) {
    if (isProMode) return
    clearModalImageGenUserDismissed()
    setCurrentPanelIndex(index)
    setIsImageModalOpen(true)
  }

  function jumpToVideoWithModal(index: number) {
    requestCreateFlowStepModal('storyboard-video', index)
    onGoStep(4)
  }

  const openStoryboardScriptModal = (index: number) => {
    clearEditScriptTooltipState()
    setCurrentScriptPanelIndex(index)
    setShowStoryboardScriptModal(true)
  }


  function tryConsumeStepModalIntent() {
    if (gen.pageDisposedRef.current) return
    const pending = peekCreateFlowStepModalIntent()
    if (!pending || pending.kind !== 'storyboard-image') return
    if (pending.panelIndex < 0 || pending.panelIndex >= panelsRef.current.length) return
    const index = consumeCreateFlowStepModalIntent('storyboard-image')
    if (index == null || isProMode) return
    setViewMode('list')
    setTimeout(() => {
      if (gen.pageDisposedRef.current) return
      ops.scrollToPanelIndex(index)
      openStoryboardImage(index)
    }, 0)
  }

  const modalIntentToken = useCreateFlowStepModalIntent()?.token ?? null
  useEffect(() => {
    queueMicrotask(tryConsumeStepModalIntent)
  }, [panels.length, modalIntentToken])

  const prevImageModalOpenRef = useRef(isImageModalOpen)
  useEffect(() => {
    const wasOpen = prevImageModalOpenRef.current
    prevImageModalOpenRef.current = isImageModalOpen
    if (wasOpen && !isImageModalOpen) {
      gen.handleImageModalClosed()
    }
  }, [isImageModalOpen])

  function onEditScriptTooltipOpenChange(open: boolean, index: number) {
    if (!open && editScriptTooltipVisibleIndexRef.current === index) {
      clearEditScriptTooltipState()
    }
  }

  function showEditScriptTooltipForIndex(targetIndex: number) {
    if (targetIndex < 0 || targetIndex >= panelsRef.current.length) return
    setViewMode('list')
    setEditScriptTooltipVisibleIndex(targetIndex)
    ops.scrollToPanelIndex(targetIndex)
    if (editScriptTooltipTimerRef.current) clearTimeout(editScriptTooltipTimerRef.current)
    editScriptTooltipTimerRef.current = setTimeout(() => {
      clearEditScriptTooltipStateRef.current()
    }, 6000)
  }

  useEffect(() => {
    const key = editScriptTooltipKey
    if (!key || key === editScriptTooltipConsumedKeyRef.current) return
    const targetIndex = editScriptTooltipTargetIndex
    if (targetIndex === null || targetIndex === undefined) return
    if (targetIndex < 0 || targetIndex >= panels.length) return
    if (editScriptTooltipVisibleIndexRef.current === targetIndex) return
    setTimeout(() => showEditScriptTooltipForIndex(targetIndex), 0)
  }, [editScriptTooltipKey, panels.length])


  const sharedViewProps: StoryboardScriptViewSharedProps = {
    panels,
    isProMode,
    editingId: ops.editingId,
    editingTitle: ops.editingTitle,
    onEditingTitleChange: ops.setEditingTitle,
    onStartEditTitle: ops.startEditTitle,
    onFinishEditTitle: (panel) => void ops.finishEditTitle(panel),
    onCancelEditTitle: ops.cancelEditTitle,
    isPanelImageGenerating,
    onOpenStoryboardScriptModal: openStoryboardScriptModal,
    onOpenStoryboardImage: openStoryboardImage,
    onCopyPanel: (index) => void ops.handleCopyPanel(index),
    onRemovePanel: ops.removePanel,
    onJumpToVideoWithModal: jumpToVideoWithModal,
    onPreviewStoryboardImage: ops.handlePreviewStoryboardImage,
    onDownloadStoryboardImage: ops.handleDownloadStoryboardImage,
    onDeleteStoryboardImage: ops.handleDeleteStoryboardImage,
    showStoryboardErrorBanner,
    generationError,
    canResumePartialFailed,
    isResumingPartialFailed: gen.isResumingPartialFailed,
    resumeBillingRequest,
    onResumePartialFailed: () => void gen.handleResumePartialFailed(),
    failedPanels
  }

  return (
    <div
      ref={stepRootRef}
      className="storyboard-script create-step-storyboard-script storyboard-step"
      data-onboarding="storyboard-panel-list"
    >
      <div className="storyboard-toolbar">
        <div className="storyboard-toolbar-left">
          <HomeSegmented value={viewMode} onChange={setViewMode} ariaLabel="展示方式" className="flow-segmented flow-segmented--dim storyboard-view-toggle" options={[
  {value:'list',label:<><FlowActionIcon src={viewMode === 'list' ? listSelIcon : listNorIcon} /><span>列表</span></>},
  {value:'card',label:<><FlowActionIcon src={viewMode === 'card' ? cardSelIcon : cardNorIcon} /><span>卡片</span></>}
]} />
          <div className="storyboard-progress">
            <span>分镜完成进度：{progressText}</span>
            {isGenerating || isGeneratingImageBatch ? (
              <LoadingOutlined className="storyboard-progress-loading" spin />
            ) : null}
          </div>
        </div>
        <div className="storyboard-toolbar-right">
          <Button
            size="small"
            className="storyboard-action-btn"
            onClick={() => void ops.addPanel()}
            icon={<PlusOutlined />}
          >
            添加分镜
          </Button>
          undefined
          {isProMode && ((!isGenerating && !isGeneratingImageBatch) || sbsOnboardingShowToolbar) ? (
            <Button
              size="small"
              className="storyboard-action-btn"
              data-onboarding="btn-auto-storyboard"
              onClick={openAutoGenerateModal}
              icon={<ThunderboltOutlined />}
            >
              {scriptAutoGenerateLabel}
            </Button>
          ) : !isProMode &&
            ((!isGenerating && !isGeneratingImageBatch) || sbsOnboardingShowToolbar) ? (
            <StoryboardToolbarOpsDropdown
              open={toolbarOpsOpen}
              onOpenChange={setToolbarOpsOpen}
              items={scriptToolbarOpsItems}
              loading={ops.batchDeleteSubmitting}
              onSelect={handleScriptToolbarOpsSelect}
            />
          ) : isGeneratingImageBatch ? (
            <Button
              size="small"
              danger
              className="storyboard-action-btn"
              onClick={() => void gen.stopImageBatchGeneration()}
              icon={<StopOutlined />}
            >
              停止生成
            </Button>
          ) : (
            <Button
              size="small"
              danger
              className="storyboard-action-btn"
              onClick={() => void gen.stopGeneration()}
              icon={<StopOutlined />}
            >
              停止生成
            </Button>
          )}
        </div>
      </div>

      <div
        className={`storyboard-step-shell storyboard-script-empty${
          persistedPanels.length > 0 && (!isGenerating || isGeneratingImageBatch)
            ? ' storyboard-step-shell--has-list storyboard-script-empty--has-list'
            : ''
        }${showStoryboardBootstrapMask ? ' storyboard-step-shell--bootstrap-pending' : ''}`}
      >
        {showStoryboardBootstrapMask ? (
          <div
            className="storyboard-list-bootstrap-mask"
            role="status"
            aria-live="polite"
            aria-busy="true"
          >
            <LoadingOutlined spin className="storyboard-list-bootstrap-mask__icon flow-generation-spinner" />
            <p className="storyboard-list-bootstrap-mask__text">正在同步分镜列表…</p>
          </div>
        ) : null}
        undefined
        {showStoryboardScriptGeneratingView ? (
          <div className="storyboard-generating-view">
            <div className="storyboard-generating-center" role="status">
              <img src={generatingCenterIcon} alt="" className="storyboard-generating-center-icon" />
              <div className="storyboard-generating-center-title">
                {storyboardScriptProgressMessage || '正在按场次生成分镜脚本…'}
              </div>
              <div className="storyboard-generating-center-progress">
                第 {progress.completed}/{progress.total} 场次
              </div>
            </div>
          </div>
        ) : showStoryboardEmptyState ? (
          <div className="storyboard-empty-content">
            <div className="storyboard-empty-inner">
              <div className="storyboard-empty-icon-wrap">
                <img src={emptyFjIcon} alt="" />
              </div>
              <p className="storyboard-empty-title">暂无分镜</p>
              <Button
                className="storyboard-empty-add-btn"
                size="small"
                onClick={() => void ops.addPanel()}
              >
                <div className="text-gradient">添加分镜</div>
              </Button>
            </div>
          </div>
        ) : viewMode === 'card' ? (
          <StoryboardScriptCardView {...sharedViewProps} />
        ) : (
          <StoryboardScriptListView
            {...sharedViewProps}
            listInteractive={listInteractive}
            isShotDragging={ops.isShotDragging}
            onDragStart={ops.onShotDragStart}
            onDragEnd={ops.onShotDragEnd}
            onListDragChange={(from, to) => void ops.onShotListDragChange(from, to)}
            activeInsertSlot={ops.activeInsertSlot}
            onInsertSlotEnter={ops.onInsertSlotEnter}
            onInsertSlotLeave={ops.onInsertSlotLeave}
            onClearInsertSlotImmediate={ops.clearInsertSlotImmediate}
            onInsertBlankPanelAt={(idx) => void ops.insertBlankPanelAt(idx)}
            onAddPanel={() => void ops.addPanel()}
            onPreviewReferenceImages={ops.handlePreviewReferenceImages}
            editScriptTooltipVisibleIndex={editScriptTooltipVisibleIndex}
            onEditScriptTooltipOpenChange={onEditScriptTooltipOpenChange}
            listRef={listRef}
            bottomAddBarRef={bottomAddBarRef}
          />
        )}
      </div>

      {isImageModalOpen && currentPanelIndex >= 0 ? (
        <Suspense fallback={<AsyncModalLoading />}>
          <EditStoryboardImageModalLazy
            key={`storyboard-image-${panels[currentPanelIndex]?.id ?? currentPanelIndex}`}
            open={isImageModalOpen}
            sceneIndex={currentPanelIndex}
            editorScopeKey={`storyboard-image-${panels[currentPanelIndex]?.id ?? currentPanelIndex}`}
            scenes={storyboardScenes}
            onOpenChange={setIsImageModalOpen}
            onUpdate={(sceneIndex, data) => void ops.handleStoryboardUpdate(sceneIndex, data)}
          />
        </Suspense>
      ) : null}
      {showStoryboardScriptModal ? (
        <StoryboardScriptModal
          open={showStoryboardScriptModal}
          panelTitle={currentScriptPanelTitle}
          initialContent={currentScriptPanelContent}
          storyboardId={isProMode ? undefined : parseServerStoryboardId(panels[currentScriptPanelIndex]?.id) ?? undefined}
          onOpenChange={setShowStoryboardScriptModal}
          onSave={ops.handleSaveStoryboardScript}
        />
      ) : null}
      undefined
      {showAutoGenerateModal ? (
        <StoryboardGenerateModal
          open={showAutoGenerateModal}
          mode="generate"
          agent={storyboardAgent}
          shotDensity={storyboardGenerateSettings.shotDensity}
          quoteOverwrite={panels.some((panel) => parseServerStoryboardId(panel.id) != null)}
          onOpenChange={setShowAutoGenerateModal}
          onConfirm={(settings) =>
            handleConfirmAutoGenerate(
              settings as {
                agentId: string
                shotDensity: string
                modelCode?: string
                manualAgentModelPick?: boolean
              }
            )
          }
        />
      ) : null}
      {batchGenerateImageModalOpen ? (
        <BatchGenerateStoryboardModal
          open={batchGenerateImageModalOpen}
          mode="image"
          title="批量生成分镜图"
          panels={panels}
          onOpenChange={setBatchGenerateImageModalOpen}
          onConfirm={(payload) => void handleBatchGenerateImageConfirm(payload)}
        />
      ) : null}
      {batchDeleteModalOpen ? (
        <BatchGenerateStoryboardModal
          open={batchDeleteModalOpen}
          action="delete"
          mode="image"
          title="批量删除分镜图"
          panels={panels}
          onOpenChange={setBatchDeleteModalOpen}
          onConfirm={(payload) => ops.handleBatchDeleteStoryboardPanels(payload.selectedStoryboardIds)}
        />
      ) : null}
    </div>
  )
}

export default StoryboardScript
