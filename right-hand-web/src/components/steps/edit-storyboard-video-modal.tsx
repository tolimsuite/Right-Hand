'use client'

import {useTranslation} from '@/locales'
import {CreateEditorViewport} from '@/components/share/viewport/create-editor-viewport'


import {useMemo, useRef} from 'react'
import {Button, message, Modal} from 'antd'
import {ArrowLeftOutlined} from '@ant-design/icons'
import {
    HorizontalScrollTabBar,
    type HorizontalScrollTabBarHandle
} from '@/components/share/feedback/horizontal-scroll-tab-bar'
import {
    resolveStoryboardModalTabMedia,
    StoryboardModalTabThumbnail
} from '@/components/share/media/storyboard-modal-tab-thumbnail'
import {cancelPendingVideoPosters} from '@/utils/ensure-video-poster'
import {useStoryboardModalHeaderTabs} from '@/hooks/use-storyboard-modal-header-tabs'
import {getRouteLikeSnapshot, useRouteLike} from '@/hooks/use-route-like'
import {activeStoryboardVideoModalOwnedFollowIds} from '@/hooks/use-storyboard-video-batch-generate'
import {findStoryboardVideoGenTaskInScopes} from '@/hooks/use-creation-store-hydration'
import {useCreationStore} from '@/stores/canvas/creation'
import {
    isStoryboardVideoTabVisible,
    resolvePrimaryStoryboardVideoTab,
    type StoryboardVideoModalTabKey
} from '@/utils/creation-mode-ui-rules'
import {markStoryboardVideoModalUserDismissed} from '@/utils/storyboard-video-modal-gen-session'
import type {StoryboardGeneratePanelHandle} from './storyboard-generate-panel'
import type {StoryboardPanel} from '@/types/creation'
import {useMirrored} from './edit-storyboard-video/use-mirrored'
import type {
    EditStoryboardVideoModalProps,
    ResolvedEditStoryboardVideoModalProps,
    SelectAssetModalType,
    VideoModalCtx
} from './edit-storyboard-video/types'
import {useVideoModalSession} from './edit-storyboard-video/use-video-modal-session'
import {useVideoPreviewPlayback} from './edit-storyboard-video/use-video-preview-playback'
import {useVideoModalRecords} from './edit-storyboard-video/use-video-modal-records'
import {useVideoModalPrompt} from './edit-storyboard-video/use-video-modal-prompt'
import {useVideoModalPromptFlows} from './edit-storyboard-video/use-video-modal-prompt-flows'
import {useVideoModalModels} from './edit-storyboard-video/use-video-modal-models'
import {useVideoModalReferences} from './edit-storyboard-video/use-video-modal-references'
import {useVideoModalGenerate} from './edit-storyboard-video/use-video-modal-generate'
import {useVideoModalGenerateActions} from './edit-storyboard-video/use-video-modal-generate-actions'
import {useVideoModalEffects} from './edit-storyboard-video/use-video-modal-effects'
import {VideoCanvasSection, VideoHistoryPanel, VideoStageSkeleton} from './edit-storyboard-video/video-stage-panels'
import {VideoConfigPanel} from './edit-storyboard-video/video-config-panel'
import {VideoModalSubModals} from './edit-storyboard-video/video-modal-sub-modals'
import {
    hasLegacyStoryboardGenerating,
    hasLegacyUnsetStoryboardLabel,
    replaceLegacyStoryboardGenerating,
    stripLegacyStoryboardGenerating,
    stripLegacyTrailingColon
} from '@/utils/steps/legacy-zh'
import '@/styles/feedback/history-record-card-styles'
import './edit-storyboard-video/edit-storyboard-video-styles'
import './edit-storyboard-video/edit-storyboard-video-canvas-styles'

const TAB_SWITCH_SKELETON_MS = 380

export type {
    EditStoryboardVideoModalProps,
    EditStoryboardVideoModalScene
} from './edit-storyboard-video/types'

