'use client'


import { useContext, useEffect, useRef } from 'react'
import { LoadingOutlined } from '@ant-design/icons'
import { GENERATING_CENTER_ICON_URL } from '~/utils/generating-center-icon'
import { Button, message } from 'antd'
import { useCreationStore } from '~/stores/creation'
import { useRouteLike } from '~/hooks/use-route-like'
import { useCreateFlowScopeChangedResume } from '~/hooks/use-create-flow-live-gen-resume'
import { createFlowShellContext } from '~/utils/create-flow-injection'
import { ONBOARDING_PREPARE_ANCHOR_EVENT } from '~/utils/onboarding-dom'
import { routePathToCreationStep } from '~/utils/create-flow-routes'
import {
  clearStudioFlowRpsAssetIntent,
  readStudioFlowRpsAssetIntent,
  resolveStudioFlowRpsAssetIndex
} from '~/utils/studio/studio-flow-entity-editor'
import type { RouteLikeLocation } from '~/types/route-like'
import { useScpState } from './use-scp-state'
import { useScpDerived } from './use-scp-derived'
import { useScpRpsOps } from './use-scp-rps-ops'
import { useScpAssetLoad } from './use-scp-asset-load'
import { useScpGenStatus } from './use-scp-gen-status'
import { useScpGenStatusSync } from './use-scp-gen-status-sync'
import { useScpTaskProgress } from './use-scp-task-progress'
import { useScpTaskHydrate } from './use-scp-task-hydrate'
import { useScpSubmitFields } from './use-scp-submit-fields'
import { useScpSettingCard } from './use-scp-setting-card'
import { useScpFinalizers } from './use-scp-finalizers'
import { useScpTaskFollow } from './use-scp-task-follow'
import { useScpTaskRestore } from './use-scp-task-restore'
import { useScpModalSseSync } from './use-scp-modal-sse-sync'
import { useScpBootstrap } from './use-scp-bootstrap'
import { useScpGenerateActions } from './use-scp-generate-actions'
import { useScpSceneCrud } from './use-scp-scene-crud'
import { useScpCharacterCrud } from './use-scp-character-crud'
import { useScpCharacterImages } from './use-scp-character-images'
import { useScpPropCrud } from './use-scp-prop-crud'
import { useScpPropImages } from './use-scp-prop-images'
import { preloadEditSceneImageModalWhenIdle } from './edit-scene-image-modal-loader'
import {
  FORM_CARD_BATCH_SETTLED_EVENT,
  FORM_IMAGE_TASK_SETTLED_EVENT,
  SCP_ACTIVE_TAB_SESSION_PREFIX,
  type ResolvedSceneCharacterPropProps,
  type SceneCharacterPropProps,
  type ScpCtx
} from './types'
import { scpEmptyAssetIconUrl } from './scp-icons'
import { ScpTopbarView } from './scp-topbar-view'
import { ScpSceneListView } from './scp-scene-list-view'
import { ScpCharacterListView } from './scp-character-list-view'
import { ScpPropListView } from './scp-prop-list-view'
import { ScpModalsView } from './scp-modals-view'
import './scene-character-prop.css'
import './scene-character-prop-cards.css'
import './scene-character-prop-forms.css'

