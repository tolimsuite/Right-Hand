'use client'

import { HomeSegmented } from '~/components/home/theme/home-segmented'
import { FlowActionIcon } from '~/components/common/flow-action-icon'


import { Suspense, useContext, useEffect, useMemo, useRef, useState } from 'react'
import { Button, Tooltip, message } from 'antd'
import {
  DeleteOutlined,
  LoadingOutlined,
  PlusOutlined,
  StopOutlined,
  VideoCameraOutlined
} from '@ant-design/icons'
import { assetUrl } from '~/utils/asset-url'
import { GENERATING_CENTER_ICON_URL as generatingCenterIcon } from '~/utils/generating-center-icon'
import listNorRaw from '~/assets/img/icon/list-nor.svg'
import listSelRaw from '~/assets/img/icon/list-sel.svg'
import cardNorRaw from '~/assets/img/icon/card-nor.svg'
import cardSelRaw from '~/assets/img/icon/card-sel.svg'
import emptyFjRaw from '~/assets/img/icon/empty-fj.svg'
import type { StoryboardVideoPanel, StoryboardPanel } from '~/types'
import { useCreationStore } from '~/stores/creation'
import { useRouteLike, getRouteLikeSnapshot } from '~/composables/use-route-like'
import { createFlowShellContext } from '~/utils/create-flow-injection'
import { useStoryboardWorkbenchMutations } from '~/composables/use-storyboard-workbench-mutations'
import {
  isStoryboardVideoModalRestoreFollowing,
  activeStoryboardVideoModalOwnedFollowIds
} from '~/composables/use-storyboard-video-batch-generate'
import { suspendTaskSseFollow } from '~/composables/use-task-sse-follow'
import { findStoryboardVideoGenTaskInScopes } from '~/composables/use-creation-store-hydration'
import { modalGenSessionScopeFromStore } from '~/utils/modal-gen-session-scope'
import {
  markStoryboardVideoModalUserDismissed,
  readStoryboardVideoModalGenSession
} from '~/utils/storyboard-video-modal-gen-session'
import {
  consumeCreateFlowStepModalIntent,
  peekCreateFlowStepModalIntent,
  requestCreateFlowStepModal,
  requestStoryboardImageStepModal,
} from '~/utils/create-flow-step-modal-intent'
import { useCreateFlowStepModalIntent } from '~/hooks/use-create-flow-step-modal-intent'
import {
  hasPersistedStoryboardScriptBatchGenWork,
  hasPersistedStoryboardVideoBatchGenWork
} from '~/utils/storyboard-list-bootstrap'
import { createDefaultVideoPanel } from '~/composables/use-create-flow-storyboard-sync'
import { resolveStoryboardListDisplayTitle } from '~/utils/storyboard-panel-title'
import { ONBOARDING_PREPARE_ANCHOR_EVENT } from '~/utils/onboarding-dom'
import { useOnboardingPrepareFlags } from '~/utils/onboarding-prepare-anchor'
import { formatTaskEtaText } from '~/utils/task-sse-progress-text'
import {
  resolveStoryboardDesignProgressCounts,
  skipsStoryboardImageGeneration
} from '~/utils/creation-mode-ui-rules'
import StoryboardToolbarOpsDropdown, {
  type StoryboardOpsMenuItem
} from '~/components/steps/storyboard-toolbar-ops-dropdown'
import type { EditStoryboardVideoModalScene } from '~/components/steps/edit-storyboard-video-modal'
import { AsyncModalLoading } from '~/components/common/async-modal-loading'
import { EditStoryboardVideoModalLazy, preloadStoryboardVideoEditorWhenIdle } from '~/components/steps/heavy-editor-modal-loaders'
import BatchGenerateStoryboardModal from '~/components/steps/batch-generate-storyboard-modal'
import { getPanelStoryboardVideo } from './storyboard-video-view-shared'
import StoryboardVideoCardView from './storyboard-video-card-view'
import StoryboardVideoListView from './storyboard-video-list-view'
import { StoryboardSoundtrackModal, type StoryboardSoundtrackSource } from './storyboard-soundtrack-modal'
import { useStoryboardVideoPanelOps } from './use-storyboard-video-panel-ops'
import { useStoryboardVideoPlayback } from './use-storyboard-video-playback'
import { useStoryboardVideoStepRestore } from './use-storyboard-video-step-restore'
import { useStoryboardVideoBatchActions } from './use-storyboard-video-batch-actions'
import './storyboard-video.css'

