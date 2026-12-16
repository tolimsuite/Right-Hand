'use client'

import {useTranslation} from '@/locales'
import {type ReactNode, useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState} from 'react'
import {message} from 'antd'
import {suspendAllTaskSseFollows} from '@/hooks/use-task-sse-follow'
import {useRouteLike, useRouteLikeNavigator} from '@/hooks/use-route-like'
import {isProjectPublicLockError, projectPublicLockUserHint} from '@/utils/project-audit'
import {AppSidebar} from '@/components/layout/app-sidebar'
import {
    CREATE_FLOW_STEP_ORDER,
    isSeriesEpisodeListPath,
    isSeriesFlowChromePath,
    isSeriesScriptUploadPath,
    routePathToCreationStep
} from '@/utils/create-flow-routes'
import {createFlowPageKey} from '@/utils/create-flow-nav-serialize'
import {getCreateFlowDisplaySteps} from '@/utils/create-flow-step-meta'
import {shouldSkipFlowProjectScopedApis} from '@/utils/create-flow-project-context'
import {fetchFlowUserTaskList, invalidateFlowUserTaskListCache} from '@/utils/user-task-list-flow-once'
import {resolveRouteProjectId} from '@/utils/hydrate-creation-store-from-project-detail'
import {
    type CreateFlowGlobalSettingContext,
    createFlowShellContext,
    type CreateFlowShellContext
} from '@/utils/create-flow-injection'
import {useCreationStore} from '@/stores/canvas/creation'
import {useCreateFlowStoryboardSync} from '@/hooks/use-create-flow-storyboard-sync'
import {useScriptChangeExtractGate} from '@/hooks/use-script-change-extract-gate'
import {useCreateFlowExtractAgents} from '@/hooks/use-create-flow-extract-agents'
import {useCreateFlowGlobalSettingModal} from '@/hooks/use-create-flow-global-setting-modal'
import {useCreateFlowRouteAndSteps} from '@/hooks/use-create-flow-route-and-steps'
import {useCreateFlowShellLiveGenBootstrap} from '@/hooks/use-create-flow-shell-live-gen-bootstrap'
import {useCreateFlowStepNavigationFeedback} from '@/hooks/use-create-flow-step-navigation-feedback'
import {useCreateFlowStepPreload} from '@/hooks/use-create-flow-step-preload'
import {useGlobalSettingProjectHydrate} from '@/hooks/use-global-setting-project-hydrate'
import {useCreateFlowTitleMeasure} from '@/hooks/use-create-flow-title-measure'
import {usePreviewPublicationState} from '@/hooks/use-preview-publication-state'
import {htmlPlainTextLength} from '@/utils/html-plain'
import {userEpisodeList, userProjectUpdate} from '@/utils/business-api'
import {
    checkSeriesProjectConfigStoryboardGuard,
    resolveSeriesProjectConfigAccess
} from '@/utils/series-project-config-guard'
import {hasProjectSceneCharacterPropAssets} from '@/utils/project-config-asset-guard'
import {
    isDubbingFlowStepGenerating,
    isStoryboardScriptFlowStepGenerating,
    isStoryboardVideoFlowStepGenerating as checkStoryboardVideoFlowStepGenerating
} from '@/utils/storyboard-flow-step-loading'
import {isStep3FlowStepGenerating} from '@/utils/step3-live-gen-restore'
import type {CreationStep} from '@/types/creation'
import {useRouter} from 'next/navigation'
import {
    CREATE_FLOW_ENTRY_GUIDE_QUERY_KEY,
    CREATE_FLOW_ENTRY_GUIDE_VALUE,
    isPublicProjectPreviewQuery
} from '@/utils/public-project-preview-navigation'
import {CreateFlowToolbar} from './create-flow-shell/create-flow-toolbar'
import {CreateFlowStepStrip} from './create-flow-shell/create-flow-step-strip'
import {CreateFlowShellOverlays} from './create-flow-shell/create-flow-shell-overlays'
import {CreateFlowShellSkeleton} from './create-flow-shell/create-flow-shell-skeleton'
import {CreateFlowStepLoading} from './create-flow-shell/create-flow-step-loading'
import {useCreateFlowPublishExport} from './create-flow-shell/use-create-flow-publish-export'
import {useCreateFlowGlobalTasks} from './create-flow-shell/use-create-flow-global-tasks'
import {useCreateFlowPublishGuide} from './create-flow-shell/use-create-flow-publish-guide'
import './create-flow-shell/create-flow-shell-styles'
import './create-flow-shell/create-flow-shell-steps-styles'

