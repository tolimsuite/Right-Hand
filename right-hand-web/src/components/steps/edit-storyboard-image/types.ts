import type {RefObject} from 'react'
import type {HorizontalScrollTabBarHandle} from '@/components/share/feedback/horizontal-scroll-tab-bar'
import type {CreationStoreState} from '@/stores/canvas/creation'
import type {UserModelListItem} from '@/types/business-api'
import type {RouteLikeLocation} from '@/types/route-like'
import type {PromptAssetItem} from '@/utils/storyboard-prompt-asset-ref'
import type {StoryboardGeneratePanelHandle} from '../storyboard-generate-panel'
import type {Mirrored} from './use-mirrored'
import type {StoryboardModalCanvasOverlayApi} from './use-storyboard-modal-canvas-overlay'
import type {StoryboardModalDialogueApi} from './use-storyboard-modal-dialogue'
import type {StoryboardModalGenerateApi} from './use-storyboard-modal-generate'
import type {StoryboardModalImageActionsApi} from './use-storyboard-modal-image-actions'
import type {StoryboardModalModelsApi} from './use-storyboard-modal-models'
import type {StoryboardModalPromptApi} from './use-storyboard-modal-prompt'
import type {StoryboardModalRecordsApi} from './use-storyboard-modal-records'
import type {StoryboardModalSessionStateApi} from './use-storyboard-modal-session-state'

export interface EditStoryboardImageModalScene {
    name: string
    images?: any[]
    scriptContent?: string
    storyboardId?: number | string
}

export interface EditStoryboardImageModalProps {
    open: boolean
    sceneIndex: number
    initialImageIndex?: number | null
    scenes: EditStoryboardImageModalScene[]
    editorScopeKey?: string
    onOpenChange: (value: boolean) => void
    onUpdate: (sceneIndex: number, data: any) => void
}

export type ResolvedEditStoryboardImageModalProps = EditStoryboardImageModalProps & {
    editorScopeKey: string
}

export type CanvasToolbarKey = 'drawing' | 'chat' | 'hd' | 'camera' | 'add'

export type LeftActiveTab = 'generate' | 'dialogue'

export type DialogueSourceImage = { url: string; title?: string }

export type SettingKey =
    | 'composition'
    | 'shotSize'
    | 'cameraAngle'
    | 'focalLength'
    | 'colorTone'
    | 'lighting'
    | 'technique'

export const CANVAS_OVERLAY_TASK_KINDS = ['upscale', 'dialogue', 'multiangle', 'ninegrid'] as const

export type StoryboardCanvasOverlayTaskKind = (typeof CANVAS_OVERLAY_TASK_KINDS)[number]

export const STORYBOARD_GENERATED_IMAGE_DEFAULT_TITLE_KEY = 'components.steps.edit.storyboard.image.types.e62776b1'

