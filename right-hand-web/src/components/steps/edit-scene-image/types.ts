import type {RefObject} from 'react'
import type {HorizontalScrollTabBarHandle} from '@/components/share/feedback/horizontal-scroll-tab-bar'
import type {followFormImageGenerateCardTask} from '@/hooks/use-form-image-generate-card-task'
import type {CreationStoreState, SceneModalSseTaskKind, SceneModalSseTaskSnapshot} from '@/stores/canvas/creation'
import type {AssetExtractType, BillingQuoteRequest, UserTaskDetailData} from '@/types/business-api'
import type {RouteLikeLocation} from '@/types/route-like'
import type {createFormImageTaskClaimOwner} from '@/utils/form-image-auto-use'
import type {ModalGenSessionScope} from '@/utils/modal-gen-session-scope'
import type {decideModalTaskOwnerCleanup, ModalTabSkeletonController} from '@/utils/modal-tab-sse-mutex'
import type {MultiAngleGeneratePayload} from '@/utils/multi-angle-camera-prompt'
import type {readSceneImageModalGenSession} from '@/utils/scene-image-modal-gen-session'
import type {Mirrored} from './use-mirrored'
import type {SceneModalImageActionsApi} from './use-scene-modal-image-actions'
import type {SceneModalImageListApi} from './use-scene-modal-image-list'
import type {SceneModalModelsApi} from './use-scene-modal-models'

export interface EditSceneImageModalScene {
    name: string
    images?: any[]
    setting?: string
}

export interface EditSceneImageModalProps {
    open: boolean
    sceneIndex: number
    initialImageIndex?: number | null
    scenes: EditSceneImageModalScene[]
    imageType?: 'scene' | 'character' | 'prop' | 'form'
    rpsAssetId?: number | null
    rpsFormIds?: number[]
    rpsAssetIdsByIndex?: Record<number, number | null>
    rpsFormIdsByIndex?: Record<number, number[]>
    formParentAssetType?: 'character' | 'prop' | null
    manualSettingEditBlockedTooltip?:
        | string
        | null
        | ((sceneIndex: number) => string | null | undefined)
    editorScopeKey?: string
    canAutoGenerateImage?: (sceneIndex: number) => boolean
    onAutoRegenerateImage?: (
        sceneIndex: number,
        imageIndex: number,
        image: unknown
    ) => void | Promise<void>
    resolveAutoRegenerateBillingRequest?: (
        sceneIndex: number,
        imageIndex: number,
        image: unknown
    ) => BillingQuoteRequest | null | Promise<BillingQuoteRequest | null>
    onOpenChange: (value: boolean) => void
    onUpdate: (sceneIndex: number, data: any, editorScopeKey?: string) => void
}

export type ResolvedEditSceneImageModalProps = EditSceneImageModalProps & {
    imageType: 'scene' | 'character' | 'prop' | 'form'
    rpsAssetId: number | null
    rpsFormIds: number[]
    formParentAssetType: 'character' | 'prop' | null
    manualSettingEditBlockedTooltip:
        | string
        | null
        | ((sceneIndex: number) => string | null | undefined)
    editorScopeKey: string
}

export type CanvasToolbarKey =
    | 'drawing'
    | 'regenerate'
    | 'chat'
    | 'hd'
    | 'camera'
    | 'add'
    | 'fourGrid'

export type SceneModalTaskOwner = {
    editorScopeKey: string
    taskId?: number | null
    liveGenScopeKey: string
}

export type DialogueSourceImage = { url: string; title?: string }

export type ModalScopeSnapshot = { editorScopeKey: string; assetId: number | null }

export type GenericModalTaskFollowResult =
    | { ok: true; completeData?: unknown; eventType?: 'complete' | 'partial_failed' }
    | { ok: false; errorMessage: string; completeData?: unknown; deferred?: boolean }

export type SceneModalTaskDetail = UserTaskDetailData
export type SceneModalTaskDetailLoader = (taskId: number) => Promise<SceneModalTaskDetail>

