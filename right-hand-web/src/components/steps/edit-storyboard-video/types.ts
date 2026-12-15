import type {RefObject} from 'react'
import type {AsyncPromptApplyTicket} from '@/utils/async-prompt-apply-guard'
import type {HorizontalScrollTabBarHandle} from '@/components/share/feedback/horizontal-scroll-tab-bar'
import type {ModelOption} from '@/components/steps/model-select-dropdown'
import type {ParamSettingsConfirmPayload} from '@/components/steps/storyboard-param-settings-modal'
import type {CreationLiveGenScopeCtx} from '@/hooks/use-creation-live-gen-scope-guard'
import type {CreationStoreState} from '@/stores/canvas/creation'
import type {StoryboardPanel} from '@/types/creation'
import type {StoryboardRecordRow, UserModelListItem} from '@/types/business-api'
import type {RouteLikeLocation} from '@/types/route-like'
import type {StoryboardVideoModalTabKey} from '@/utils/creation-mode-ui-rules'
import type {ModalGenSessionScope} from '@/utils/modal-gen-session-scope'
import type {SelectOption} from '@/utils/model-capability'
import type {ReferenceMediaItem} from '@/utils/reference-media-item'
import type {PromptAssetItem} from '@/utils/storyboard-prompt-asset-ref'
import type {StoryboardGeneratePanelHandle} from '../storyboard-generate-panel'
import type {Mirrored} from './use-mirrored'

export interface EditStoryboardVideoModalScene {
    name: string
    videos?: any[]
    scriptContent?: string
    scriptPanelTitle?: string
    storyboardId?: number | string
    storyboardImages?: any[]
}

export interface EditStoryboardVideoModalProps {
    open: boolean
    sceneIndex: number
    scenes: EditStoryboardVideoModalScene[]
    editorScopeKey?: string
    onOpenChange: (value: boolean) => void
    onJumpToStoryboardScript?: (sceneIndex: number) => void
    onUpdate: (
        sceneIndex: number,
        data: { name?: string; videos?: any[]; scriptContent?: string; scriptTitle?: string; title?: string }
    ) => void
}

export type ResolvedEditStoryboardVideoModalProps = EditStoryboardVideoModalProps & {
    editorScopeKey: string
}

export type VideoTaskKind = 'i2v' | 'multi' | 'edge' | 'grid'

export type VideoPromptGenTaskKind =
    | 'video-prompt-gen'
    | 'grid-video-prompt-gen'
    | 'multi-video-prompt-gen'

export type ImageToVideoSettingKey = 'cameraMovement' | 'shootingTechnique'

export type EdgeFrameImage = {
    id?: string | number
    url?: string
    thumbnail?: string
    title?: string
    name?: string
    _fromServer?: boolean
    _serverRow?: { id?: number }
}

export type SelectAssetModalType =
    | 'scene'
    | 'character'
    | 'prop'
    | 'pose'
    | 'expression'
    | 'effect'
    | 'draft'
    | 'other'

export type ReferenceImageItem = {
    id?: string
    url?: string
    thumbnail?: string
    title?: string
    name?: string
}

export interface VideoModalBaseCtx {
    props: () => ResolvedEditStoryboardVideoModalProps
    route: () => RouteLikeLocation
    store: () => CreationStoreState
    emitOpenChange: (value: boolean) => void
    emitUpdate: ResolvedEditStoryboardVideoModalProps['onUpdate']
    emitJumpToStoryboardScript: (sceneIndex: number) => void

    currentSceneIndex: Mirrored<number>
    viewMode: Mirrored<'list' | 'card'>
    leftActiveTab: Mirrored<StoryboardVideoModalTabKey>
    leftPanelLoading: Mirrored<boolean>
    rightPanelLoading: Mirrored<boolean>
    videoGenerateTargetKey: Mirrored<string>
    videoGenerateProgressText: Mirrored<string>
    selectedVideoIdx: Mirrored<number>
    showStoryboardScriptModal: Mirrored<boolean>
    scriptEditorKey: Mirrored<number>
    stepPanelImagesCache: Mirrored<Record<number, any[]>>
    selectReferenceModalOpen: Mirrored<boolean>