export function EditStoryboardVideoModal(rawProps: EditStoryboardVideoModalProps) {
    const translate = useTranslation()
    const props: ResolvedEditStoryboardVideoModalProps = {
        ...rawProps,
        editorScopeKey: rawProps.editorScopeKey ?? 'storyboard-video'
    }
    const propsRef = useRef(props)
    propsRef.current = props

    const routeLike = useRouteLike()

    const scriptPanelsValue = useCreationStore(
        (s) => (s.formData.storyboardScript.panels || []) as StoryboardPanel[]
    )
    const creationModeValue = useCreationStore(
        (s) => s.formData.globalSetting?.creationMode || 'i2v'
    )
    const currentProjectIdValue = useCreationStore((s) => s.currentProjectId)
    const currentEpisodeIdValue = useCreationStore((s) => s.currentEpisodeId)
    const scriptPanelsRef = useRef(scriptPanelsValue)
    scriptPanelsRef.current = scriptPanelsValue
    const creationModeRef = useRef(creationModeValue)
    creationModeRef.current = creationModeValue

    const currentSceneIndex = useMirrored(props.sceneIndex)
    const viewMode = useMirrored<'list' | 'card'>('list')
    const leftActiveTab = useMirrored<StoryboardVideoModalTabKey>('imageToVideo')
    const leftPanelLoading = useMirrored(false)
    const rightPanelLoading = useMirrored(false)
    const videoGenerateTargetKey = useMirrored('')
    const videoGenerateProgressText = useMirrored(translate('components.steps.edit.storyboard.video.modal.d8b07b99'))
    const selectedVideoIdx = useMirrored(0)
    const showStoryboardScriptModal = useMirrored(false)
    const scriptEditorKey = useMirrored(0)
    const stepPanelImagesCache = useMirrored<Record<number, any[]>>({})
    const selectReferenceModalOpen = useMirrored(false)

    const imageToVideoPrompt = useMirrored('')
    const resolvedVideoPromptAssets = useMirrored<any[]>([])
    const videoPromptProgrammaticSyncDepth = useMirrored(0)
    const isGeneratingVideoPrompt = useMirrored(false)
    const isSavingVideoPrompt = useMirrored(false)
    const videoPromptGenerateTargetKey = useMirrored('')
    const multiParamPrompt = useMirrored('')
    const resolvedMultiParamPromptAssets = useMirrored<any[]>([])
    const isGeneratingMultiParamPrompt = useMirrored(false)
    const multiParamPromptGenerateTargetKey = useMirrored('')
    const edgeVideoPrompt = useMirrored('')
    const edgeVideoPromptByStoryboardId = useMirrored<Record<string, string>>({})

    const referenceImages = useMirrored<any[]>([])
    const nineGridEnabled = useMirrored(false)
    const isImageToVideoSettingExpanded = useMirrored(true)
    const activeImageToVideoSettingKey = useMirrored<'cameraMovement' | 'shootingTechnique' | null>(null)
    const selectedCameraMovement = useMirrored<{ key: string; value: string } | null>(null)
    const cameraMovementDesc = useMirrored('')
    const selectedImageToVideoShootingTechnique = useMirrored<{ key: string; value: string } | null>(null)

    const isMultiParamSettingExpanded = useMirrored(true)
    const activeMultiParamSettingKey = useMirrored<string | null>(null)
    const multiParamShootingTechnique = useMirrored<{ key: string; value: string } | null>(null)

    const isEdgeVideoSettingExpanded = useMirrored(true)
    const firstFrameImage = useMirrored<any>(null)
    const lastFrameImage = useMirrored<any>(null)
    const edgeFrameImagesByStoryboardId = useMirrored<Record<string, { first: any; last: any }>>({})
    const selectEdgeFrameModalOpen = useMirrored(false)
    const edgeFramePickTarget = useMirrored<'first' | 'last'>('first')

    const sceneImages = useMirrored<any[]>([])
    const characterImages = useMirrored<any[]>([])
    const propImages = useMirrored<any[]>([])
    const otherImages = useMirrored<any[]>([])

    const selectAssetModalOpen = useMirrored(false)
    const selectMultiParamReferenceModalOpen = useMirrored(false)
    const selectAssetModalType = useMirrored<SelectAssetModalType>('scene')
    const showMaterialFromLibraryModal = useMirrored(false)
    const materialLibraryCategoryKey = useMirrored<string>('pose')
    const showVideoLibraryModal = useMirrored(false)

    const imageToVideoModel = useMirrored('')
    const multiParamVideoModel = useMirrored('')
    const edgeVideoModel = useMirrored('')
    const gridVideoModel = useMirrored('')
    const imageToVideoModelDropdownExpanded = useMirrored(false)
    const multiParamVideoModelDropdownExpanded = useMirrored(false)
    const edgeVideoModelDropdownExpanded = useMirrored(false)
    const gridVideoModelDropdownExpanded = useMirrored(false)

    const referenceAudios = useMirrored<any[]>([])
    const referenceVideos = useMirrored<any[]>([])
    const videoAspectRatio = useMirrored('16:9')
    const videoDuration = useMirrored('5')
    const videoCount = useMirrored(1)
    const videoQuality = useMirrored('1080p')
    const videoAudio = useMirrored('with_audio')
    const recommendedDurationSecondsRaw = useMirrored<number | null>(null)

    const isSettingFinalVideo = useMirrored(false)
    const isDeletingRecord = useMirrored(false)
    const playingVideoIdx = useMirrored(-1)
    const videoPreviewMediaReady = useMirrored<Record<number, boolean>>({})

    const resumeStoryboardVideoFollowGen = useRef(0)
    const resumeStoryboardVideoPromptFollowGen = useRef(0)
    const initVideoModelGen = useRef(0)
    const cachedImageToVideoAgentModelCodes = useRef<string[]>([])
    const cachedMultiParamAgentModelCodes = useRef<string[]>([])
    const cachedGridVideoAgentModelCodes = useRef<string[]>([])
    const setsRef = useRef<{
        promptTaskIds: Set<number>
        promptStoryboardIds: Set<number>
        refreshedIds: Set<number>
    } | null>(null)
    if (!setsRef.current) {
        setsRef.current = {
            promptTaskIds: new Set<number>(),
            promptStoryboardIds: new Set<number>(),
            refreshedIds: new Set<number>()
        }
    }

    const videoCanvasBodyRef = useRef<HTMLDivElement | null>(null)
    const sceneTabBarRef = useRef<HorizontalScrollTabBarHandle | null>(null)
    const imageToVideoPanelRef = useRef<StoryboardGeneratePanelHandle | null>(null)
    const multiParamPanelRef = useRef<StoryboardGeneratePanelHandle | null>(null)
    const edgeVideoPanelRef = useRef<StoryboardGeneratePanelHandle | null>(null)

    const ctxRef = useRef<VideoModalCtx | null>(null)
    if (!ctxRef.current) ctxRef.current = {} as VideoModalCtx
    const ctx = ctxRef.current

    const {headerTabs, refreshHeaderTabs} = useStoryboardModalHeaderTabs({
        open: props.open,
        recordType: 'video',
        autoRefreshOnOpen: false,
        scenes: () =>
            propsRef.current.scenes.map((scene) => ({
                name: scene.name,
                storyboardId: scene.storyboardId
            })),
        route: routeLike,
        headerOptions: () => ({
            resolveFallbackThumbnailUrl: (sceneIndex) => ctx.resolveSceneCoverImageUrl(sceneIndex)
        })
    })

    function resolveScriptPanelForSceneIndex(sceneIdx: number): StoryboardPanel | undefined {
        const scene = propsRef.current.scenes[sceneIdx]
        const sid = Number(scene?.storyboardId)
        if (Number.isFinite(sid) && sid > 0) {
            const hit = scriptPanelsRef.current.find((p) => Number(p.id) === sid)
            if (hit) return hit
        }
        return scriptPanelsRef.current[sceneIdx]
    }

    function currentStoryboardId(): number | null {
        const raw = propsRef.current.scenes[currentSceneIndex.get()]?.storyboardId
        const id = Number(raw)
        return Number.isFinite(id) && id > 0 ? id : null
    }

    function scriptRowLabel(): string {
        const s = propsRef.current.scenes[currentSceneIndex.get()] as
            | { scriptPanelTitle?: string; name?: string }
            | undefined
        return s?.scriptPanelTitle || s?.name || translate('components.steps.edit.storyboard.video.modal.e84170b9')
    }

    function currentSceneVideos(): any[] {
        const list = propsRef.current.scenes[currentSceneIndex.get()]?.videos || []
        return [...list]
    }

    function getActiveStoryboardPanel(): StoryboardGeneratePanelHandle | null {
        const tab = leftActiveTab.get()
        if (tab === 'imageToVideo' || tab === 'gridVideo') {
            return imageToVideoPanelRef.current
        }
        if (tab === 'multiParam') return multiParamPanelRef.current
        if (tab === 'startEndFrame') return edgeVideoPanelRef.current
        return null
    }

    function syncLeftActiveTabForCreationMode(preferPrimary = false) {
        const current = leftActiveTab.get()
        if (!preferPrimary && isStoryboardVideoTabVisible(current, creationModeRef.current)) {
            return
        }
        leftActiveTab.set(resolvePrimaryStoryboardVideoTab(creationModeRef.current))
    }

    function openStoryboardScriptEditor() {
        showStoryboardScriptModal.set(false)
        propsRef.current.onOpenChange(false)
        propsRef.current.onJumpToStoryboardScript?.(currentSceneIndex.get())
    }

    function handleSaveScriptFromVideoModal(payload: { title: string; content: string }) {
        const content = payload?.content ?? ''
        const title = payload?.title ?? ''
        propsRef.current.onUpdate(currentSceneIndex.get(), {
            scriptContent: content,
            ...(title.trim() ? {title} : {})
        })
        showStoryboardScriptModal.set(false)
        message.success(translate('components.steps.edit.storyboard.video.modal.7f2efeda'))
    }

    function handleScriptTitleFromVideoModal(title: string) {
        const t = title?.trim()
        if (!t) return
        propsRef.current.onUpdate(currentSceneIndex.get(), {scriptTitle: t})
    }

    function scrollActiveSceneTabIntoView() {
        sceneTabBarRef.current?.scrollItemIntoView('.scene-image-tab.active')
        sceneTabBarRef.current?.refresh()
    }

    async function syncSceneDetailAndRestore(sceneIdx: number) {
        await ctx.ensureModalVideoLoadingRestored(sceneIdx)
        await refreshHeaderTabs(true)
        await ctx.refreshVideoRecords(sceneIdx)
        void ctx.restoreStoryboardVideoPromptGenerateIfNeeded(sceneIdx)
        void ctx.restoreStoryboardVideoGenerateIfNeeded(sceneIdx)
        void ctx.loadRecommendedDurationForScene()
        if (!ctx.isStoryboardVideoPromptGeneratingForScene(sceneIdx)) {
            void ctx.loadStoryboardVideoPromptForScene()
            void ctx.loadStoryboardMultiVideoPromptForScene()
            ctx.loadStoryboardEdgeVideoPromptForScene()
        }
    }

    Object.assign(ctx, {
        props: () => propsRef.current,
        route: () => getRouteLikeSnapshot(),
        store: () => useCreationStore.getState(),
        emitOpenChange: (v: boolean) => propsRef.current.onOpenChange(v),
        emitUpdate: (sceneIdx: number, data: any) => propsRef.current.onUpdate(sceneIdx, data),
        emitJumpToStoryboardScript: (sceneIdx: number) =>
            propsRef.current.onJumpToStoryboardScript?.(sceneIdx),
        currentSceneIndex,
        viewMode,
        leftActiveTab,
        leftPanelLoading,
        rightPanelLoading,
        videoGenerateTargetKey,
        videoGenerateProgressText,
        selectedVideoIdx,
        showStoryboardScriptModal,
        scriptEditorKey,
        stepPanelImagesCache,
        selectReferenceModalOpen,
        imageToVideoPrompt,
        resolvedVideoPromptAssets,
        videoPromptProgrammaticSyncDepth,
        isGeneratingVideoPrompt,
        isSavingVideoPrompt,
        videoPromptGenerateTargetKey,
        multiParamPrompt,
        resolvedMultiParamPromptAssets,
        isGeneratingMultiParamPrompt,
        multiParamPromptGenerateTargetKey,
        edgeVideoPrompt,
        edgeVideoPromptByStoryboardId,
        referenceImages,
        nineGridEnabled,
        isImageToVideoSettingExpanded,
        activeImageToVideoSettingKey,
        selectedCameraMovement,
        cameraMovementDesc,
        selectedImageToVideoShootingTechnique,
        isMultiParamSettingExpanded,
        activeMultiParamSettingKey,
        multiParamShootingTechnique,
        isEdgeVideoSettingExpanded,
        firstFrameImage,
        lastFrameImage,
        edgeFrameImagesByStoryboardId,
        selectEdgeFrameModalOpen,
        edgeFramePickTarget,
        sceneImages,
        characterImages,
        propImages,
        otherImages,
        selectAssetModalOpen,
        selectMultiParamReferenceModalOpen,
        selectAssetModalType,
        showMaterialFromLibraryModal,
        materialLibraryCategoryKey,
        showVideoLibraryModal,
        imageToVideoModel,
        multiParamVideoModel,
        edgeVideoModel,
        gridVideoModel,
        imageToVideoModelDropdownExpanded,
        multiParamVideoModelDropdownExpanded,
        edgeVideoModelDropdownExpanded,
        gridVideoModelDropdownExpanded,
        cachedImageToVideoAgentModelCodes,
        cachedMultiParamAgentModelCodes,
        cachedGridVideoAgentModelCodes,
        initVideoModelGen,
        referenceAudios,
        referenceVideos,
        videoAspectRatio,
        videoDuration,
        videoCount,
        videoQuality,
        videoAudio,
        recommendedDurationSecondsRaw,
        isSettingFinalVideo,
        isDeletingRecord,
        playingVideoIdx,
        videoPreviewMediaReady,
        resumeStoryboardVideoFollowGen,
        resumeStoryboardVideoPromptFollowGen,
        activeStoryboardPromptFollowTaskIds: setsRef.current.promptTaskIds,
        activeStoryboardPromptFollowStoryboardIds: setsRef.current.promptStoryboardIds,
        modalOwnedVideoRecordsRefreshedIds: setsRef.current.refreshedIds,
        videoCanvasBodyRef,
        sceneTabBarRef,
        imageToVideoPanelRef,
        multiParamPanelRef,
        edgeVideoPanelRef,
        refreshHeaderTabs,
        scrollActiveSceneTabIntoView,
        syncSceneDetailAndRestore,
        scriptPanels: () => scriptPanelsRef.current,
        resolveScriptPanelForSceneIndex,
        currentStoryboardId,
        scriptRowLabel,
        currentSceneVideos,
        projectCreationMode: () => creationModeRef.current,
        getActiveStoryboardPanel,
        openStoryboardScriptEditor
    } satisfies Partial<VideoModalCtx>)

    useVideoModalSession(ctx)
    useVideoPreviewPlayback(ctx)
    useVideoModalRecords(ctx)
    useVideoModalPrompt(ctx)
    useVideoModalPromptFlows(ctx)
    useVideoModalModels(ctx)
    useVideoModalReferences(ctx)
    useVideoModalGenerate(ctx)
    useVideoModalGenerateActions(ctx)


    function getFirstVideo(index: number) {
        const list = propsRef.current.scenes[index]?.videos || []
        return list.find((v: any) => v.isStoryboardVideo) || null
    }

    function formatStoryboardVideoTabLabel(
        title: string,
        hasStoryboardVideo: boolean,
        index: number
    ): string {
        const raw = (title || '').trim()
        if (hasStoryboardVideo) {
            return (
                stripLegacyStoryboardGenerating(raw) ||
                raw ||
                translate('components.steps.edit.storyboard.video.modal.0338f0fa', {p0: (index + 1)})
            )
        }
        const unsetLabel = translate('components.steps.edit.storyboard.video.modal.unset-storyboard')
        if (hasLegacyStoryboardGenerating(raw)) {
            return replaceLegacyStoryboardGenerating(raw, unsetLabel)
        }
        const base = stripLegacyTrailingColon(raw).trim() || raw
        if (!base) return translate('components.steps.edit.storyboard.video.modal.47873373', {p0: (index + 1)})
        return base.includes(unsetLabel) || hasLegacyUnsetStoryboardLabel(base)
            ? base
            : translate('components.steps.edit.storyboard.video.modal.90fd9224', {p0: base})
    }

    function resolveSceneTabVideoUrl(sceneIdx: number, tabThumbnailUrl?: string): string {
        const fromTab = String(tabThumbnailUrl || '').trim()
        if (fromTab && !/\.(png|jpe?g|webp|gif|bmp|svg)(\b|$)/i.test(fromTab.split('?')[0]!)) {
            return fromTab
        }
        const main = String(getFirstVideo(sceneIdx)?.url ?? '').trim()
        if (main) return main
        const any = propsRef.current.scenes[sceneIdx]?.videos?.find((v: { url?: string }) =>
            String(v?.url || '').trim()
        )
        return String(any?.url ?? '').trim()
    }

    const headerTabsForDisplay = headerTabs.length
        ? headerTabs
        : props.scenes.map((scene, sceneIndex) => ({
            sceneIndex,
            storyboardId: Number.isFinite(Number(scene.storyboardId))
                ? Number(scene.storyboardId)
                : undefined,
            name: scene.name,
            thumbnailUrl: ctx.resolveSceneCoverImageUrl(sceneIndex),
            hasFinalAsset: !!getFirstVideo(sceneIndex)?.url
        }))

    const sceneTabsForHeader = headerTabsForDisplay.map((tab: any, i: number) => {
        const sceneIdx = Number.isFinite(Number(tab.sceneIndex)) ? Number(tab.sceneIndex) : i
        const mainFromScene = String(getFirstVideo(sceneIdx)?.url || '').trim()
        const fromTabOrScene = resolveSceneTabVideoUrl(sceneIdx, tab.thumbnailUrl)
        const videoUrl = mainFromScene || fromTabOrScene
        const hasMainVideo = tab.hasFinalAsset || !!videoUrl
        const tabThumb = String(tab.thumbnailUrl || '').trim()
        const coverFromScene = String(ctx.resolveSceneCoverImageUrl(sceneIdx) || '').trim()
        const {coverImageUrl, videoUrl: resolvedVideo} = resolveStoryboardModalTabMedia({
            tabThumbnailUrl: tabThumb,
            coverImageUrl: coverFromScene,
            videoUrl
        })
        return {
            storyboardId: tab.storyboardId,
            tabLabel: formatStoryboardVideoTabLabel(
                tab.name || props.scenes[sceneIdx]?.name || '',
                hasMainVideo || !!coverImageUrl,
                sceneIdx
            ),
            coverImageUrl,
            videoUrl: resolvedVideo || videoUrl,
            thumbnailUrl: resolvedVideo || videoUrl
        }
    })
    const sceneTabsForHeaderRef = useRef(sceneTabsForHeader)
    sceneTabsForHeaderRef.current = sceneTabsForHeader

    function switchScene(index: number) {
        if (index === currentSceneIndex.get()) return
        const keepSid = ctx.sceneStoryboardIdNum(index)
        ctx.suspendOtherStoryboardVideoModalFollows(keepSid)
        ctx.pauseAllVideoPreviews()
        playingVideoIdx.set(-1)
        ctx.clearVideoPreviewRefs()
        videoPreviewMediaReady.set({})
        showStoryboardScriptModal.set(false)
        leftPanelLoading.set(true)
        rightPanelLoading.set(true)
        currentSceneIndex.set(index)
        selectedVideoIdx.set(0)
        void syncSceneDetailAndRestore(index)
        setTimeout(() => {
            scrollActiveSceneTabIntoView()
            setTimeout(() => {
                leftPanelLoading.set(false)
                rightPanelLoading.set(false)
            }, TAB_SWITCH_SKELETON_MS)
        }, 0)
    }

    function handleCancel() {
        ctx.pauseAllVideoPreviews()
        playingVideoIdx.set(-1)
        ctx.clearVideoPreviewRefs()
        const posterUrls = [
            ...sceneTabsForHeaderRef.current.map((t) => String(t.videoUrl || '').trim()),
            ...currentSceneVideos().map((v: { url?: string }) => String(v?.url || '').trim())
        ].filter(Boolean)
        if (posterUrls.length) cancelPendingVideoPosters(posterUrls)
        const sid = Number(propsRef.current.scenes[currentSceneIndex.get()]?.storyboardId)
        if (Number.isFinite(sid) && sid > 0) {
            if (
                findStoryboardVideoGenTaskInScopes(ctx.store(), sid, ctx.route()) ||
                activeStoryboardVideoModalOwnedFollowIds.has(sid)
            ) {
                markStoryboardVideoModalUserDismissed(sid, ctx.storyboardVideoModalSessionScope())
            }
            activeStoryboardVideoModalOwnedFollowIds.delete(sid)
        }
        propsRef.current.onOpenChange(false)
    }


    const activeVideoModelValue = (() => {
        const tab = leftActiveTab.value
        if (tab === 'multiParam') return multiParamVideoModel.value
        if (tab === 'startEndFrame') return edgeVideoModel.value
        if (tab === 'gridVideo') return gridVideoModel.value
        return imageToVideoModel.value
    })()

    const cameraMovementOptionsValue = ctx.cameraMovementOptions()
    const shootingTechniqueOptionsValue = ctx.shootingTechniqueOptions()
    const multiParamGroupsValue = useMemo(
        () => ctx.multiParamPromptParamGroups(),
        [cameraMovementOptionsValue, shootingTechniqueOptionsValue]
    )
    const videoGroupsValue = useMemo(
        () => ctx.videoPromptParamGroups(),
        [cameraMovementOptionsValue, shootingTechniqueOptionsValue]
    )

    useVideoModalEffects(ctx, {
        open: props.open,
        sceneIndex: props.sceneIndex,
        scenesLength: props.scenes.length,
        scriptPanelsValue,
        creationModeValue,
        currentVideosValue: props.scenes[currentSceneIndex.value]?.videos,
        currentStoryboardIdValue: currentStoryboardId(),
        activeVideoModelValue,
        showAudioValue: ctx.videoConfigShowAudio(),
        i2vOptionsValue: ctx.imageToVideoModelOptions(),
        multiOptionsValue: ctx.multiParamVideoModelOptions(),
        edgeOptionsValue: ctx.edgeVideoModelOptions(),
        gridOptionsValue: ctx.gridVideoModelOptions(),
        multiParamGroupsValue,
        videoGroupsValue,
        syncLeftActiveTabForCreationMode
    })


    const panelLoading = leftPanelLoading.value || rightPanelLoading.value

    return (
        <Modal
            open={props.open}
            width="100vw"
            style={{top: 0, paddingBottom: 0, maxWidth: '100vw'}}
            footer={null}
            closable={false}
            mask={{closable: false}}
            wrapClassName="create-flow-modal edit-scene-image-modal edit-storyboard-video-modal"
            className="edit-scene-image-modal edit-storyboard-video-modal"
            onCancel={handleCancel}
        >
            <CreateEditorViewport className="edit-scene-image-container">
                <div className="modal-header">
                    <Button type="text" className="back-btn" onClick={handleCancel} icon={<ArrowLeftOutlined/>}>
                        <span>{translate('components.steps.edit.storyboard.video.modal.a10537c5')}</span>
                    </Button>
                    <HorizontalScrollTabBar
                        ref={sceneTabBarRef}
                        rootClass="scene-switcher"
                        trackClass="scene-switcher-track"
                    >
                        {sceneTabsForHeader.map((tab, index) => (
                            <div
                                key={tab.storyboardId ?? `scene-${index}`}
                                className={`scene-image-tab${currentSceneIndex.value === index ? ' active' : ''}`}
                                onClick={() => switchScene(index)}
                            >
                                <div className="scene-image-thumbnail">
                                    <StoryboardModalTabThumbnail
                                        generating={ctx.isSceneVideoGenerating(index)}
                                        coverImageUrl={tab.coverImageUrl}
                                        videoUrl={tab.videoUrl}
                                        isActive={currentSceneIndex.value === index}
                                    />
                                </div>
                                <span className="scene-label">{tab.tabLabel}</span>
                            </div>
                        ))}
                    </HorizontalScrollTabBar>
                </div>

                <div className="main-content-wrapper">
                    {panelLoading ? (
                        <VideoStageSkeleton/>
                    ) : (
                        <div className="figma-stage-layout video-stage-layout">
                            <VideoHistoryPanel ctx={ctx}/>
                            <VideoCanvasSection ctx={ctx}/>
                            <VideoConfigPanel ctx={ctx}/>
                        </div>
                    )}
                </div>
            </CreateEditorViewport>

            <VideoModalSubModals
                ctx={ctx}
                currentProjectId={currentProjectIdValue}
                currentEpisodeId={currentEpisodeIdValue}
                onSaveScript={handleSaveScriptFromVideoModal}
                onScriptTitleChange={handleScriptTitleFromVideoModal}
            />
        </Modal>
    )
}

export default EditStoryboardVideoModal