export type SceneModalUpscaleContext = {
    sceneIndex: number
    imageIndex: number
    editorScopeKey: string
    assetId: number | null
    taskId: number | null
}

export interface EditSceneImageModalBaseCtx {
    props: () => ResolvedEditSceneImageModalProps
    route: () => RouteLikeLocation
    store: () => CreationStoreState
    emitOpenChange: (value: boolean) => void

    currentSceneIndex: Mirrored<number>
    currentImageIndex: Mirrored<number>
    viewMode: { current: 'list' | 'card' }
    editingImageTitleIndex: Mirrored<number | null>
    editingImageTitle: Mirrored<string>
    dialogueSourceImages: Mirrored<DialogueSourceImage[]>
    dialogueInstructionHtml: Mirrored<string>
    showDialogueImportModal: Mirrored<boolean>
    localSceneImages: Mirrored<any[]>
    lockLocalSceneImagesFromRps: { current: boolean }
    showSceneSettingModal: Mirrored<boolean>
    sceneSettingContent: Mirrored<string>
    showAssetLibraryModal: Mirrored<boolean>
    showMultiAngleModal: Mirrored<boolean>
    multiAngleTargetIndex: { current: number | null }
    multiAngleImageUrl: Mirrored<string>
    addingSceneImageAtKey: Mirrored<string>
    cancellingAddAtKey: Mirrored<string>
    isSelectingSceneImage: Mirrored<boolean>
    selectedSceneImageIndex: Mirrored<number | null>
    addingAfterIndex: { current: number | null }
    pendingImage: { current: any | null }
    addedImageIds: Mirrored<Set<string>>
    showTouchEditModal: Mirrored<boolean>
    touchEditImageUrl: Mirrored<string>
    upscaleUiPhase: Mirrored<'idle' | 'running' | 'failed'>
    upscaleTargetKey: Mirrored<string>
    upscaleProgressText: Mirrored<string>
    upscaleFailedMessage: Mirrored<string>
    upscaleContext: { current: SceneModalUpscaleContext | null }
    canvasOverlayTaskKind: Mirrored<SceneModalSseTaskKind | null>
    isSceneSplitting: Mirrored<boolean>
    sceneSplitTargetKey: Mirrored<string>
    sceneSplitProgressText: Mirrored<string>
    leftPanelLoading: Mirrored<boolean>
    rightPanelLoading: Mirrored<boolean>
    tabSwitchSkeleton: ModalTabSkeletonController
    resumeSceneModalFollowGen: { current: number }
    sceneModalTabActivationGen: { current: number }
    initFormImageListSeq: { current: number }
    lastInitFormImageListKey: { current: string }
    sceneTabBarRef: RefObject<HorizontalScrollTabBarHandle | null>
    mainContentRef: RefObject<HTMLElement | null>
    imageRefs: { current: Array<HTMLElement | null> }
    sceneModalFormImageClaimOwner: ReturnType<typeof createFormImageTaskClaimOwner>

    scrollActiveSceneTabIntoView: () => void
    addImageButtonLabel: () => string
    getImageTitleFallback: (index: number) => string
    isSceneEditMode: () => boolean
    rpsAssetIdForSceneIndex: (sceneIdx: number) => number | null
    activeRpsAssetId: () => number | null
    rpsFormIdsForSceneIndex: (sceneIdx: number) => number[]
    activeRpsFormIds: () => number[]
    resolveFormIdForSceneIndex: (sceneIdx: number) => number | null
    buildCanvasOverlayKey: (sceneIdx: number, imgIdx: number) => string
    emitSceneUpdate: (sceneIndex: number, data: any, scopeKey?: string) => void
    buildEditorScopeKeyForSceneIndex: (sceneIdx: number) => string
    captureModalScopeSnapshot: (sceneIdx?: number) => ModalScopeSnapshot
    isSameModalScope: (snapshot: ModalScopeSnapshot) => boolean
    cloneScenesForTask: () => EditSceneImageModalScene[]
    resolveSceneModalAssetType: () => AssetExtractType
    currentScene: () => EditSceneImageModalScene
    currentSceneImages: () => any[]
    currentImg: () => any | null
    applyCurrentFormImageEditPrefill: () => void
    preserveDialogueComposer: { current: boolean }
    releaseDialogueComposerPreserve: () => void
    switchScene: (index: number) => void
    switchImage: (index: number) => Promise<void>
    showToolbarSettingCard: () => boolean
    isSettingCardTypeSupported: () => boolean
    whiteBaseImageReadyForSettingCard: () => boolean
}