    imageToVideoPrompt: Mirrored<string>
    resolvedVideoPromptAssets: Mirrored<PromptAssetItem[]>
    videoPromptProgrammaticSyncDepth: Mirrored<number>
    isGeneratingVideoPrompt: Mirrored<boolean>
    isSavingVideoPrompt: Mirrored<boolean>
    videoPromptGenerateTargetKey: Mirrored<string>
    multiParamPrompt: Mirrored<string>
    resolvedMultiParamPromptAssets: Mirrored<PromptAssetItem[]>
    isGeneratingMultiParamPrompt: Mirrored<boolean>
    multiParamPromptGenerateTargetKey: Mirrored<string>
    edgeVideoPrompt: Mirrored<string>
    edgeVideoPromptByStoryboardId: Mirrored<Record<string, string>>

    referenceImages: Mirrored<ReferenceImageItem[]>
    nineGridEnabled: Mirrored<boolean>
    isImageToVideoSettingExpanded: Mirrored<boolean>
    activeImageToVideoSettingKey: Mirrored<ImageToVideoSettingKey | null>
    selectedCameraMovement: Mirrored<{ key: string; value: string } | null>
    cameraMovementDesc: Mirrored<string>
    selectedImageToVideoShootingTechnique: Mirrored<{ key: string; value: string } | null>

    isMultiParamSettingExpanded: Mirrored<boolean>
    activeMultiParamSettingKey: Mirrored<string | null>
    multiParamShootingTechnique: Mirrored<{ key: string; value: string } | null>

    isEdgeVideoSettingExpanded: Mirrored<boolean>
    firstFrameImage: Mirrored<EdgeFrameImage | null>
    lastFrameImage: Mirrored<EdgeFrameImage | null>
    edgeFrameImagesByStoryboardId: Mirrored<
        Record<string, { first: EdgeFrameImage | null; last: EdgeFrameImage | null }>
    >
    selectEdgeFrameModalOpen: Mirrored<boolean>
    edgeFramePickTarget: Mirrored<'first' | 'last'>

    sceneImages: Mirrored<any[]>
    characterImages: Mirrored<any[]>
    propImages: Mirrored<any[]>
    otherImages: Mirrored<any[]>

    selectAssetModalOpen: Mirrored<boolean>
    selectMultiParamReferenceModalOpen: Mirrored<boolean>
    selectAssetModalType: Mirrored<SelectAssetModalType>
    showMaterialFromLibraryModal: Mirrored<boolean>
    materialLibraryCategoryKey: Mirrored<string>
    showVideoLibraryModal: Mirrored<boolean>

    imageToVideoModel: Mirrored<string>
    multiParamVideoModel: Mirrored<string>
    edgeVideoModel: Mirrored<string>
    gridVideoModel: Mirrored<string>
    imageToVideoModelDropdownExpanded: Mirrored<boolean>
    multiParamVideoModelDropdownExpanded: Mirrored<boolean>
    edgeVideoModelDropdownExpanded: Mirrored<boolean>
    gridVideoModelDropdownExpanded: Mirrored<boolean>
    cachedImageToVideoAgentModelCodes: { current: string[] }
    cachedMultiParamAgentModelCodes: { current: string[] }
    cachedGridVideoAgentModelCodes: { current: string[] }
    initVideoModelGen: { current: number }

    referenceAudios: Mirrored<ReferenceMediaItem[]>
    referenceVideos: Mirrored<ReferenceMediaItem[]>
    videoAspectRatio: Mirrored<string>
    videoDuration: Mirrored<string>
    videoCount: Mirrored<number>
    videoQuality: Mirrored<string>
    videoAudio: Mirrored<string>
    recommendedDurationSecondsRaw: Mirrored<number | null>

    isSettingFinalVideo: Mirrored<boolean>
    isDeletingRecord: Mirrored<boolean>

    playingVideoIdx: Mirrored<number>
    videoPreviewMediaReady: Mirrored<Record<number, boolean>>