export type GenerationSettingsValue = {
    model: string
    aspectRatio: string
    count: number
    quality: string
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

export type SelectedParamValue = { key: string; value: string } | null

export interface EditStoryboardImageModalBaseCtx {
    props: () => ResolvedEditStoryboardImageModalProps
    route: () => RouteLikeLocation
    store: () => CreationStoreState
    emitOpenChange: (value: boolean) => void
    emitUpdate: (sceneIndex: number, data: any) => void

    currentSceneIndex: Mirrored<number>
    currentImageIndex: Mirrored<number>
    leftActiveTab: Mirrored<LeftActiveTab>
    showStoryboardScriptModal: Mirrored<boolean>
    scriptEditorKey: Mirrored<number>
    editingImageTitleIndex: Mirrored<number | null>
    editingImageTitle: Mirrored<string>
    localSceneImages: Mirrored<any[]>
    canvasToolbarHoverKey: Mirrored<CanvasToolbarKey | null>

    modelDropdownExpanded: Mirrored<boolean>
    initImageModelGen: { current: number }
    cachedStoryboardImageAgentModelCodes: { current: string[] }
    dialogueSourceImages: Mirrored<DialogueSourceImage[]>
    dialogueInstructionHtml: Mirrored<string>
    showDialogueImportModal: Mirrored<boolean>
    dialogueModelDropdownExpanded: Mirrored<boolean>
    dialogueSettings: Mirrored<GenerationSettingsValue>
    generationSettings: Mirrored<GenerationSettingsValue>
    multiViewModelDropdownExpanded: Mirrored<boolean>
    upscaleModelPool: Mirrored<UserModelListItem[]>
    multiViewSettings: Mirrored<{ model: string }>
    nineGridSettings: Mirrored<{ model: string }>
    nineGridAspectRatio: Mirrored<string>

    sceneImages: Mirrored<any[]>
    characterImages: Mirrored<any[]>
    propImages: Mirrored<any[]>
    otherImages: Mirrored<any[]>
    storyboardGeneratePanelRef: RefObject<StoryboardGeneratePanelHandle | null>

    selectAssetModalOpen: Mirrored<boolean>
    selectAssetModalType: Mirrored<Exclude<SelectAssetModalType, never>>
    showOtherListDropdown: Mirrored<boolean>

    activeSettingKey: Mirrored<SettingKey | null>

    isSettingExpanded: Mirrored<boolean>
    compositionDesc: Mirrored<string>
    selectedComposition: Mirrored<SelectedParamValue>
    selectedShotSize: Mirrored<SelectedParamValue>
    selectedCameraAngle: Mirrored<SelectedParamValue>
    selectedFocalLength: Mirrored<SelectedParamValue>
    selectedColorTone: Mirrored<SelectedParamValue>
    selectedLighting: Mirrored<SelectedParamValue>
    selectedTechnique: Mirrored<SelectedParamValue>

    storyboardPrompt: Mirrored<string>
    resolvedPromptAssets: Mirrored<PromptAssetItem[]>
    storyboardPromptProgrammaticSyncDepth: Mirrored<number>
    isGeneratingPrompt: Mirrored<boolean>
    isGeneratingStoryboardImage: Mirrored<boolean>
    storyboardGenerateProgressText: Mirrored<string>
    storyboardGenerateTargetKey: Mirrored<string>
    promptGenerateTargetKey: Mirrored<string>

    resumeStoryboardImageFollowGen: { current: number }
    resumeStoryboardPromptFollowGen: { current: number }
    resumeDialogueFollowGen: { current: number }
    activePromptFollowStoryboardIds: Set<number>
    resumeCanvasOverlayFollowGen: { current: number }

    showAssetLibraryModal: Mirrored<boolean>
    showMaterialFromLibraryModal: Mirrored<boolean>
    showMultiAngleModal: Mirrored<boolean>
    multiAngleTargetIndex: { current: number | null }
    multiAngleImageUrl: Mirrored<string>
    materialLibraryCategoryKey: Mirrored<string>
    materialImportAppendToStoryPrompt: Mirrored<boolean>
    isSelectingSceneImage: Mirrored<boolean>
    selectedSceneImageIndex: Mirrored<number | null>
    addingAfterIndex: { current: number | null }
    pendingImage: { current: any | null }
    addedImageIds: Mirrored<Set<string>>
    isSettingFinalImage: Mirrored<boolean>
    uploadingLocalImageAtKey: Mirrored<string>
    assetLibraryImportInFlight: { current: boolean }
    isDeletingRecord: Mirrored<boolean>

    mainContentRef: RefObject<HTMLDivElement | null>
    sceneTabBarRef: RefObject<HorizontalScrollTabBarHandle | null>

    leftPanelLoading: Mirrored<boolean>
    rightPanelLoading: Mirrored<boolean>

    showTouchEditToolbar: boolean
    showTouchEditModal: Mirrored<boolean>
    touchEditImageUrl: Mirrored<string>

    upscaleUiPhase: Mirrored<'idle' | 'running' | 'failed'>
    upscaleTargetKey: Mirrored<string>
    upscaleProgressText: Mirrored<string>
    upscaleFailedMessage: Mirrored<string>
    upscaleContext: { current: { sceneIndex: number; imageIndex: number } | null }
    canvasOverlayTaskKind: Mirrored<StoryboardCanvasOverlayTaskKind | null>

    refreshHeaderTabs: (force?: boolean) => Promise<void>
    scrollActiveSceneTabIntoView: () => void
    syncSceneDetailAndRestore: (sceneIdx: number) => Promise<void>
}

export type EditStoryboardImageModalCtx = EditStoryboardImageModalBaseCtx &
    StoryboardModalSessionStateApi &
    StoryboardModalModelsApi &
    StoryboardModalRecordsApi &
    StoryboardModalGenerateApi &
    StoryboardModalPromptApi &
    StoryboardModalDialogueApi &
    StoryboardModalCanvasOverlayApi &
    StoryboardModalImageActionsApi