export interface SceneModalTaskStateApi {
    activeSceneModalFollowScopeKeys: Set<string>
    sceneModalSessionScope: () => ModalGenSessionScope | null
    sceneModalTaskCleanupDecision: (owner: SceneModalTaskOwner) => {
        decision: ReturnType<typeof decideModalTaskOwnerCleanup>
        sessionScope: ModalGenSessionScope | null
    }
    canClearSceneModalTaskUi: (owner: SceneModalTaskOwner) => boolean
    clearSceneModalTaskStateIfOwned: (
        owner: SceneModalTaskOwner,
        options?: { sceneIdx?: number }
    ) => boolean
    claimFormImagesForModal: (
        taskId: number,
        taskType: unknown,
        completeData: unknown
    ) => Promise<unknown>
    suspendSceneModalFollowsExceptEditorScope: (keepEditorScopeKey: string) => void
    showUpscaleFailedOverlay: () => boolean
    isCanvasTaskOverlayActive: (sceneIdx: number, imgIdx: number) => boolean
    showCanvasTaskRunningOverlay: () => boolean
    sceneGenerateOverlayText: () => string
    showSettingCardToolbarLoading: () => boolean
    showUpscaleToolbarLoading: () => boolean
    showMultiViewToolbarLoading: () => boolean
    showCurrentGeneratingPlaceholder: () => boolean
    resolveActiveSceneModalTaskKind: (sceneIdx: number) => SceneModalSseTaskKind | null
    showGenerateFooterButtonLoading: () => boolean
    clearUpscaleOverlay: () => void
    resolvePersistedSceneModalSseTask: (editorScopeKey: string) => SceneModalSseTaskSnapshot | null
    rebuildPersistedFromSession: (sceneIdx: number) => SceneModalSseTaskSnapshot | null
    syncExternalGeneratingForModalScope: (sceneIdx: number) => void
    slotHasLoadedImagesForModal: (sceneIdx: number) => boolean
    markExternalGeneratingCompleteForModalScope: (sceneIdx: number) => void
    clearStaleSceneModalGeneratingState: (
        sceneIdx: number,
        isCurrent?: () => boolean
    ) => Promise<void>
    clearExternalGeneratingForModalScope: (sceneIdx: number) => void
    collectModalFormIdsForSceneIndex: (sceneIdx: number) => number[]
    isEditorScopeGeneratingExternally: (sceneIdx: number) => boolean
    resolveImageIdxByRpsImageId: (imageId: number) => number
    currentModalLiveGenScopeKey: () => string
    addModalFollowLock: (editorScopeKey: string, liveGenScopeKey?: string) => void
    hasModalFollowLock: (editorScopeKey: string, liveGenScopeKey?: string) => boolean
    deleteModalFollowLock: (editorScopeKey: string, liveGenScopeKey?: string) => void
    resetSceneModalDeferredRestoreState: () => void
    handleDeferredSceneModalFollow: (opts: {
        sceneIdx: number
        editorScopeKey: string
        liveGenScopeKey?: string
        errorMessage?: unknown
    }) => boolean
    applyCanvasProgressIfCurrent: (opts: {
        liveGenScopeKey: string
        editorScopeKey: string
        taskId?: number | null
        text: string
    }) => void
    persistSceneModalSseTask: (
        sceneIdx: number,
        imageIdx: number,
        taskKind: SceneModalSseTaskKind,
        taskId: number,
        extra?: {
            formId?: number | null
            imageId?: number | null
            message?: string
            stepTitle?: string
        }
    ) => void
    beginCanvasTaskOverlay: (
        sceneIdx: number,
        imgIdx: number,
        progressText: string,
        taskKind?: SceneModalSseTaskKind | null
    ) => void
    endCanvasTaskOverlay: (sceneIdx: number, imgIdx: number) => void
    readSessionForScene: (sceneIdx: number) => ReturnType<typeof readSceneImageModalGenSession>
    clearLocalGeneratingPlaceholders: () => void
    clearSceneModalGeneratingUi: (sceneIdx: number) => void
    ensureGeneratingPlaceholderImage: (sceneIdx: number) => void
    finalizeLocalImagesWhileGenerating: (mapped: any[]) => any[]
    isSceneModalImageGenerating: (sceneIdx: number) => boolean
    isHistoryItemGenerating: (imageIndex: number) => boolean
    syncSceneModalSseProgress: (
        snap: SceneModalSseTaskSnapshot,
        p: { message?: string; stepTitle?: string },
        liveGenScopeKey?: string
    ) => void
    primeSceneModalLoadingUi: (sceneIdx: number) => void
    ensureModalLoadingRestored: (sceneIdx: number, isCurrent?: () => boolean) => Promise<void>
}