    resumeStoryboardVideoFollowGen: { current: number }
    resumeStoryboardVideoPromptFollowGen: { current: number }
    activeStoryboardPromptFollowTaskIds: Set<number>
    activeStoryboardPromptFollowStoryboardIds: Set<number>
    modalOwnedVideoRecordsRefreshedIds: Set<number>

    videoCanvasBodyRef: RefObject<HTMLDivElement | null>
    sceneTabBarRef: RefObject<HorizontalScrollTabBarHandle | null>
    imageToVideoPanelRef: RefObject<StoryboardGeneratePanelHandle | null>
    multiParamPanelRef: RefObject<StoryboardGeneratePanelHandle | null>
    edgeVideoPanelRef: RefObject<StoryboardGeneratePanelHandle | null>

    refreshHeaderTabs: (force?: boolean) => Promise<void>
    scrollActiveSceneTabIntoView: () => void
    syncSceneDetailAndRestore: (sceneIdx: number) => Promise<void>
    scriptPanels: () => StoryboardPanel[]
    resolveScriptPanelForSceneIndex: (sceneIdx: number) => StoryboardPanel | undefined
    currentStoryboardId: () => number | null
    scriptRowLabel: () => string
    currentSceneVideos: () => any[]
    projectCreationMode: () => string
    getActiveStoryboardPanel: () => StoryboardGeneratePanelHandle | null
    openStoryboardScriptEditor: () => void
}

export interface VideoModalSessionApi {
    resolveStoryboardIdForSceneIndex: (sceneIdx: number) => string
    storyboardVideoModalSessionScope: () => ModalGenSessionScope | null
    suspendLateModalVideoFollowIfScopeChanged: (taskId: number, taskScope: CreationLiveGenScopeCtx) => void
    overlayKeyParts: (
        sceneIdx: number,
        taskKind: string
    ) => { editorScopeKey: string; sceneIdx: number; entityId: string; itemIdx: number; taskKind: string }
    sceneStoryboardIdNum: (sceneIdx: number) => number | null
    defaultVideoProgressTextForTaskKind: (taskKind?: string) => string
    normalizeModalVideoGenTaskKind: (raw: unknown) => VideoTaskKind
    readSessionForScene: (sceneIdx: number) => ReturnType<
        typeof import('@/utils/storyboard-video-modal-gen-session').readStoryboardVideoModalGenSession
    >
    resolveModalVideoGenOwnerSceneIdx: (storyboardId: number) => number | null
    isModalVideoGenOwnerScene: (sceneIdx: number) => boolean
    shouldRestoreStoryboardVideoGenerate: (sceneIdx: number) => boolean
    resolveVideoGenTaskSnapshotForStoryboard: (
        storyboardId: number,
        sceneIdx: number
    ) => { persisted: any; taskId: number | null; taskKind: VideoTaskKind }
    hasStoryboardVideoPendingState: (storyboardId: number) => boolean
    isStoryboardVideoGenerationInProgress: (storyboardId: number | null | undefined) => boolean
    removeLocalGeneratingPlaceholders: (videos: any[]) => any[]
    ensureGeneratingPlaceholderVideo: (sceneIdx: number) => void
    clearLocalGeneratingPlaceholdersForScene: (sceneIdx: number) => void
    finalizeMappedVideosWhileGenerating: (sceneIdx: number, mapped: any[]) => any[]
    clearModalStoryboardVideoLoadingUi: (storyboardId: number, sceneIdx: number, taskKind?: VideoTaskKind) => void
    primeStoryboardVideoLoadingUi: (sceneIdx: number) => void
    ensurePendingStoryboardVideoLoadingPlaceholders: (focusSceneIdx: number) => void
    ensureModalVideoLoadingRestored: (sceneIdx: number) => Promise<void>
    isSceneVideoGenerating: (sceneIdx: number) => boolean
    clearVideoGenerateOverlayForScene: (sceneIdx: number, taskKind?: VideoTaskKind) => void
    isVideoCanvasItemGenerating: (videoIndex: number) => boolean
    resolveGeneratingVideoIndex: () => number
    scrollVideoCanvasToIndex: (sceneIdx: number, index: number) => void
    selectHistoryVideo: (idx: number) => void
    isHistoryVideoMain: (videoIndex: number) => boolean
    canSetMainFromHistory: (videoIndex: number) => boolean
    isHistoryVideoItemGenerating: (videoIndex: number) => boolean
    suspendOtherStoryboardVideoModalFollows: (keepStoryboardId: number | null) => void
    storyboardVideoBizErr: (e: unknown) => string
    showImageToVideoGenerateLoadingGet: () => boolean
    showMultiParamGenerateLoadingGet: () => boolean
    showEdgeVideoGenerateLoadingGet: () => boolean
    showGridVideoGenerateLoadingGet: () => boolean
}