export function CreateFlowShell({children}: {children: ReactNode}) {
    const translate = useTranslation()
    const route = useRouteLike()
    const publicProjectReadOnly = isPublicProjectPreviewQuery(route.query)
    const routeRef = useRef(route)
    useLayoutEffect(() => {
        routeRef.current = route
    }, [route])
    const router = useRouter()
    const navigator = useRouteLikeNavigator()

    const isSeriesScriptUpload = isSeriesScriptUploadPath(route.path)
    const isSeriesEpisodeList = isSeriesEpisodeListPath(route.path)
    const isSeriesFlowChrome = isSeriesFlowChromePath(route.path)

    const currentProjectType = useCreationStore((s) => s.currentProjectType)
    const currentProjectId = useCreationStore((s) => s.currentProjectId)
    const seriesEpisodeListTotal = useCreationStore((s) => s.seriesEpisodeListTotal)
    const currentEpisodeId = useCreationStore((s) => s.currentEpisodeId)
    const isExtractingAssets = useCreationStore((s) => s.isExtractingAssets)
    const showExtractAgentModal = useCreationStore((s) => s.showExtractAgentModal)
    const extractAgents = useCreationStore((s) => s.extractAgents)
    const extractModelCodes = useCreationStore((s) => s.extractModelCodes)
    const extractModalActionMode = useCreationStore((s) => s.extractModalActionMode)

    const seriesEpisodeCountLabel =
        seriesEpisodeListTotal != null && seriesEpisodeListTotal >= 0 ? String(seriesEpisodeListTotal) : '—'

    const [pageReady, setPageReady] = useState(false)
    const [isDubbingGenerating, setIsDubbingGenerating] = useState(false)
    const dubbingFlowGenerating = useCreationStore((s) => isDubbingFlowStepGenerating(s, route))
    const isDubbingStepGenerating = isDubbingGenerating || dubbingFlowGenerating

    const isStoryboardVideoFlowStepGenerating = useCreationStore((s) =>
        checkStoryboardVideoFlowStepGenerating(s, route)
    )
    const isStoryboardScriptStepGenerating = useCreationStore((s) => isStoryboardScriptFlowStepGenerating(s, route))
    const isStep3VisualStepGenerating = useCreationStore((s) => isStep3FlowStepGenerating(s, route))

    const storyboardSync = useCreateFlowStoryboardSync()
    const extract = useCreateFlowExtractAgents()
    const scriptChangeGate = useScriptChangeExtractGate()
    const stepNavigation = useCreateFlowStepNavigationFeedback(route.path)
    const routeSteps = useCreateFlowRouteAndSteps(
        extract.openExtractAgentModalIfNeeded,
        stepNavigation.beginStepNavigation
    )
    const globalSetting = useCreateFlowGlobalSettingModal()
    const titleMeasure = useCreateFlowTitleMeasure(pageReady)

    const {
        steps,
        flowStepIndex,
        currentStep,
        previewContentStepClass,
        stepStatus,
        unlockedStepIndex,
        stepApiLoading,
        handleStepClick,
        isStepPillDisabled,
        handleNextStep: runNextStep,
        handleSubmit,
        nextStepSubmitting,
        toolbarPrimaryLabel,
        toolbarPrimaryDisabled,
        toolbarPrimaryTooltip,
        goBack,
        syncProjectContextFromRoute,
        fetchCreationStepStatus,
        isConnectorTrailDone,
        goToCreateStep,
        storyboardListLoading,
        storyboardListSyncReady
    } = routeSteps

    const displaySteps = useMemo(() => getCreateFlowDisplaySteps(currentProjectType), [currentProjectType])
    const displayStepKeys = useMemo(() => displaySteps.map((step) => step.key), [displaySteps])
    const preloadCreateStepRoute = useCreateFlowStepPreload({
        enabled: pageReady && !isSeriesFlowChrome,
        currentStep,
        stepKeys: displayStepKeys,
        query: route.query
    })
    const displayStepSkeletonCount = displaySteps.length

    const stepRealIndex = useCallback((stepKey: CreationStep): number => {
        const i = CREATE_FLOW_STEP_ORDER.indexOf(stepKey)
        return i >= 0 ? i : 0
    }, [])
    const optimisticFlowStepIndex = stepNavigation.pendingStep
        ? stepRealIndex(stepNavigation.pendingStep)
        : flowStepIndex
    const pendingStepTitle = stepNavigation.pendingStep
        ? steps.find((step) => step.key === stepNavigation.pendingStep)?.title
        : null

    const [nextStepDelayLoading, setNextStepDelayLoading] = useState(false)
    const [showProjectGenConfigModal, setShowProjectGenConfigModal] = useState(false)

    const isPreviewStep = flowStepIndex >= steps.length - 1
    const highlightEntryFlowTabs =
        String(route.query[CREATE_FLOW_ENTRY_GUIDE_QUERY_KEY] ?? '') === CREATE_FLOW_ENTRY_GUIDE_VALUE
    const {isPublished: previewIsPublished, auditFailureReason: previewAuditFailureReason} = usePreviewPublicationState(
        {pageReady, isPreviewStep}
    )

    const toolbarPrimaryLoading = nextStepDelayLoading || nextStepSubmitting

    const activeProjectId =
        currentProjectId && currentProjectId > 0
            ? currentProjectId
            : resolveRouteProjectId(route.query as Record<string, unknown>)
    const activeProjectIdRef = useRef(activeProjectId)
    useLayoutEffect(() => {
        activeProjectIdRef.current = activeProjectId
    }, [activeProjectId])

    const publishExport = useCreateFlowPublishExport({
        previewIsPublished,
        getActiveProjectId: () => activeProjectIdRef.current,
        handleSubmit
    })

    const openProjectGenConfig = useCallback(() => {
        if (!activeProjectIdRef.current) {
            message.warning(translate('components.create.create.flow.shell.6124a7f4'))
            return
        }
        setShowProjectGenConfigModal(true)
    }, [setShowProjectGenConfigModal, translate])

    const prevActivePidRef = useRef<number | null | undefined>(undefined)
    useEffect(() => {
        const prevPid = prevActivePidRef.current
        prevActivePidRef.current = activeProjectId
        if (shouldSkipFlowProjectScopedApis(routeRef.current)) return
        if (prevPid && activeProjectId !== prevPid) invalidateFlowUserTaskListCache(prevPid)
        if (!activeProjectId) {
            if (prevPid) invalidateFlowUserTaskListCache(prevPid)
            return
        }
        void fetchFlowUserTaskList(activeProjectId, {intent: 'bootstrap'})
    }, [activeProjectId])

    const [seriesProjectConfigChecking, setSeriesProjectConfigChecking] = useState(false)
    const seriesProjectConfigCheckingRef = useRef(false)
    const [seriesProjectConfigContentLocked, setSeriesProjectConfigContentLocked] = useState(false)
    const [assetConfigLocked, setAssetConfigLocked] = useState(false)
    const projectConfigContentLocked = seriesProjectConfigContentLocked || assetConfigLocked
    const projectConfigLockReason: 'storyboard' | 'assets' | undefined = seriesProjectConfigContentLocked
        ? 'storyboard'
        : assetConfigLocked
          ? 'assets'
          : undefined
    const styleLocked = useCreationStore((s) => s.formData.globalSetting.styleLocked === true)

    const {hydrateFromProjectApi} = useGlobalSettingProjectHydrate()

    useEffect(() => {
        const pid = activeProjectId
        if (!pid) {
            setAssetConfigLocked(false)
            return
        }
        const creation = useCreationStore.getState()
        const episodeId = creation.currentEpisodeId ?? 0
        const immediate =
            creation.formData.globalSetting.styleLocked === true ||
            Boolean(creation.formData.sceneCharacter.scenes?.length) ||
            Boolean(creation.formData.sceneCharacter.characters?.length) ||
            Boolean(creation.formData.sceneCharacter.props?.length)
        setAssetConfigLocked(immediate)
        let cancelled = false
        void hasProjectSceneCharacterPropAssets(pid, episodeId, {
            styleLocked: creation.formData.globalSetting.styleLocked === true,
            sceneCharacter: creation.formData.sceneCharacter
        }).then((hasAssets) => {
            if (!cancelled && activeProjectIdRef.current === pid) setAssetConfigLocked(hasAssets)
        })
        return () => {
            cancelled = true
        }
    }, [activeProjectId, currentEpisodeId, styleLocked])

    const onSeriesProjectConfigClick = useCallback(async () => {
        if (seriesProjectConfigCheckingRef.current) return
        const pid = activeProjectIdRef.current
        if (!pid) {
            message.warning(translate('components.create.create.flow.shell.404f67c8'))
            return
        }
        seriesProjectConfigCheckingRef.current = true
        setSeriesProjectConfigChecking(true)
        try {
            const rows = await userEpisodeList({projectId: pid})
            if (activeProjectIdRef.current !== pid) return
            const episodeIds = rows.map((ep) => ep.id).filter((id): id is number => typeof id === 'number' && id > 0)
            const guard = await checkSeriesProjectConfigStoryboardGuard(pid, episodeIds)
            if (activeProjectIdRef.current !== pid) return
            const access = resolveSeriesProjectConfigAccess(guard)
            if (access.mode === 'blocked') {
                message.error(access.message || translate('components.create.create.flow.shell.9e98d4a4'))
                return
            }
            const hydrated = await hydrateFromProjectApi(routeRef.current, {force: true})
            if (!hydrated || activeProjectIdRef.current !== pid) return
            const creation = useCreationStore.getState()
            const hasAssets = await hasProjectSceneCharacterPropAssets(pid, creation.currentEpisodeId ?? 0, {
                styleLocked: creation.formData.globalSetting.styleLocked === true,
                sceneCharacter: creation.formData.sceneCharacter
            })
            if (activeProjectIdRef.current !== pid) return
            setAssetConfigLocked(hasAssets)
            setSeriesProjectConfigContentLocked(access.mode === 'content-locked')
            globalSetting.openGlobalSettingModal()
        } catch (e: unknown) {
            const err = e as {msg?: string; message?: string}
            message.error(err?.msg || err?.message || translate('components.create.create.flow.shell.116a92d1'))
        } finally {
            seriesProjectConfigCheckingRef.current = false
            setSeriesProjectConfigChecking(false)
        }
    }, [globalSetting, hydrateFromProjectApi, translate])

    const globalTasks = useCreateFlowGlobalTasks({goToCreateStep})

    const publishGuide = useCreateFlowPublishGuide({
        route,
        pageReady,
        isPreviewStep,
        exportMenuOpen: publishExport.exportMenuOpen
    })

    const handleNextStepWithDelay = useCallback(async () => {
        publishGuide.clearPublishGuide()
        if (toolbarPrimaryDisabled || toolbarPrimaryLoading) return
        setNextStepDelayLoading(true)
        try {
            await new Promise((resolve) => window.setTimeout(resolve, 500))
            await runNextStep()
        } finally {
            setNextStepDelayLoading(false)
        }
    }, [publishGuide, runNextStep, toolbarPrimaryDisabled, toolbarPrimaryLoading])

    const onFlowStepPillClick = useCallback(
        (index: number) => {
            publishGuide.clearPublishGuide()
            void handleStepClick(index)
        },
        [handleStepClick, publishGuide]
    )

    const {
        showGlobalSettingModal,
        setShowGlobalSettingModal,
        globalSettingConfirmLoading,
        creationTitleDraft,
        setCreationTitleDraft,
        globalSettingProjectTypeDraft,
        setGlobalSettingProjectTypeDraft,
        creationGlobalSettingDraft,
        patchGlobalSettingDraftStyle,
        updateGlobalSettingDraftField,
        handleGlobalSettingConfirm,
        syncGlobalSettingDraftFromStore
    } = globalSetting

    const globalSettingProjectTypeLocked = currentProjectType === 'movie' || currentProjectType === 'series'

    const prevShowGlobalSettingRef = useRef(showGlobalSettingModal)
    useEffect(() => {
        const prev = prevShowGlobalSettingRef.current
        prevShowGlobalSettingRef.current = showGlobalSettingModal
        if (prev && !showGlobalSettingModal) setSeriesProjectConfigContentLocked(false)
    }, [showGlobalSettingModal])

    const prevPidForModalRef = useRef<number | null | undefined>(undefined)
    useEffect(() => {
        const previousPid = prevPidForModalRef.current
        prevPidForModalRef.current = activeProjectId
        if (previousPid !== undefined && previousPid != null && activeProjectId !== previousPid) {
            setShowGlobalSettingModal(false)
            setSeriesProjectConfigContentLocked(false)
        }
    }, [activeProjectId, setShowGlobalSettingModal])

    const globalSettingContext: CreateFlowGlobalSettingContext = {
        confirmLoading: globalSettingConfirmLoading,
        titleDraft: creationTitleDraft,
        projectTypeDraft: globalSettingProjectTypeDraft,
        draft: creationGlobalSettingDraft,
        projectTypeLocked: globalSettingProjectTypeLocked,
        showModal: showGlobalSettingModal,
        syncFromStore: syncGlobalSettingDraftFromStore,
        openModal: globalSetting.openGlobalSettingModal,
        setTitleDraft: setCreationTitleDraft,
        setProjectTypeDraft: setGlobalSettingProjectTypeDraft,
        updateField: updateGlobalSettingDraftField,
        patchStyle: patchGlobalSettingDraftStyle,
        save: () =>
            handleGlobalSettingConfirm({
                navigateAfterSave: false,
                contentConfigLocked: projectConfigContentLocked
            }),
        contentConfigLocked: projectConfigContentLocked,
        contentConfigLockReason: projectConfigLockReason
    }

    useCreateFlowShellLiveGenBootstrap({
        route,
        syncProjectContextFromRoute,
        enabled: !publicProjectReadOnly
    })

    const {titleMeasureRef, titleMeasureText, titleInputWrapStyle, syncTitleInputWidth} = titleMeasure

    const workTitleSaveBaselineRef = useRef('')

    const syncWorkTitleSaveBaseline = useCallback(() => {
        workTitleSaveBaselineRef.current =
            (useCreationStore.getState().workTitle || '').trim() ||
            translate('components.create.create.flow.shell.9a5f9082')
    }, [translate])

    const onSeriesWorkTitleBlur = useCallback(async () => {
        const store = useCreationStore.getState()
        const trimmed = (store.workTitle || '').trim() || translate('components.create.create.flow.shell.9a5f9082')
        store.setWorkTitle(trimmed)
        if (trimmed === workTitleSaveBaselineRef.current) {
            setTimeout(() => syncTitleInputWidth(), 0)
            return
        }
        const r = routeRef.current
        const routePid = Number(r.query.projectId ?? r.query.id ?? r.query.workId)
        const pid = store.currentProjectId ?? (Number.isFinite(routePid) && routePid > 0 ? routePid : null)
        if (!pid) {
            workTitleSaveBaselineRef.current = trimmed
            store.updateFormData({
                globalSetting: {...store.formData.globalSetting, title: trimmed}
            })
            setTimeout(() => syncTitleInputWidth(), 0)
            return
        }
        try {
            await userProjectUpdate({id: pid, projectName: trimmed})
            workTitleSaveBaselineRef.current = trimmed
            const storeNow = useCreationStore.getState()
            storeNow.updateFormData({
                globalSetting: {...storeNow.formData.globalSetting, title: trimmed}
            })
        } catch (e: unknown) {
            if (isProjectPublicLockError(e)) {
                message.error(projectPublicLockUserHint())
                useCreationStore.getState().setWorkTitle(workTitleSaveBaselineRef.current)
                return
            }
            const err = e as {msg?: string; message?: string}
            message.error(err?.msg || err?.message || translate('components.create.create.flow.shell.84223c99'))
            useCreationStore.getState().setWorkTitle(workTitleSaveBaselineRef.current)
        } finally {
            setTimeout(() => syncTitleInputWidth(), 0)
        }
    }, [syncTitleInputWidth, translate])

    const shellContextValue: CreateFlowShellContext = {
        goToStep: (stepIndex: number) => {
            void goToCreateStep(stepIndex)
        },
        stopExtractAssets: extract.stopExtractAssets,
        openExtractModalFromScp: extract.handleOpenExtractModalFromScp,
        openContinueExtractModal: () => {
            extract.setExtractModalScope('all')
            scriptChangeGate.openContinueExtractModal()
        },
        dismissScriptChangeLightBanner: scriptChangeGate.dismissLightBanner,
        jumpToStoryboardScriptFromVideo: storyboardSync.handleJumpToStoryboardScriptFromVideo,
        clearStoryboardScriptJumpTooltip: storyboardSync.clearStoryboardScriptJumpTooltip,
        storyboardScriptTooltipTargetIndex: storyboardSync.storyboardScriptTooltipTargetIndex,
        storyboardScriptTooltipKey: storyboardSync.storyboardScriptTooltipKey,
        syncVideoAndDubbingFromScriptPanels: storyboardSync.syncVideoAndDubbingFromScriptPanels,
        storyboardListLoading,
        storyboardListSyncReady,
        setDubbingGenerating: (v: boolean) => {
            setIsDubbingGenerating(v)
        },
        globalSetting: globalSettingContext,
        openProjectGenConfig,
        registerPreviewExportBridge: publishExport.registerPreviewExportBridge,
        notifyPreviewExportSuccess: publishExport.handlePreviewExportSuccess
    }

    useEffect(() => {
        const r = routeRef.current
        const panel = String(r.query.panel ?? '').toLowerCase()
        if (panel === 'works') {
            router.replace('/works')
            return
        }
        if (panel === 'assets') {
            router.replace('/assets')
            return
        }

        const t = setTimeout(() => {
            const finishPageReady = () => {
                const store = useCreationStore.getState()
                if (store.currentStepIndex < 0 || store.currentStepIndex >= steps.length) {
                    store.setCurrentStepIndex(0)
                }
                setPageReady(true)
            }

            if (!shouldSkipFlowProjectScopedApis(routeRef.current)) {
                syncProjectContextFromRoute()
                void hydrateFromProjectApi(routeRef.current)
                    .then(() => {
                        syncGlobalSettingDraftFromStore()
                    })
                    .finally(() => {
                        finishPageReady()
                    })
                void fetchCreationStepStatus()
            } else {
                finishPageReady()
            }
        }, 0)
        return () => {
            clearTimeout(t)
        }
    }, [])

    const routeQueryProjectId = route.query.projectId
    const routeQueryId = route.query.id
    const routeQueryWorkId = route.query.workId
    const routeQueryEpisodeId = route.query.episodeId
    const prevProjectQueryRef = useRef<string | undefined>(undefined)
    useEffect(() => {
        const sig = `${String(routeQueryProjectId ?? '')}|${String(routeQueryId ?? '')}|${String(routeQueryWorkId ?? '')}|${String(routeQueryEpisodeId ?? '')}`
        const prev = prevProjectQueryRef.current
        prevProjectQueryRef.current = sig
        if (prev === undefined || prev === sig) return
        if (shouldSkipFlowProjectScopedApis(routeRef.current)) return
        syncProjectContextFromRoute()
        const routePid = resolveRouteProjectId(routeRef.current.query as Record<string, unknown>)
        if (routePid != null && routePid > 0 && useCreationStore.getState().currentProjectId === routePid) {
            return
        }
        void hydrateFromProjectApi(routeRef.current).then((hydrated) => {
            if (hydrated) syncGlobalSettingDraftFromStore()
        })
    }, [routeQueryProjectId, routeQueryId, routeQueryWorkId, routeQueryEpisodeId])

    const step3AssetListSyncReady = useCreationStore((s) => s.step3AssetListSyncReady)
    const hasScript = useCreationStore((s) => htmlPlainTextLength(s.formData.storyScript.content || '') > 0)
    const pendingOpenContinueExtractModal = useCreationStore((s) => s.pendingOpenContinueExtractModal)
    const stepInitAdvanceQuery = String(route.query.stepInitAdvance ?? '')
    useEffect(() => {
        if (publicProjectReadOnly) return
        if (stepApiLoading || !step3AssetListSyncReady || !hasScript) return
        if (stepInitAdvanceQuery === '1' || stepInitAdvanceQuery === 'true') return
        if (routePathToCreationStep(route.path) !== 'scene-character') return
        const t = setTimeout(() => {
            if (pendingOpenContinueExtractModal || useCreationStore.getState().pendingOpenContinueExtractModal) {
                extract.setExtractModalScope('all')
                scriptChangeGate.consumePendingOpenExtractModal()
                return
            }
            extract.openExtractAgentModalIfNeeded('current-route')
            void scriptChangeGate.refreshLightBannerOnPreparePage({skipIfPendingOpen: true})
        }, 0)
        return () => clearTimeout(t)
    }, [
        step3AssetListSyncReady,
        route.path,
        hasScript,
        stepApiLoading,
        stepInitAdvanceQuery,
        pendingOpenContinueExtractModal,
        publicProjectReadOnly
    ])

    useEffect(() => {
        if (pageReady) setTimeout(() => syncWorkTitleSaveBaseline(), 0)
    }, [pageReady, routeQueryProjectId, routeQueryId, routeQueryWorkId, syncWorkTitleSaveBaseline])

    const prevPathRef = useRef<string | undefined>(undefined)
    useLayoutEffect(() => {
        const previousPath = prevPathRef.current
        prevPathRef.current = route.path
        if (previousPath !== undefined && route.path !== previousPath) {
            useCreationStore.getState().setStep3AssetListSyncReady(false)
            suspendAllTaskSseFollows()
        }
        setTimeout(() => syncTitleInputWidth(), 0)
    }, [route.path])

    const step3ScopeKey = useCreationStore((s) => s.step3GenVisualScopeKey())
    const prevScopeKeyRef = useRef<string | undefined>(undefined)
    useLayoutEffect(() => {
        const prevScopeKey = prevScopeKeyRef.current
        prevScopeKeyRef.current = step3ScopeKey
        if (prevScopeKey !== undefined && prevScopeKey && step3ScopeKey !== prevScopeKey) {
            suspendAllTaskSseFollows()
        }
    }, [step3ScopeKey])

    useEffect(() => {
        return () => {
            suspendAllTaskSseFollows()
            try {
                const store = useCreationStore.getState()
                store.syncStep3GenVisualToCurrentScope()
                store.syncStep4PlusLiveGenToCurrentScope()
            } catch {}
        }
    }, [])

    void navigator

    const stepPageKey = createFlowPageKey({
        path: route.path,
        fullPath: route.path,
        query: route.query
    })

    const skeletonView = (
        <CreateFlowShellSkeleton
            seriesChrome={isSeriesFlowChrome}
            seriesScriptUpload={isSeriesScriptUpload}
            seriesEpisodeList={isSeriesEpisodeList}
            stepCount={displayStepSkeletonCount}
        />
    )

    const mainView = (
        <div className="main-layout">
            <AppSidebar flow />

            <div className="create-main">
                <div className="create-main__flow-stack">
                    <CreateFlowToolbar
                        stepNavigation={
                            !isSeriesFlowChrome ? (
                                <CreateFlowStepStrip
                                    displaySteps={displaySteps}
                                    flowStepIndex={optimisticFlowStepIndex}
                                    stepStatus={stepStatus}
                                    unlockedStepIndex={Math.max(unlockedStepIndex, flowStepIndex)}
                                    stepRealIndex={stepRealIndex}
                                    isConnectorTrailDone={isConnectorTrailDone}
                                    isPillDisabled={(index) =>
                                        publicProjectReadOnly
                                            ? stepNavigation.pendingStep != null
                                            : stepNavigation.pendingStep != null ||
                                              toolbarPrimaryLoading ||
                                              isStepPillDisabled(index)
                                    }
                                    publishGuideActive={publishGuide.publishGuideActive}
                                    publishGuideTooltipOpen={publishGuide.publishGuideTooltipOpen}
                                    isPreviewStep={isPreviewStep}
                                    highlightAll={highlightEntryFlowTabs}
                                    sceneCharacterGenerating={isExtractingAssets || isStep3VisualStepGenerating}
                                    storyboardScriptGenerating={isStoryboardScriptStepGenerating}
                                    storyboardVideoGenerating={isStoryboardVideoFlowStepGenerating}
                                    dubbingGenerating={isDubbingStepGenerating}
                                    onPillClick={onFlowStepPillClick}
                                    onPillIntent={preloadCreateStepRoute}
                                />
                            ) : null
                        }
                        readOnly={publicProjectReadOnly}
                        isSeriesScriptUpload={isSeriesScriptUpload}
                        isSeriesEpisodeList={isSeriesEpisodeList}
                        titleMeasureRef={titleMeasureRef}
                        titleMeasureText={titleMeasureText}
                        titleInputWrapStyle={titleInputWrapStyle}
                        syncTitleInputWidth={syncTitleInputWidth}
                        onSeriesWorkTitleBlur={() => void onSeriesWorkTitleBlur()}
                        goBack={goBack}
                        seriesEpisodeCountLabel={seriesEpisodeCountLabel}
                        seriesProjectConfigChecking={seriesProjectConfigChecking}
                        onSeriesProjectConfigClick={() => void onSeriesProjectConfigClick()}
                        activeProjectId={activeProjectId}
                        onGlobalTaskStop={(task) => void globalTasks.handleGlobalTaskStop(task)}
                        onGlobalTaskRestart={(task) => void globalTasks.handleGlobalTaskRestart(task)}
                        resolveGlobalTaskRestartBillingRequest={globalTasks.resolveGlobalTaskRestartBillingRequest}
                        onGlobalTaskResume={(task) => void globalTasks.handleGlobalTaskResume(task)}
                        resolveGlobalTaskResumeBillingRequest={globalTasks.resolveGlobalTaskResumeBillingRequest}
                        openProjectGenConfig={openProjectGenConfig}
                        flowStepIndex={flowStepIndex}
                        globalSettingConfirmLoading={globalSettingConfirmLoading}
                        onGlobalSettingSave={() => void globalSettingContext.save()}
                        toolbarPrimaryLoading={toolbarPrimaryLoading}
                        isPreviewStep={isPreviewStep}
                        exportMenuOpen={publishExport.exportMenuOpen}
                        onExportMenuOpenChange={(open) => void publishExport.onExportMenuOpenChange(open)}
                        previewExportBusy={publishExport.previewExportBusy}
                        publishGuideActive={publishGuide.publishGuideActive}
                        onExportFullVideo={() => void publishExport.onExportFullVideo()}
                        onExportSegments={() => void publishExport.onExportSegments()}
                        publishToCasePlazaDisabled={publishExport.publishToCasePlazaDisabled}
                        publishToCasePlazaTooltip={publishExport.publishToCasePlazaTooltip}
                        getPublishTooltipPopupContainer={publishExport.getPublishTooltipPopupContainer}
                        onPublishToCasePlaza={publishExport.onPublishToCasePlaza}
                        toolbarPrimaryDisabled={toolbarPrimaryDisabled}
                        toolbarPrimaryTooltip={toolbarPrimaryTooltip}
                        nextStepDelayLoading={nextStepDelayLoading}
                        toolbarPrimaryLabel={toolbarPrimaryLabel}
                        onNextStepWithDelay={() => void handleNextStepWithDelay()}
                    />
                    <div className="preview_bg_box">
                        {previewAuditFailureReason ? (
                            <div className="preview-audit-failure" role="alert">
                                <span className="preview-audit-failure__title">
                                    {translate('components.create.create.flow.shell.cc5c756a')}
                                </span>
                                <span className="preview-audit-failure__reason">{previewAuditFailureReason}</span>
                            </div>
                        ) : null}

                        <div className="preview-panel">
                            <div
                                key={stepPageKey}
                                className={`preview-content ${previewContentStepClass} create-step-route`}
                                aria-busy={stepNavigation.pendingStep != null}
                            >
                                {stepNavigation.pendingStep ? (
                                    <CreateFlowStepLoading
                                        label={translate('components.create.create.flow.shell.68ff2622', {
                                            p0:
                                                pendingStepTitle ??
                                                translate('components.create.create.flow.shell.0433741f') ??
                                                ''
                                        })}
                                    />
                                ) : null}
                                {children}
                            </div>
                        </div>
                    </div>
                </div>
            </div>
        </div>
    )

    return (
        <createFlowShellContext.Provider value={shellContextValue}>
            <div
                className={`create-page${isSeriesFlowChrome ? ' create-page--series-upload' : ''}${publicProjectReadOnly ? ' create-page--public-readonly' : ''}`}
            >
                {!pageReady ? skeletonView : mainView}

                {!publicProjectReadOnly ? (
                    <CreateFlowShellOverlays
                        extractModal={{
                            open: showExtractAgentModal,
                            agents: extractAgents,
                            modelCodes: extractModelCodes,
                            scope: extract.extractModalScope,
                            actionMode: extractModalActionMode,
                            onOpenChange: (value) => useCreationStore.setState({showExtractAgentModal: value}),
                            onAgentsChange: extract.updateExtractAgents,
                            onModelCodesChange: extract.updateExtractModelCodes,
                            onStart: extract.startExtractAssets
                        }}
                        globalSettingModal={{
                            open: showGlobalSettingModal,
                            flowEditMode: true,
                            projectTypeLocked: globalSettingProjectTypeLocked,
                            contentConfigLocked: projectConfigContentLocked,
                            contentConfigLockReason: projectConfigLockReason,
                            confirmLoading: globalSettingConfirmLoading,
                            title: creationTitleDraft,
                            projectType: globalSettingProjectTypeDraft,
                            aspectRatio: creationGlobalSettingDraft.aspectRatio,
                            scriptType: creationGlobalSettingDraft.scriptType,
                            modelStrategy: creationGlobalSettingDraft.modelStrategy,
                            creationMode: creationGlobalSettingDraft.creationMode,
                            modelValue: creationGlobalSettingDraft,
                            onOpenChange: setShowGlobalSettingModal,
                            onTitleChange: setCreationTitleDraft,
                            onProjectTypeChange: setGlobalSettingProjectTypeDraft,
                            onAspectRatioChange: (value) => updateGlobalSettingDraftField('aspectRatio', value),
                            onScriptTypeChange: (value) => updateGlobalSettingDraftField('scriptType', value),
                            onModelStrategyChange: (value) => updateGlobalSettingDraftField('modelStrategy', value),
                            onCreationModeChange: (value) => updateGlobalSettingDraftField('creationMode', value),
                            onModelValueChange: patchGlobalSettingDraftStyle,
                            onConfirm: () =>
                                void handleGlobalSettingConfirm({
                                    navigateAfterSave: false,
                                    contentConfigLocked: projectConfigContentLocked
                                })
                        }}
                        projectConfigModal={{
                            open: showProjectGenConfigModal,
                            projectId: activeProjectId,
                            episodeId: currentEpisodeId,
                            onOpenChange: setShowProjectGenConfigModal
                        }}
                        publishModal={{
                            open: publishExport.publishCasePlazaModalOpen,
                            projectId: activeProjectId,
                            initialProjectDesc: publishExport.publishInitialProjectDesc,
                            onOpenChange: publishExport.setPublishModalOpen,
                            onSuccess: (payload) => void publishExport.onPublishCasePlazaMetaSuccess(payload)
                        }}
                    />
                ) : null}
            </div>
        </createFlowShellContext.Provider>
    )
}

export default CreateFlowShell