export interface SceneModalTaskRestoreApi {
    restoreSceneModalSseIfNeeded: (
        sceneIdx: number,
        options?: { loadingStateReady?: boolean; isCurrent?: () => boolean }
    ) => Promise<void>
    activateSceneModalTab: (
        sceneIdx: number,
        options?: { forceImageRefresh?: boolean }
    ) => Promise<void>
    runSceneModalSseFollow: (
        snap: SceneModalSseTaskSnapshot,
        opts?: { silentComplete?: boolean }
    ) => Promise<void>
    applySettingCardGenerateSuccess: (
        result: { imageUrl: string; imageId: number | null },
        opts?: {
            silentComplete?: boolean
            skipClaim?: boolean
            taskId?: number | null
            isCurrent?: () => boolean
        }
    ) => Promise<void>
    resolveSettingCardFollowResult: (
        taskId: number,
        result: Awaited<ReturnType<typeof followFormImageGenerateCardTask>>
    ) => Promise<Awaited<ReturnType<typeof followFormImageGenerateCardTask>>>
}

export interface SceneModalGenerateApi {
    handleStartDialogueGenerate: () => Promise<void>
    showSceneSplitOverlay: () => boolean
    showSceneSplitToolbarLoading: () => boolean
    handleSceneSplitFourGrid: (index: number) => Promise<void>
    handleDialogueImage: (index: number) => void
    handleSettingCardSelect: (payload: {
        agentCode?: string
        modelCode?: string
        imageIndex: number
    }) => Promise<void>
    handleUpscaleModelSelect: (payload: {
        modelCode: string
        resolution: string
        imageIndex: number
    }) => Promise<void>
    handleMultiAngle: (index: number) => void
    handleMultiAngleGenerate: (payload: MultiAngleGeneratePayload) => Promise<void>
}

export interface EditSceneImageControllerExtras {
    currentImageDisplayTitle: () => string
    handlePreviewCanvasImage: () => void
    handleOpenSceneSetting: () => void
    handleSettingModalSyncSceneTitle: (fullDisplayName: string) => void
    handleSaveSceneSetting: (content: string) => void
    handleSaveAndUpdateSceneSetting: (content: string) => void
    getFirstSceneImage: (sceneIndex: number) => any | null
    handleAddSceneImageAfter: (index: number) => void
    selectSceneImageFromTab: (sceneIndex: number) => void
    cancelSelectSceneImage: () => void
    handleCancel: () => void
    setImageRef: (el: any, index: number) => void
    showTouchEditToolbar: boolean
}

export type EditSceneImageModalCtx = EditSceneImageModalBaseCtx &
    SceneModalModelsApi &
    SceneModalImageListApi &
    SceneModalImageActionsApi &
    SceneModalTaskStateApi &
    SceneModalTaskRestoreApi &
    SceneModalGenerateApi