export interface VideoModalRecordsApi {
    mapRecordRowToVideoItem: (r: StoryboardRecordRow) => any
    fetchProjectRecordsForStoryboard: (
        storyboardId: number,
        type: 'image' | 'video',
        options?: { force?: boolean }
    ) => Promise<StoryboardRecordRow[]>
    refreshVideoRecords: (sceneIdx: number, options?: { focusLatest?: boolean; force?: boolean }) => Promise<void>
    refreshVideoRecordsFresh: (sceneIdx: number, options?: { focusLatest?: boolean }) => Promise<void>
    applyTerminalVideoItemsToScene: (sceneIdx: number, data: unknown) => void
    refreshStepPanelImagesForReference: (sceneIdx?: number) => Promise<void>
    localStoryboardImagesForScene: (sceneIdx: number) => any[]
    setAsStoryboardVideo: (idx: number) => Promise<void>
    unsetAsStoryboardVideo: (idx: number) => Promise<void>
    handleSetMainFromHistory: (videoIndex: number) => Promise<void>
    canDeleteHistoryVideo: (video: any) => boolean
    handleDeleteVideo: (videoIndex: number) => void
    handleUploadLocalVideo: () => void
    handleOpenVideoLibrary: () => void
    handleVideoLibraryImport: (asset: any) => void
    formatDate: (dateString: string) => string
}

export interface VideoModalGenerateApi {
    runStoryboardVideoGenerateForScene: (
        sceneIdx: number,
        opts: {
            taskKind: VideoTaskKind
            submitImageVideoBody?: any
            submitMultiBody?: any
            submitEdgeBody?: any
            submitGridBody?: any
            resumeTaskId?: number
            progressSubmit?: string
            progressRunning?: string
            silentComplete?: boolean
        }
    ) => Promise<void>
    restoreStoryboardVideoGenerateIfNeeded: (sceneIdx: number) => Promise<void>
    syncStoryboardVideoGenerateUiAfterSettled: (
        sceneIdx: number,
        options?: { forceRefresh?: boolean }
    ) => Promise<void>
    handleStoryboardVideoGenSettledEvent: (event: Event) => void
    handleGlobalTasksUpdatedForVideoModal: () => void
    shouldSkipStoryboardVideoRestore: (storyboardId: number, taskId?: number | null) => boolean
}

export interface VideoModalGenerateActionsApi {
    handleImageToVideoStartGenerate: () => Promise<void>
    handleGridVideoStartGenerate: () => Promise<void>
    handleMultiParamStartGenerate: () => Promise<void>
    handleEdgeVideoStartGenerate: () => Promise<void>
    persistVideoGenerateSettings: (modelName: string) => void
}