const listNorIcon = assetUrl(listNorRaw)
const listSelIcon = assetUrl(listSelRaw)
const cardNorIcon = assetUrl(cardNorRaw)
const cardSelIcon = assetUrl(cardSelRaw)
const emptyFjIcon = assetUrl(emptyFjRaw)

export interface StoryboardVideoProps {
  description: string
  value: StoryboardVideoPanel[]
  storyboardScriptPanels?: Array<{ id: string; title: string; [key: string]: any }>
  onChange: (value: StoryboardVideoPanel[]) => void
  onGoStep: (stepIndex: number) => void
  onJumpToStoryboardScript: (panelIndex: number) => void
}

export function StoryboardVideo({
  description: _description,
  value,
  storyboardScriptPanels,
  onChange,
  onGoStep,
  onJumpToStoryboardScript
}: StoryboardVideoProps) {
  useEffect(() => preloadStoryboardVideoEditorWhenIdle(), [])
  const route = useRouteLike()
  const createFlowShell = useContext(createFlowShellContext)
  const wb = useStoryboardWorkbenchMutations()

  const storyboardListLoading = createFlowShell?.storyboardListLoading ?? false
  const storyboardListSyncReady = createFlowShell?.storyboardListSyncReady ?? true

  const isGeneratingVideo = useCreationStore((s) => s.isGeneratingStoryboardVideo)
  const isSyncGeneratingStoryboard = useCreationStore((s) => s.isGeneratingStoryboard)
  const storyboardGenerationError = useCreationStore((s) => s.storyboardGenerationError)
  const storyboardGenerationProgress = useCreationStore((s) => s.storyboardGenerationProgress)
  const videoBatchProgress = useCreationStore((s) => s.storyboardVideoBatchProgress)
  const promptTid = useCreationStore((s) => s.storyboardVideoBatchActivePromptTaskId)
  void promptTid
  const videoTid = useCreationStore((s) => s.storyboardVideoBatchActiveVideoTaskId)
  void videoTid
  const batchTargetIds = useCreationStore((s) => s.storyboardVideoBatchTargetStoryboardIds)
  void batchTargetIds
  const panelVideoGenStatusById = useCreationStore(
    (s) => s.storyboardPanelVideoGenStatusByStoryboardId
  )
  void panelVideoGenStatusById
  const panelVideoGenErrorById = useCreationStore(
    (s) => s.storyboardPanelVideoGenErrorByStoryboardId
  )
  void panelVideoGenErrorById
  const step4PlusLiveGenByScope = useCreationStore((s) => s.step4PlusLiveGenByScope)
  void step4PlusLiveGenByScope
  const isHydrated = useCreationStore((s) => s.isHydrated)
  const currentProjectId = useCreationStore((s) => s.currentProjectId)
  const currentEpisodeId = useCreationStore((s) => s.currentEpisodeId)
  const [soundtrack, setSoundtrack] = useState<StoryboardSoundtrackSource>()
  const creationMode = useCreationStore((s) => s.formData.globalSetting?.creationMode)
  const sbvOnboardingShowToolbar = useOnboardingPrepareFlags((s) => s.sbvOnboardingShowToolbar)

  const [viewMode, setViewMode] = useState<'list' | 'card'>('list')
  const [batchGenerateVideoModalOpen, setBatchGenerateVideoModalOpen] = useState(false)
  const [batchDeleteModalOpen, setBatchDeleteModalOpen] = useState(false)
  const [toolbarOpsOpen, setToolbarOpsOpen] = useState(false)
  const [isVideoModalOpen, setIsVideoModalOpen] = useState(false)
  const [currentPanelIndex, setCurrentPanelIndex] = useState(-1)
  const [isVideoDragging, setIsVideoDragging] = useState(false)
  const [activeInsertSlot, setActiveInsertSlot] = useState<number | null>(null)

  const rootRef = useRef<HTMLDivElement | null>(null)
  const listRef = useRef<HTMLDivElement | null>(null)
  const bottomAddBarRef = useRef<HTMLDivElement | null>(null)
  const insertLeaveTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const batchVideoSubmittingRef = useRef(false)
  const suppressEmptyResyncFromScriptRef = useRef(false)
  const isVideoModalOpenRef = useRef(isVideoModalOpen)
  isVideoModalOpenRef.current = isVideoModalOpen

  const panels = useMemo(() => value || [], [value])
  const scriptPanels = useMemo(
    () => (storyboardScriptPanels || []) as StoryboardPanel[],
    [storyboardScriptPanels]
  )

  const panelsRef = useRef(panels)
  panelsRef.current = panels
  const scriptPanelsRef = useRef(scriptPanels)
  scriptPanelsRef.current = scriptPanels
  const onChangeRef = useRef(onChange)
  onChangeRef.current = onChange

  const listInteractive = true

  function resolvePanelStoryboardId(index: number): number | null {
    const sp = scriptPanelsRef.current[index]
    if (sp) {
      const sid = wb.parseServerStoryboardId(sp.id)
      if (sid != null) return sid
    }
    const storePanels = useCreationStore.getState().formData.storyboardScript
      .panels as StoryboardPanel[]
    const storeSp = storePanels[index]
    return storeSp ? wb.parseServerStoryboardId(storeSp.id) : null
  }

  const panelOps = useStoryboardVideoPanelOps({
    panelsRef,
    scriptPanelsRef,
    onChangeRef,
    resolvePanelStoryboardId,
    suppressEmptyResyncFromScriptRef,
    rootRef,
    listRef,
    bottomAddBarRef
  })

  const playback = useStoryboardVideoPlayback({ panelsRef })

  function openEditVideoModal(index: number) {
    setCurrentPanelIndex(index)
    setIsVideoModalOpen(true)
  }

  const { videoBatchGen, pageDisposedRef, restoreStoryboardVideoBatchIfNeeded, mergeStoryboardVideoPanelUiFromStore } =
    useStoryboardVideoStepRestore({
      panelsRef,
      scriptPanelsRef,
      onChangeRef,
      batchVideoSubmittingRef,
      isVideoModalOpenRef,
      resolvePanelStoryboardId,
      openEditVideoModalAt: openEditVideoModal,
      reopenVideoModalAt: (index) => {
        setCurrentPanelIndex(index)
        setIsVideoModalOpen(true)
      },
      storyboardListSyncReady,
      isHydrated,
      currentProjectId,
      currentEpisodeId,
      routeProjectId: route.query.projectId,
      routeEpisodeId: route.query.episodeId,
      panelsLength: panels.length,
      scriptPanelsLength: scriptPanels.length
    })

  function hasOngoingStoryboardVideoGenWork(): boolean {
    const store = useCreationStore.getState()
    const routeSnap = getRouteLikeSnapshot()
    if (!storyboardListSyncReady) {
      if (hasPersistedStoryboardScriptBatchGenWork(store, routeSnap)) return true
      if (hasPersistedStoryboardVideoBatchGenWork(store, routeSnap)) return true
      return false
    }
    if (store.isGeneratingStoryboard) return true
    if (store.isGeneratingStoryboardVideo) return true
    const promptTaskId = Number(store.storyboardVideoBatchActivePromptTaskId)
    if (Number.isFinite(promptTaskId) && promptTaskId > 0) return true
    const videoTaskId = Number(store.storyboardVideoBatchActiveVideoTaskId)
    return Number.isFinite(videoTaskId) && videoTaskId > 0
  }

  const showStoryboardVideoBootstrapMask =
    (storyboardListLoading || !storyboardListSyncReady) && !hasOngoingStoryboardVideoGenWork()

  function displayPanelTitle(panel: StoryboardVideoPanel, index: number): string {
    return resolveStoryboardListDisplayTitle(panel.title, index, 'video')
  }

  const canAutoGenerateVideo = (() => {
    const list = storyboardScriptPanels || []
    if (list.length === 0) return false
    if (skipsStoryboardImageGeneration(creationMode)) {
      return true
    }
    const hasImageOrRef = (p: any) => {
      const hasImage = p.images && Array.isArray(p.images) && p.images.length > 0
      const hasRef =
        (p.referenceImage && (p.referenceImage.url || p.referenceImage.thumbnail)) ||
        (p.referenceImages && Array.isArray(p.referenceImages) && p.referenceImages.length > 0)
      return hasImage || hasRef
    }
    return list.some(hasImageOrRef)
  })()

  const batchVideoDisabledTooltip = (() => {
    if (canAutoGenerateVideo) {
      return panels.length === 0 ? '暂无分镜视频' : ''
    }
    if (skipsStoryboardImageGeneration(creationMode)) {
      return '暂无分镜视频'
    }
    return '需先有分镜图或参考图（至少一条）'
  })()

  const canAutoGenerateVideoRef = useRef(canAutoGenerateVideo)
  canAutoGenerateVideoRef.current = canAutoGenerateVideo
  const batchVideoDisabledTooltipRef = useRef(batchVideoDisabledTooltip)
  batchVideoDisabledTooltipRef.current = batchVideoDisabledTooltip

  const batchActions = useStoryboardVideoBatchActions({
    videoBatchGen,
    pageDisposedRef,
    panelsRef,
    scriptPanelsRef,
    onChangeRef,
    batchVideoSubmittingRef,
    canAutoGenerateVideoRef,
    batchVideoDisabledTooltipRef,
    mergeStoryboardVideoPanelUiFromStore
  })
  const batchVideoSubmitting = batchActions.batchVideoSubmitting

  const showScriptSyncGeneratingView =
    (isSyncGeneratingStoryboard && panels.length === 0 && !storyboardGenerationError) ||
    (!storyboardListSyncReady &&
      hasPersistedStoryboardScriptBatchGenWork(useCreationStore.getState(), getRouteLikeSnapshot()))
  const showStoryboardVideoEmptyState =
    !showScriptSyncGeneratingView && !showStoryboardVideoBootstrapMask && panels.length === 0
  const syncGenerationPercent = (() => {
    const total = Number(storyboardGenerationProgress.total || 0)
    const completed = Number(storyboardGenerationProgress.completed || 0)
    if (total <= 0) return 0
    const percent = Math.round((completed / total) * 100)
    return Math.min(100, Math.max(0, percent))
  })()

  const scriptSig = scriptPanels.map((p) => p.id).join('\u0000')
  useEffect(() => {
    if (scriptPanels.length <= 0 || panels.length > 0) return
    if (suppressEmptyResyncFromScriptRef.current) return
    const next: StoryboardVideoPanel[] = scriptPanelsRef.current.map((p, i) =>
      createDefaultVideoPanel(p as StoryboardPanel, i)
    )
    onChangeRef.current(next)

  }, [scriptPanels.length, scriptSig, panels.length])

  const videoScenes = useMemo((): EditStoryboardVideoModalScene[] => {
    const list = scriptPanels
    return panels.map((panel, i) => {
      const byIndex = list[i]
      const sid = Number(byIndex?.id)
      const sp =
        Number.isFinite(sid) && sid > 0
          ? list.find((s) => Number(s.id) === sid) || byIndex
          : byIndex
      return {
        name: panel.title,
        videos: Array.isArray(panel.videos) ? panel.videos.map((v) => ({ ...v })) : [],
        scriptContent: sp?.scriptContent ?? '',
        scriptPanelTitle: sp?.title ?? panel.title,
        storyboardId: Number.isFinite(Number(sp?.id)) ? Number(sp?.id) : undefined,
        storyboardImages: Array.isArray(sp?.images) ? sp.images.map((img: any) => ({ ...img })) : []
      }
    })

  }, [panels, scriptPanels])

  const videoCompletedCount = panels.filter((p) => getPanelStoryboardVideo(p)).length
  const videoProgress = resolveStoryboardDesignProgressCounts(
    creationMode,
    panels.length,
    videoCompletedCount
  )
  const progressText = (() => {
    if (isGeneratingVideo && videoBatchProgress.total > 0) {
      const etaText = formatTaskEtaText(videoBatchProgress.eta)
      const countText = `${videoBatchProgress.completed}/${videoBatchProgress.total}`
      return etaText ? `${countText} · ${etaText}` : countText
    }
    return `${videoProgress.completed}/${videoProgress.total}`
  })()

  function panelVideoGenerateError(
    panel: StoryboardVideoPanel,
    index: number
  ): string | undefined {
    const mainVideo = getPanelStoryboardVideo(panel)
    if (mainVideo && String(mainVideo.url ?? '').trim()) return undefined

    const sid = resolvePanelStoryboardId(index)
    if (sid == null) return undefined
    const key = String(sid)
    const store = useCreationStore.getState()
    const batchTargets = store.storyboardVideoBatchTargetStoryboardIds
    const isBatchActive =
      store.isGeneratingStoryboardVideo ||
      store.storyboardVideoBatchActivePromptTaskId != null ||
      store.storyboardVideoBatchActiveVideoTaskId != null
    if (batchTargets.length > 0 && isBatchActive && !store.isStoryboardVideoBatchTarget(sid)) {
      return undefined
    }
    const storeErr = String(store.storyboardPanelVideoGenErrorByStoryboardId[key] ?? '').trim()
    if (storeErr) return storeErr
    if (store.storyboardPanelVideoGenStatusByStoryboardId[key] === 'failed') {
      return '视频生成失败'
    }
    return undefined
  }

  function isPanelVideoGenerating(_panel: StoryboardVideoPanel, index: number): boolean {
    const sid = resolvePanelStoryboardId(index)
    if (sid == null) return false

    const store = useCreationStore.getState()
    const scopeKey = store.step3GenVisualScopeKey()
    const modalTask =
      store.step4PlusLiveGenByScope[scopeKey]?.storyboardVideoGenTasksByStoryboardId?.[String(sid)]
    const isBatchActive =
      store.isGeneratingStoryboardVideo ||
      store.storyboardVideoBatchActivePromptTaskId != null ||
      store.storyboardVideoBatchActiveVideoTaskId != null

    if ((modalTask || isStoryboardVideoModalRestoreFollowing(sid)) && !isBatchActive) {
      return false
    }

    if (
      store.storyboardVideoBatchTargetStoryboardIds.length > 0 &&
      isBatchActive &&
      !store.isStoryboardVideoBatchTarget(sid)
    ) {
      return false
    }

    return store.storyboardPanelVideoGenStatusByStoryboardId[String(sid)] === 'generating'
  }

  const batchVideoGenerateLabel = videoCompletedCount > 0 ? '批量生成分镜视频' : '批量生成分镜视频'

  const videoToolbarOpsItems: StoryboardOpsMenuItem[] = [
    {
      key: 'batch-video',
      label: batchVideoGenerateLabel,
      icon: VideoCameraOutlined,
      onboardingAnchor: 'sbv-batch-video',
      disabled: !canAutoGenerateVideo || panels.length === 0 || isGeneratingVideo,
      disabledTooltip: batchVideoDisabledTooltip || undefined
    },
    {
      key: 'batch-delete',
      label: '批量删除分镜视频',
      icon: DeleteOutlined,
      danger: true,
      disabled: panels.length === 0 || panelOps.batchDeleteSubmitting
    }
  ]

  function handleVideoToolbarOpsSelect(key: string) {
    if (key === 'batch-video') {
      openBatchGenerateVideoModal()
      return
    }
    if (key === 'batch-delete') {
      setBatchDeleteModalOpen(true)
    }
  }

  function openBatchGenerateVideoModal() {
    if (!canAutoGenerateVideo || panels.length === 0) {
      message.warning(batchVideoDisabledTooltip || '暂无分镜视频')
      return
    }
    setBatchGenerateVideoModalOpen(true)
  }

  function jumpToScriptWithImageModal(index: number) {
    requestStoryboardImageStepModal(creationMode, index)
    onGoStep(3)
  }

  function jumpToDubbingWithModal(index: number) {
    requestCreateFlowStepModal('storyboard-dubbing', index)
    onGoStep(5)
  }

  function tryConsumeStepModalIntent() {
    if (pageDisposedRef.current) return
    const pending = peekCreateFlowStepModalIntent()
    if (!pending || pending.kind !== 'storyboard-video') return
    if (pending.panelIndex < 0 || pending.panelIndex >= panelsRef.current.length) return
    const index = consumeCreateFlowStepModalIntent('storyboard-video')
    if (index == null) return
    setViewMode('list')
    setTimeout(() => {
      if (pageDisposedRef.current) return
      openEditVideoModal(index)
    }, 0)
  }

  const modalIntentToken = useCreateFlowStepModalIntent()?.token ?? null
  useEffect(() => {
    queueMicrotask(tryConsumeStepModalIntent)
  }, [panels.length, modalIntentToken])

  const prevVideoModalOpenRef = useRef(isVideoModalOpen)
  useEffect(() => {
    const wasOpen = prevVideoModalOpenRef.current
    prevVideoModalOpenRef.current = isVideoModalOpen
    if (!wasOpen || isVideoModalOpen) return
    const store = useCreationStore.getState()
    const sessionScope = modalGenSessionScopeFromStore(store)
    const session = readStoryboardVideoModalGenSession(sessionScope)
    const sid =
      session?.storyboardId ??
      (currentPanelIndex >= 0 ? resolvePanelStoryboardId(currentPanelIndex) : null)
    if (sid != null && Number(sid) > 0) {
      const n = Number(sid)
      markStoryboardVideoModalUserDismissed(n, sessionScope)
      activeStoryboardVideoModalOwnedFollowIds.delete(n)
      const snap = findStoryboardVideoGenTaskInScopes(store, n, getRouteLikeSnapshot())
      const tid = Number(snap?.taskId)
      if (Number.isFinite(tid) && tid > 0) suspendTaskSseFollow(tid)
    }
    setTimeout(() => {
      void restoreStoryboardVideoBatchIfNeeded()
    }, 0)
  }, [isVideoModalOpen])

  function handleVideoUpdate(sceneIndex: number, data: any) {
    panelOps.handleVideoUpdate(sceneIndex, data)
  }

  function handleJumpToStoryboardScript(panelIndex: number) {
    setIsVideoModalOpen(false)
    onJumpToStoryboardScript(panelIndex)
    onGoStep(3)
  }

  function onInsertSlotEnter(idx: number) {
    if (insertLeaveTimerRef.current) {
      clearTimeout(insertLeaveTimerRef.current)
      insertLeaveTimerRef.current = null
    }
    setActiveInsertSlot(idx)
  }

  function onInsertSlotLeave() {
    insertLeaveTimerRef.current = setTimeout(() => {
      setActiveInsertSlot(null)
      insertLeaveTimerRef.current = null
    }, 180)
  }

  function clearInsertSlotImmediate() {
    if (insertLeaveTimerRef.current) {
      clearTimeout(insertLeaveTimerRef.current)
      insertLeaveTimerRef.current = null
    }
    setActiveInsertSlot(null)
  }

  async function insertBlankPanelAt(atIndex: number) {
    const inserted = await panelOps.insertBlankPanelAt(atIndex)
    if (inserted) clearInsertSlotImmediate()
  }

  function handleOnboardingPrepareAnchor(e: Event) {
    const anchor = (e as CustomEvent<{ anchor?: string }>).detail?.anchor
    if (anchor === 'sbv-batch-video') {
      setToolbarOpsOpen(true)
      return
    }
    if (anchor === 'sbv-close-dropdown') {
      setToolbarOpsOpen(false)
    }
  }

  useEffect(() => {
    window.addEventListener(
      ONBOARDING_PREPARE_ANCHOR_EVENT,
      handleOnboardingPrepareAnchor as EventListener
    )
    return () => {
      window.removeEventListener(
        ONBOARDING_PREPARE_ANCHOR_EVENT,
        handleOnboardingPrepareAnchor as EventListener
      )
      if (insertLeaveTimerRef.current) {
        clearTimeout(insertLeaveTimerRef.current)
        insertLeaveTimerRef.current = null
      }
    }

  }, [])

  const sharedViewProps = {
    panels,
    displayPanelTitle,
    isPanelVideoGenerating,
    panelVideoGenerateError,
    editingId: panelOps.editingId,
    editingTitle: panelOps.editingTitle,
    onEditingTitleChange: panelOps.setEditingTitle,
    onStartEditTitle: panelOps.startEditTitle,
    onFinishEditTitle: (panel: StoryboardVideoPanel) =>
      void panelOps.finishEditTitle(panel, panelOps.editingTitle),
    onCancelEditTitle: panelOps.cancelEditTitle,
    onOpenEditVideoModal: openEditVideoModal,
    onCopyPanel: (index: number) => void panelOps.handleCopyPanel(index),
    onRemovePanel: panelOps.removePanel,
    onJumpToScriptWithImageModal: jumpToScriptWithImageModal,
    onJumpToDubbingWithModal: jumpToDubbingWithModal,
    onOpenSoundtrack: (index: number) => {
      const panel = panels[index]
      const source = getPanelStoryboardVideo(panel)
      if (!currentProjectId || !source?.url || !/^\d+$/.test(String(source.id))) {
        message.info('请先选择已保存的分镜视频')
        return
      }
      setSoundtrack({ projectId: String(currentProjectId), episodeId: String(currentEpisodeId ?? 0),
        storyboardId: String(panel.id), sourceRecordId: String(source.id), url: source.url })
    },
    onRegeneratePanel: (index: number) => void batchActions.regeneratePanel(index),
    resolveRegeneratePanelBillingRequest: batchActions.resolveRegeneratePanelBillingRequest,
    onCancelStoryboardVideo: (index: number) => void panelOps.handleCancelStoryboardVideo(index),
    onPreviewStoryboardVideo: panelOps.handlePreviewStoryboardVideo,
    onDownloadStoryboardVideo: panelOps.handleDownloadStoryboardVideo,
    playingPanelIndex: playback.playingPanelIndex,
    panelVideoMediaReady: playback.panelVideoMediaReady,
    setPanelVideoRef: playback.setPanelVideoRef,
    onMarkPanelVideoMediaReady: playback.markPanelVideoMediaReady,
    onPanelVideoEnded: playback.onPanelVideoEnded,
    onPanelVideoPause: playback.onPanelVideoPause,
    onPlayPanelVideo: playback.handlePlayPanelVideo,
    onFullscreenPanelVideo: (index: number) => void playback.handleFullscreenPanelVideo(index)
  }

  return (
    <div
      ref={rootRef}
      className="storyboard-video create-step-storyboard-video storyboard-step"
      data-onboarding="video-panel-list"
    >
      {soundtrack && <StoryboardSoundtrackModal source={soundtrack} onClose={() => setSoundtrack(undefined)} />}
      <div className="storyboard-toolbar">
        <div className="storyboard-toolbar-left">
          <HomeSegmented value={viewMode} onChange={setViewMode} ariaLabel="展示方式" className="flow-segmented flow-segmented--dim storyboard-view-toggle" options={[
  {value:'list',label:<><FlowActionIcon src={viewMode === 'list' ? listSelIcon : listNorIcon} /><span>列表</span></>},
  {value:'card',label:<><FlowActionIcon src={viewMode === 'card' ? cardSelIcon : cardNorIcon} /><span>卡片</span></>}
]} />
          <div className="storyboard-progress">
            <span>视频完成进度：{progressText}</span>
            {isGeneratingVideo || isSyncGeneratingStoryboard ? (
              <LoadingOutlined className="storyboard-progress-loading" spin />
            ) : null}
          </div>
        </div>
        <div className="storyboard-toolbar-right">
          <Button
            size="small"
            className="storyboard-action-btn"
            disabled={isGeneratingVideo}
            onClick={() => void panelOps.addPanel()}
            icon={<PlusOutlined />}
          >
            添加分镜视频
          </Button>
          <Tooltip title={batchVideoDisabledTooltip}>
            <span className="storyboard-tooltip-wrap">
              {!isGeneratingVideo || sbvOnboardingShowToolbar ? (
                <StoryboardToolbarOpsDropdown
                  open={toolbarOpsOpen}
                  onOpenChange={setToolbarOpsOpen}
                  data-onboarding="btn-batch-generate"
                  items={videoToolbarOpsItems}
                  loading={batchVideoSubmitting || panelOps.batchDeleteSubmitting}
                  disabled={!canAutoGenerateVideo && panels.length === 0}
                  onSelect={handleVideoToolbarOpsSelect}
                />
              ) : (
                <Button
                  size="small"
                  danger
                  className="storyboard-action-btn"
                  onClick={() => void batchActions.stopVideoGeneration()}
                  icon={<StopOutlined />}
                >
                  停止生成
                </Button>
              )}
            </span>
          </Tooltip>
        </div>
      </div>

      <div
        className={`storyboard-step-shell storyboard-video-empty${
          panels.length > 0 ? ' storyboard-step-shell--has-list' : ''
        }${showStoryboardVideoBootstrapMask ? ' storyboard-step-shell--bootstrap-pending' : ''}`}
      >
        {showStoryboardVideoBootstrapMask ? (
          <div
            className="storyboard-list-bootstrap-mask"
            role="status"
            aria-live="polite"
            aria-busy="true"
          >
            <LoadingOutlined spin className="storyboard-list-bootstrap-mask__icon flow-generation-spinner" />
            <p className="storyboard-list-bootstrap-mask__text">正在同步分镜视频列表…</p>
          </div>
        ) : null}
        {showScriptSyncGeneratingView ? (
          <div className="storyboard-generating-view">
            <div className="storyboard-generating-center" role="status">
              <img src={generatingCenterIcon} alt="" className="storyboard-generating-center-icon" />
              <div className="storyboard-generating-center-title">
                正在把剧本进行一格一格分镜拆解...
              </div>
              <div className="storyboard-generating-center-progress">
                提取中（{syncGenerationPercent}%）
              </div>
            </div>
          </div>
        ) : showStoryboardVideoEmptyState ? (
          <div className="storyboard-empty-content">
            <div className="storyboard-empty-inner">
              <div className="storyboard-empty-icon-wrap">
                <img src={emptyFjIcon} alt="" />
              </div>
              <p className="storyboard-empty-title">暂无分镜视频</p>
              <Button
                className="storyboard-empty-add-btn"
                size="small"
                onClick={() => void panelOps.addPanel()}
              >
                <div className="text-gradient">添加分镜视频</div>
              </Button>
            </div>
          </div>
        ) : viewMode === 'card' ? (
          <StoryboardVideoCardView {...sharedViewProps} />
        ) : (
          <StoryboardVideoListView
            {...sharedViewProps}
            listInteractive={listInteractive}
            isVideoDragging={isVideoDragging}
            onDragStart={() => setIsVideoDragging(true)}
            onDragEnd={() => setIsVideoDragging(false)}
            onListDragChange={(from, to) => void panelOps.onVideoListDragChange(from, to)}
            activeInsertSlot={activeInsertSlot}
            onInsertSlotEnter={onInsertSlotEnter}
            onInsertSlotLeave={onInsertSlotLeave}
            onClearInsertSlotImmediate={clearInsertSlotImmediate}
            onInsertBlankPanelAt={(atIndex) => void insertBlankPanelAt(atIndex)}
            onAddPanel={() => void panelOps.addPanel()}
            listRef={listRef}
            bottomAddBarRef={bottomAddBarRef}
          />
        )}
      </div>

      {isVideoModalOpen && currentPanelIndex >= 0 ? (
        <Suspense fallback={<AsyncModalLoading />}>
          <EditStoryboardVideoModalLazy
          key={`storyboard-video-${panels[currentPanelIndex]?.id ?? currentPanelIndex}`}
          open={isVideoModalOpen}
          sceneIndex={currentPanelIndex}
          editorScopeKey={`storyboard-video-${panels[currentPanelIndex]?.id ?? currentPanelIndex}`}
          scenes={videoScenes}
          onOpenChange={setIsVideoModalOpen}
          onUpdate={handleVideoUpdate}
          onJumpToStoryboardScript={handleJumpToStoryboardScript}
          />
        </Suspense>
      ) : null}
      {batchGenerateVideoModalOpen ? (
        <BatchGenerateStoryboardModal
          open={batchGenerateVideoModalOpen}
          onOpenChange={setBatchGenerateVideoModalOpen}
          mode="video"
          title={batchVideoGenerateLabel}
          panels={scriptPanels}
          videoPanels={panels}
          onConfirm={(payload) => void batchActions.handleBatchGenerateVideoConfirm(payload)}
        />
      ) : null}
      {batchDeleteModalOpen ? (
        <BatchGenerateStoryboardModal
          open={batchDeleteModalOpen}
          action="delete"
          mode="video"
          title="批量删除分镜视频"
          panels={scriptPanels}
          videoPanels={panels}
          onOpenChange={setBatchDeleteModalOpen}
          onConfirm={(payload) =>
            panelOps.handleBatchDeleteVideoPanels(payload.selectedStoryboardIds)
          }
        />
      ) : null}
    </div>
  )
}

export default StoryboardVideo