export function SceneCharacterProp(rawProps: SceneCharacterPropProps) {
  const props: ResolvedSceneCharacterPropProps = {
    ...rawProps,
    isExtracting: rawProps.isExtracting ?? false,
    extractingStage: rawProps.extractingStage ?? 'scene'
  }

  const route = useRouteLike()
  const shell = useContext(createFlowShellContext)

  const propsRef = useRef(props)
  propsRef.current = props
  const routeRef = useRef<RouteLikeLocation>(route)
  routeRef.current = route
  const shellRef = useRef(shell)
  shellRef.current = shell

  const ctx = useRef({} as ScpCtx).current
  const { mirroredState, instance } = useScpState()
  const baseInstalledRef = useRef(false)
  if (!baseInstalledRef.current) {
    baseInstalledRef.current = true
    Object.assign(ctx, instance)
    ctx.props = () => propsRef.current
    ctx.route = () => routeRef.current
    ctx.store = () => useCreationStore.getState()
    ctx.createFlowShell = () => shellRef.current
    ctx.patchStore = (partial) => useCreationStore.setState(partial)
    ctx.emitUpdateModelValue = (v) => propsRef.current.onModelValueChange(v)
    ctx.emitStopExtract = () => propsRef.current.onStopExtract()
    ctx.emitOpenExtractModal = (scope) => propsRef.current.onOpenExtractModal(scope)
  }
  Object.assign(ctx, mirroredState)
  Object.assign(ctx, useScpDerived(ctx))
  Object.assign(ctx, useScpRpsOps(ctx))
  Object.assign(ctx, useScpAssetLoad(ctx))
  Object.assign(ctx, useScpGenStatus(ctx))
  Object.assign(ctx, useScpGenStatusSync(ctx))
  Object.assign(ctx, useScpTaskProgress(ctx))
  Object.assign(ctx, useScpTaskHydrate(ctx))
  Object.assign(ctx, useScpSubmitFields(ctx))
  Object.assign(ctx, useScpSettingCard(ctx))
  Object.assign(ctx, useScpFinalizers(ctx))
  Object.assign(ctx, useScpTaskFollow(ctx))
  Object.assign(ctx, useScpTaskRestore(ctx))
  Object.assign(ctx, useScpModalSseSync(ctx))
  Object.assign(ctx, useScpBootstrap(ctx))
  Object.assign(ctx, useScpGenerateActions(ctx))
  Object.assign(ctx, useScpSceneCrud(ctx))
  Object.assign(ctx, useScpCharacterCrud(ctx))
  Object.assign(ctx, useScpCharacterImages(ctx))
  Object.assign(ctx, useScpPropCrud(ctx))
  Object.assign(ctx, useScpPropImages(ctx))

  const scriptChangeLightBannerVisible = useCreationStore((s) => s.scriptChangeLightBannerVisible)
  const pendingExtractFormAssets = useCreationStore((s) => s.pendingExtractFormAssets)
  const extractingTaskProgress = useCreationStore((s) => s.extractingTaskProgress)
  const isExtractingAssetsStore = useCreationStore((s) => s.isExtractingAssets)
  const isGeneratingStep3VisualStore = useCreationStore((s) => s.isGeneratingStep3Visual)
  const storeSceneGenStatus = useCreationStore((s) => s.sceneGenerationStatus)
  const storeCharacterFormGenStatus = useCreationStore((s) => s.characterFormGenerationStatus)
  const storePropFormGenStatus = useCreationStore((s) => s.propFormGenerationStatus)
  const extractImageModelCodes = useCreationStore((s) => s.extractImageModelCodes)
  const step3GenVisualByScope = useCreationStore((s) => s.step3GenVisualByScope)
  const currentProjectId = useCreationStore((s) => s.currentProjectId)
  const currentEpisodeId = useCreationStore((s) => s.currentEpisodeId)
  const currentProjectType = useCreationStore((s) => s.currentProjectType)
  void pendingExtractFormAssets
  void extractingTaskProgress
  void isExtractingAssetsStore
  void isGeneratingStep3VisualStore
  void extractImageModelCodes
  void step3GenVisualByScope

  const mountedRef = useRef(false)

  useEffect(() => {
    const extracting = props.isExtracting
    const stage = props.extractingStage
    if (!extracting || !stage) return
    if (!ctx.activeTabBeforeExtractStart) {
      ctx.activeTabBeforeExtractStart = ctx.activeTab.get()
    }
    if (ctx.singleExtractTabLock) {
      ctx.activeTab.set(ctx.singleExtractTabLock)
      return
    }
    ctx.activeTab.set(stage)
  }, [props.isExtracting, props.extractingStage])

  useEffect(() => {
    if (!mountedRef.current) return
    const extracting = props.isExtracting
    const stages = props.extractingStages
    if (!extracting) return
    const lock = ctx.resolveSingleExtractTabLock(stages)
    if (lock) {
      ctx.singleExtractTabLock = lock
      ctx.activeTab.set(lock)
    } else {
      ctx.singleExtractTabLock = null
    }
  }, [props.isExtracting, props.extractingStages])

  const modelValueFingerprint = JSON.stringify(props.modelValue ?? null)
  useEffect(() => {
    const val = propsRef.current.modelValue
    ctx.localValue.set({
      characters: [...(val?.characters || [])],
      scenes: [...(val?.scenes || [])],
      props: [...(val?.props || [])]
    })
    const newScenesLength = ctx.localValue.get().scenes.length
    const newCharactersLength = ctx.localValue.get().characters.length
    const newPropsLength = ctx.localValue.get().props.length
    if (newScenesLength > 0) {
      const validManualScenes = new Set<number>(
        (ctx.store().manualScenes || []).filter((i) => i < newScenesLength)
      )
      ctx.manualScenes.set(validManualScenes)
    } else {
      ctx.manualScenes.set(new Set())
      ctx.sceneAssetIds.set({})
      ctx.sceneFormIdsByIndex.set({})
    }
    if (newCharactersLength > 0) {
      const validManualCharacters = new Set<number>(
        (ctx.store().manualCharacters || []).filter((i) => i < newCharactersLength)
      )
      ctx.manualCharacters.set(validManualCharacters)
    } else {
      ctx.manualCharacters.set(new Set())
      ctx.characterAssetIds.set({})
      ctx.characterFormIdsByIndex.set({})
    }
    if (newPropsLength > 0) {
      const validManualProps = new Set<number>(
        (ctx.store().manualProps || []).filter((i) => i < newPropsLength)
      )
      ctx.manualProps.set(validManualProps)
    } else {
      ctx.manualProps.set(new Set())
      ctx.propAssetIds.set({})
      ctx.propFormIdsByIndex.set({})
    }
  }, [modelValueFingerprint])

  useEffect(() => {
    if (!mountedRef.current) return
    ctx.scheduleProjectAssetBootstrap()
  }, [
    currentProjectId,
    currentEpisodeId,
    currentProjectType,
    route.query.projectId,
    route.query.id,
    route.query.workId,
    route.query.episodeId
  ])

  const prevIsExtractingRef = useRef<boolean | undefined>(undefined)
  useEffect(() => {
    const extracting = props.isExtracting
    const wasExtracting = prevIsExtractingRef.current
    prevIsExtractingRef.current = extracting
    if (extracting === true && wasExtracting !== true && !ctx.activeTabBeforeExtractStart) {
      ctx.activeTabBeforeExtractStart = ctx.activeTab.get()
    }
    if (wasExtracting === true && extracting === false) {
      const tabForRefresh =
        ctx.singleExtractTabLock ?? ctx.activeTabBeforeExtractStart ?? ctx.activeTab.get()
      ctx.singleExtractTabLock = null
      ctx.activeTabBeforeExtractStart = null
      if (tabForRefresh !== ctx.activeTab.get()) {
        ctx.suppressActiveTabAssetLoadOnce = true
        ctx.activeTab.set(tabForRefresh)
      }
      ctx.ensureFormsPlaceholdersForActiveTab()
      void ctx.loadPersonalAssetsForTab(tabForRefresh)
    }
  }, [props.isExtracting])

  const activeTabValue = ctx.activeTab.value
  useEffect(() => {
    if (!mountedRef.current) return
    const v = activeTabValue
    void (async () => {
      if (ctx.step3AssetBootstrapReady.get() && !ctx.props().isExtracting) {
        ctx.pauseStep3SseForInactiveTabs(v)
      }
      ctx.ensureFormsPlaceholdersForActiveTab()
      if (ctx.suppressActiveTabAssetLoadOnce) {
        ctx.suppressActiveTabAssetLoadOnce = false
      } else {
        await ctx.loadPersonalAssetsForTab(v)
      }
      if (ctx.step3AssetBootstrapReady.get()) {
        if (v === 'character') {
          await ctx.reconcileSettingCardGeneratingUiForOngoingTasks()
        }
        await ctx.syncStep3SseFollowForActiveTab(v)
      }
      const pid = ctx.store().currentProjectId
      if (pid != null && Number.isFinite(Number(pid)) && typeof window !== 'undefined') {
        try {
          window.sessionStorage.setItem(`${SCP_ACTIVE_TAB_SESSION_PREFIX}${Number(pid)}`, v)
        } catch {
        }
      }
    })()
    ctx.batchOpsDropdownOpen.set(false)
  }, [activeTabValue])

  useEffect(() => {
    if (!mountedRef.current) return
    ctx.syncLocalStep3GeneratingFromPinia()
  }, [storeSceneGenStatus, storeCharacterFormGenStatus, storePropFormGenStatus])

  const editModalOpenFlags = [
    ctx.showEditSceneImageModal.value,
    ctx.showEditCharacterImageModal.value,
    ctx.showEditCharacterFormImageModal.value,
    ctx.showEditPropImageModal.value,
    ctx.showEditPropFormImageModal.value
  ] as const
  const prevEditModalOpenFlagsRef = useRef<readonly boolean[] | null>(null)
  useEffect(() => {
    const prev = prevEditModalOpenFlagsRef.current
    prevEditModalOpenFlagsRef.current = editModalOpenFlags
    if (!prev) return
    for (let i = 0; i < editModalOpenFlags.length; i++) {
      const open = editModalOpenFlags[i]
      const wasOpen = prev[i]
      if (!wasOpen || open) continue
      setTimeout(() => {
        void ctx.restoreAndTrackOngoingTasks()
      }, 0)
    }
  }, editModalOpenFlags as unknown as unknown[])

  useEffect(() => {
    ctx.ensureCharacterPropFormsAndMigrateMainImages()
  }, [
    ctx.localValue.value.characters.length,
    ctx.localValue.value.props.length,
    ctx.characterImages.value,
    ctx.propImages.value
  ])

  useEffect(() => {
    if (!mountedRef.current) return
    if (ctx.syncingStep3ToStore) return
    ctx.syncStep3AssetsToCreationStore()
  }, [
    ctx.sceneImages.value,
    ctx.characterImages.value,
    ctx.propImages.value,
    ctx.characterForms.value,
    ctx.propForms.value,
    ctx.characterFormImages.value,
    ctx.propFormImages.value
  ])

  useEffect(() => {
    mountedRef.current = true
    ctx.assetPageMounted = true
    ctx.scheduleProjectAssetBootstrap()
    ctx.cancelEditSceneImageModalPreload = preloadEditSceneImageModalWhenIdle()
    const onTrack = (e: Event) => ctx.handleTrackTaskEvent(e)
    const onStop = (e: Event) => ctx.handleStopTaskEvent(e)
    const onResume = (e: Event) => ctx.handleResumeTaskEvent(e)
    const onFormCardSettled = (e: Event) => ctx.handleFormCardBatchSettledEvent(e)
    const onFormImageSettled = (e: Event) => ctx.handleFormImageTaskSettledFromModal(e)
    const onOnboardingAnchor = (e: Event) => ctx.handleOnboardingPrepareAnchor(e)
    window.addEventListener('create-flow-track-task', onTrack as EventListener)
    window.addEventListener('create-flow-stop-task', onStop as EventListener)
    window.addEventListener('create-flow-resume-task', onResume as EventListener)
    window.addEventListener(FORM_CARD_BATCH_SETTLED_EVENT, onFormCardSettled as EventListener)
    window.addEventListener(FORM_IMAGE_TASK_SETTLED_EVENT, onFormImageSettled as EventListener)
    window.addEventListener(ONBOARDING_PREPARE_ANCHOR_EVENT, onOnboardingAnchor as EventListener)
    ctx.deliverPendingCreateFlowTaskCommands()

    return () => {
      ctx.assetPageMounted = false
      ctx.cancelEditSceneImageModalPreload?.()
      ctx.cancelEditSceneImageModalPreload = null
      if (ctx.projectAssetBootstrapDebounceTimer) {
        clearTimeout(ctx.projectAssetBootstrapDebounceTimer)
        ctx.projectAssetBootstrapDebounceTimer = null
      }
      ctx.projectAssetBootstrapEpoch++
      ctx.stopOngoingTaskStreamForRouteContextChange()
      ctx.store().syncExtractUiToCurrentScope()
      ctx.stopVoicePreview()
      window.removeEventListener('create-flow-track-task', onTrack as EventListener)
      window.removeEventListener('create-flow-stop-task', onStop as EventListener)
      window.removeEventListener('create-flow-resume-task', onResume as EventListener)
      window.removeEventListener(FORM_CARD_BATCH_SETTLED_EVENT, onFormCardSettled as EventListener)
      window.removeEventListener(FORM_IMAGE_TASK_SETTLED_EVENT, onFormImageSettled as EventListener)
      window.removeEventListener(
        ONBOARDING_PREPARE_ANCHOR_EVENT,
        onOnboardingAnchor as EventListener
      )
    }
  }, [])

  useCreateFlowScopeChangedResume(() => {
    if (routePathToCreationStep(routeRef.current.path) !== 'scene-character') return undefined
    if (!ctx.step3AssetBootstrapReady.get()) return undefined
    return ctx.restoreAndTrackOngoingTasks()
  })

  const isExtracting = ctx.isExtracting()
  const localValue = ctx.localValue.value
  const activeTab = ctx.activeTab.value
  const showMask = ctx.showAssetBootstrapMask() || ctx.showActiveTabAssetLoading()

  useEffect(() => {
    const pid = Number(currentProjectId)
    if (!Number.isSafeInteger(pid) || pid <= 0 || typeof document === 'undefined') return
    const intent = readStudioFlowRpsAssetIntent(pid, currentEpisodeId)
    if (!intent) return
    if (activeTab !== intent.assetType) {
      ctx.activeTab.set(intent.assetType)
      return
    }
    const assetIds = activeTab === 'scene'
      ? ctx.sceneAssetIds.value
      : activeTab === 'character'
        ? ctx.characterAssetIds.value
        : ctx.propAssetIds.value
    const assetIndex = resolveStudioFlowRpsAssetIndex(intent, activeTab, assetIds)
    if (assetIndex != null) {
      const selector = `[data-scp-asset-tab="${intent.assetType}"][data-scp-asset-index="${assetIndex}"]`
      const target = document.querySelector<HTMLElement>(selector)
      if (!target) return
      clearStudioFlowRpsAssetIntent(pid, currentEpisodeId)
      target.tabIndex = -1
      target.scrollIntoView({ block: 'center', inline: 'nearest', behavior: 'smooth' })
      target.focus({ preventScroll: true })
      return
    }
    if (!ctx.step3AssetBootstrapReady.value || ctx.tabAssetLoading.value[activeTab]) return
    clearStudioFlowRpsAssetIntent(pid, currentEpisodeId)
    message.warning('未找到对应的素材实体，请刷新素材列表后重试')
  }, [
    activeTab,
    currentEpisodeId,
    currentProjectId,
    ctx.characterAssetIds.value,
    ctx.propAssetIds.value,
    ctx.sceneAssetIds.value,
    ctx.step3AssetBootstrapReady.value,
    ctx.tabAssetLoading.value
  ])

  return (
    <div className="scp-root create-step-scp">
      undefined
      <ScpTopbarView ctx={ctx} />

      {!isExtracting && ctx.extractingProgressText() ? (
        <div className="scp-task-restore-banner" role="status" aria-live="polite">
          <span className="scp-task-restore-banner__text">{ctx.extractingProgressText()}</span>
        </div>
      ) : null}

      {!isExtracting && scriptChangeLightBannerVisible ? (
        <div className="scp-script-change-banner" role="status" aria-live="polite">
          <span className="scp-script-change-banner__text">
            剧本有实质性更新，可继续提取或重新提取素材。
          </span>
          <div className="scp-script-change-banner__actions">
            <Button type="link" size="small" onClick={ctx.onScriptChangeGoExtract}>
              去提取
            </Button>
            <Button type="text" size="small" onClick={ctx.onScriptChangeDismissBanner}>
              关闭
            </Button>
          </div>
        </div>
      ) : null}

      undefined
      <div ref={ctx.scpContentRef} className="scp-content" data-onboarding="scp-detail-panel">
        undefined
        {isExtracting ? (
          <div className="extracting-view">
            <div className="extracting-title" role="status" aria-live="polite">
              {ctx.extractingLiveTitle()}
            </div>
            <div className="extracting-placeholder">
              <img src={GENERATING_CENTER_ICON_URL} alt="" className="extracting-placeholder-image" />
            </div>
            <div className="extracting-actions">
              <button type="button" className="scp-stop-extract-btn" onClick={ctx.emitStopExtract}>
                <span className="scp-stop-extract-btn__icon" aria-hidden="true" />
                停止生成
              </button>
            </div>
          </div>
        ) : (
          <div
            className={`asset-section${showMask ? ' asset-section--bootstrap-pending' : ''}`}
            data-onboarding="scp-list"
          >
            {showMask ? (
              <div
                className="scp-asset-bootstrap-mask"
                role="status"
                aria-live="polite"
                aria-busy="true"
              >
                <LoadingOutlined spin className="scp-asset-bootstrap-mask__icon flow-generation-spinner" />
                <p className="scp-asset-bootstrap-mask__text">{ctx.assetLoadingMaskText()}</p>
              </div>
            ) : activeTab === 'scene' && localValue.scenes.length > 0 ? (
              <ScpSceneListView ctx={ctx} />
            ) : activeTab === 'character' && localValue.characters.length > 0 ? (
              <ScpCharacterListView ctx={ctx} />
            ) : activeTab === 'prop' && localValue.props.length > 0 ? (
              <ScpPropListView ctx={ctx} />
            ) : (
              <div className="empty-asset-view">
                <div
                  className={`scp-asset-empty scp-asset-empty--${activeTab}`}
                  role="status"
                  aria-live="polite"
                >
                  <div className="scp-asset-empty__grid" aria-hidden="true" />
                  <div className="scp-asset-empty__icon-wrap">
                    <img
                      src={scpEmptyAssetIconUrl}
                      alt=""
                      className="empty-image-icon empty-image-icon--xl"
                    />
                  </div>
                  <div className="tips">{ctx.emptyExtractTips()}</div>
                  {!isExtracting ? (
                    <div className="scp-actions">
                      <Button
                        type="primary"
                        className="btn-primary"
                        data-onboarding="extract-agent-btn"
                        onClick={(e) => ctx.onClickAutoExtract(activeTab, e)}
                      >
                        <div className="text-gradient">{ctx.autoExtractEmptyButtonLabel()}</div>
                      </Button>
                    </div>
                  ) : null}
                </div>
              </div>
            )}
          </div>
        )}
      </div>

      <ScpModalsView ctx={ctx} />
    </div>
  )
}

export default SceneCharacterProp