export interface VideoModalPromptApi {
    imageToVideoPromptPlain: () => string
    multiParamPromptPlain: () => string
    edgeVideoPromptPlain: () => string
    videoPromptParamGroups: () => any[]
    multiParamPromptParamGroups: () => any[]
    ensureDictLoaded: () => Promise<void>
    cameraMovementOptions: () => any[]
    shootingTechniqueOptions: () => any[]
    aspectRatioEnumOptions: () => { value: string; label: string }[]
    showGeneratingVideoPromptForScene: () => boolean
    showGeneratingMultiParamPromptForScene: () => boolean
    isStoryboardVideoPromptGeneratingForScene: (sceneIdx?: number) => boolean
    applyVideoPromptFromApi: (
        plain: string,
        ticket?: AsyncPromptApplyTicket
    ) => Promise<boolean>
    applyMultiParamPromptFromApi: (
        plain: string,
        ticket?: AsyncPromptApplyTicket
    ) => Promise<boolean>
    beginVideoPromptApply: (
        channel: 'imageToVideo' | 'multiParam',
        storyboardId: number
    ) => AsyncPromptApplyTicket
    invalidateVideoPromptApply: (channel: 'imageToVideo' | 'multiParam') => void
    handleImageToVideoPromptEditorChange: (value: string) => void
    handleMultiParamPromptEditorChange: (value: string) => void
    handleEdgeVideoPromptEditorChange: (value: string) => void
    loadStoryboardVideoPromptForScene: () => Promise<void>
    loadStoryboardMultiVideoPromptForScene: () => Promise<void>
    loadStoryboardEdgeVideoPromptForScene: () => void
    saveEdgeVideoPromptToCache: (storyboardId: string | number | null | undefined) => void
    handleSaveVideoPrompt: () => Promise<void>
    copyImageToVideoPrompt: () => void
    copyMultiParamPrompt: () => void
    copyEdgeVideoPrompt: () => void
    copyCameraDesc: () => void
    writePromptPlainToActiveEditor: (plain: string) => void
    applyImportedReferenceAudios: (audios: ReferenceMediaItem[]) => void
    removeReferenceAudioAt: (index: number) => Promise<void>
    applyImportedReferenceVideos: (videos: ReferenceMediaItem[]) => void
    removeReferenceVideoAt: (index: number) => void
    applyVideoParamSelectionsFromPlain: (plain: string) => void
}

export interface VideoModalPromptFlowsApi {
    restoreStoryboardVideoPromptGenerateIfNeeded: (sceneIdx: number) => Promise<void>
    handleImageToVideoGeneratePrompt: () => Promise<void>
    handleMultiParamGeneratePrompt: () => Promise<void>
}

export interface VideoModalModelsApi {
    imageToVideoModelOptions: () => ModelOption[]
    multiParamVideoModelOptions: () => ModelOption[]
    edgeVideoModelOptions: () => ModelOption[]
    gridVideoModelOptions: () => ModelOption[]
    selectedImageToVideoModel: () => ModelOption
    selectedMultiParamVideoModel: () => ModelOption
    selectedEdgeVideoModel: () => ModelOption
    selectedGridVideoModel: () => ModelOption
    activeVideoModelGet: () => string
    videoRawModelList: () => UserModelListItem[]
    activeVideoRawModel: () => UserModelListItem | null
    activeVideoPromptMaxLength: (prompt: string) => number
    handleSelectImageToVideoModel: (model: ModelOption) => void
    handleSelectMultiParamVideoModel: (model: ModelOption) => void
    handleSelectEdgeVideoModel: (model: ModelOption) => void
    handleSelectGridVideoModel: (model: ModelOption) => void
    initVideoModelOptions: () => Promise<void>
    reapplyVideoModelDefaultIfEmpty: () => void
    applySavedVideoGenerateSettings: () => void
    resolveCurrentGenerateAudio: () => boolean
    syncVideoSettingsToModel: () => void
    applyRecommendedVideoDuration: () => void
    loadRecommendedDurationForScene: (options?: { force?: boolean }) => Promise<void>
    refreshRecommendedDurationAfterPromptGenerate: (storyboardId: number) => Promise<void>
    videoConfigShowDuration: () => boolean
    videoConfigShowAudio: () => boolean
    videoDurationTip: () => string
    videoAspectRatioOptions: () => SelectOption<string>[]
    videoDurationOptions: () => SelectOption<string>[]
    videoCountOptions: () => SelectOption<number>[]
    videoQualityOptions: () => SelectOption<string>[]
    videoAudioOptions: () => SelectOption<string>[]
    resolveImageVideoPromptAgentCode: () => string
    resolveGridVideoPromptAgentCode: () => string
    resolveMultiVideoPromptAgentCode: () => string
}

export interface VideoModalReferencesApi {
    referenceImageGet: () => ReferenceImageItem | null
    setReferenceImage: (v: ReferenceImageItem | null) => void
    resetStoryboardReferenceState: () => void
    applyDefaultStoryboardReferenceImages: (sceneIdx: number) => void
    resolveDefaultStoryboardReferenceImage: (sceneIdx: number) => ReferenceImageItem | null
    syncResolvedPromptAssetsToImportReferences: (
        assets: PromptAssetItem[],
        mode: 'imageToVideo' | 'multiParam'
    ) => void
    collectReferenceImageUrls: () => string[]
    validateImageToVideoReferenceImages: (images: string[]) => boolean
    normalizeImageToVideoReferenceItems: <T extends { url?: string; thumbnail?: string }>(items: T[]) => T[]
    resolveBaseImageRecordId: () => number | undefined
    handleImportReference: () => void
    handleMultiParamImportReference: () => void
    onSelectReferenceConfirm: (items: any[]) => void
    onSelectMultiParamReferenceConfirm: (items: any[]) => void
    onSelectAssetConfirm: (items: any[]) => void
    onSelectEdgeFrameConfirm: (items: any[]) => void
    openSelectAssetModal: (type: SelectAssetModalType) => void
    handleMaterialLibraryOtherImport: (assets: any[]) => void
    removeMultiParamAssetReference: (index: number) => void
    removeReferenceImageAt: (index: number) => void
    clearReferenceImage: () => void
    previewReferenceImage: (ref: { url?: string; thumbnail?: string }) => void
    onPreviewReferenceImage: () => void
    previewAssetImage: (img: any) => void
    removeOtherImage: (index: number) => void
    inferMultiParamAssetType: (item: any) => 'scene' | 'character' | 'prop' | 'other'
    onEdgeFrameCardClick: (target: 'first' | 'last') => void
    clearEdgeFrame: (target: 'first' | 'last') => void
    swapEdgeFrames: () => void
    buildEdgeFrameApiFields: (
        frame: EdgeFrameImage | null,
        role: 'first' | 'last'
    ) => { firstImageUrl?: string; lastImageUrl?: string; firstImageRecordId?: number; lastImageRecordId?: number }
    validateEdgeFrameImages: () => boolean
    showEdgeFrameSwap: () => boolean
    applyImageToVideoParamSettingsConfirm: (payload: ParamSettingsConfirmPayload) => void
    applyMultiParamSettingsConfirm: (payload: ParamSettingsConfirmPayload) => void
    referenceStepTabName: () => string
    currentPanelStoryboardImages: () => any[]
    storyboardScriptAssetGroups: () => { label: string; images: any[] }[]
    resolveSceneCoverImageUrl: (sceneIdx: number) => string
    cleanStoryboardScriptTabLabel: (raw: string, fallbackIndex: number) => string
}

export interface VideoPreviewPlaybackApi {
    setVideoPreviewRef: (el: unknown, idx: number) => void
    getVideoPreviewEl: (idx: number) => HTMLVideoElement | null
    markVideoPreviewMediaReady: (idx: number) => void
    pauseAllVideoPreviews: (exceptIdx?: number) => void
    clearVideoPreviewRefs: () => void
    toggleVideoPreviewPlayback: (idx: number) => Promise<void>
    toggleSelectedVideoPreviewPlayback: () => void
    onVideoPreviewEnded: (idx: number) => void
    onVideoPreviewPause: (idx: number) => void
    handleFullscreenVideo: (idx: number) => Promise<void>
    handleDownloadVideo: (idx: number, v: any) => void
}

export type VideoModalCtx = VideoModalBaseCtx &
    VideoModalSessionApi &
    VideoModalRecordsApi &
    VideoModalGenerateApi &
    VideoModalGenerateActionsApi &
    VideoModalPromptApi &
    VideoModalPromptFlowsApi &
    VideoModalModelsApi &
    VideoModalReferencesApi &
    VideoPreviewPlaybackApi
