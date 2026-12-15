import type {ReactNode} from 'react'
import type {ParamSettingsConfirmPayload} from '@/components/steps/storyboard-param-settings-modal'
import type {PromptAssetItem} from '@/utils/storyboard-prompt-asset-ref'
import type {BillingQuoteRequest} from '@/types/business-api'

export type StoryboardGeneratePanelMode = 'storyboard' | 'imageToVideo' | 'storyboardVideo' | 'edgeVideo'

export type PanelSelection = { key: string; value: string } | null

export type PanelReferenceImage = {
    id?: string
    url?: string
    thumbnail?: string
    title?: string
} | null

export type PanelSelectModalType =
    | 'scene'
    | 'character'
    | 'prop'
    | 'pose'
    | 'expression'
    | 'effect'
    | 'draft'
    | 'other'

export interface StoryboardGeneratePanelProps {
    mode: StoryboardGeneratePanelMode
    sceneFileName?: string
    prompt: string
    promptPlaceholder?: string
    promptMaxLength?: number
    sceneImages: any[]
    characterImages: any[]
    propImages: any[]
    otherImages: any[]
    isSettingExpanded: boolean
    sceneFileClickable?: boolean
    showScriptFileHeader?: boolean
    showReferenceButton?: boolean
    referenceDisplayMode?: 'button' | 'label'
    showGeneratePromptButton?: boolean
    generatePromptLoading?: boolean
    promptBillingRequest?: BillingQuoteRequest | null
    showSavePromptButton?: boolean
    savePromptLoading?: boolean
    headerTheme?: 'panel' | 'modal-dark' | 'scene-modal'
    iconType?: 'scene' | 'file-text'
    selectedShootingTechnique?: PanelSelection
    activeVideoSettingKey?: string | null
    selectedComposition?: PanelSelection
    selectedShotSize?: PanelSelection
    selectedCameraAngle?: PanelSelection
    selectedFocalLength?: PanelSelection
    selectedColorTone?: PanelSelection
    selectedLighting?: PanelSelection
    selectedTechnique?: PanelSelection
    compositionDesc?: string
    activeSettingKey?: string | null
    nineGridEnabled?: boolean
    showStoryboardVideoAssets?: boolean
    referenceImage?: PanelReferenceImage
    referenceImages?: any[]
    referenceAudios?: any[]
    referenceVideos?: any[]
    selectedCameraMovement?: PanelSelection
    cameraMovementDesc?: string
    imageToVideoNineGridEnabled?: boolean
    imageToVideoReferenceImages?: any[]
    imageToVideoSelectedCameraMovement?: PanelSelection
    imageToVideoCameraMovementDesc?: string
    imageToVideoSelectedShootingTechnique?: PanelSelection
    imageToVideoActiveVideoSettingKey?: string | null
    usePreciseLayout?: boolean
    extraPromptAssets?: PromptAssetItem[]
    useParamSettingsModal?: boolean
    suppressPromptReactiveSync?: boolean

    children?: ReactNode
    promptPrefix?: ReactNode

    onPromptChange?: (value: string) => void
    onIsSettingExpandedChange?: (value: boolean) => void
    onGeneratePrompt?: () => void
    onSavePrompt?: () => void
    onImportReference?: () => void
    referenceImportLabel?: string
    onOpenScript?: () => void
    onOpenSelectModal?: (type: PanelSelectModalType) => void
    onRemoveOtherImage?: (index: number) => void
    onRemoveMultiParamAssetReference?: (index: number) => void
    onRemoveReferenceImage?: (index: number) => void
    onRemoveReferenceAudio?: (index: number) => void | Promise<void>
    onRemoveReferenceVideo?: (index: number) => void
    onPreviewAssetImage?: (img: any) => void
    onPreviewReferenceImage?: (img: { url?: string; thumbnail?: string }) => void
    onCopyPrompt?: () => void
    onCopyCompositionDesc?: () => void
    onCompositionDescChange?: (value: string) => void
    onActiveSettingKeyChange?: (value: string | null) => void
    onActiveVideoSettingKeyChange?: (value: string | null) => void
    onSelectedShootingTechniqueChange?: (value: PanelSelection) => void
    onSelectedCompositionChange?: (value: PanelSelection) => void
    onSelectedShotSizeChange?: (value: PanelSelection) => void
    onSelectedCameraAngleChange?: (value: PanelSelection) => void
    onSelectedFocalLengthChange?: (value: PanelSelection) => void
    onSelectedColorToneChange?: (value: PanelSelection) => void
    onSelectedLightingChange?: (value: PanelSelection) => void
    onSelectedTechniqueChange?: (value: PanelSelection) => void
    onNineGridEnabledChange?: (value: boolean) => void
    onReferenceImageChange?: (value: PanelReferenceImage) => void
    onReferenceImagesChange?: (value: any[]) => void
    onSelectedCameraMovementChange?: (value: PanelSelection) => void
    onCameraMovementDescChange?: (value: string) => void
    onClearReference?: () => void
    onPreviewReference?: () => void
    onCopyCameraMovementDesc?: () => void
    onParamSettingsConfirm?: (payload: ParamSettingsConfirmPayload) => void
}

export type ResolvedStoryboardGeneratePanelProps = StoryboardGeneratePanelProps & {
    sceneFileName: string
    sceneFileClickable: boolean
    showScriptFileHeader: boolean
    showReferenceButton: boolean
    referenceDisplayMode: 'button' | 'label'
    showGeneratePromptButton: boolean
    generatePromptLoading: boolean
    showSavePromptButton: boolean
    savePromptLoading: boolean
    headerTheme: 'panel' | 'modal-dark' | 'scene-modal'
    iconType: 'scene' | 'file-text'
    usePreciseLayout: boolean
    useParamSettingsModal: boolean
    suppressPromptReactiveSync: boolean
    showStoryboardVideoAssets: boolean
    referenceImages: any[]
    referenceAudios: any[]
    referenceVideos: any[]
    imageToVideoReferenceImages: any[]
    referenceImportLabel: string
    promptMaxLength: number
}

export interface StoryboardGeneratePanelHandle {
    isParamSettingsOpen: () => boolean
    applyParamDraftAssets: (type: PanelSelectModalType, items: any[], syncPrompt?: boolean) => void
    applyParamDraftReference: (item: any) => void
    applyParamDraftReferences: (items: any[]) => void
    insertPromptAssetRefsAtCaret: (assets: PromptAssetItem[], focus?: boolean) => boolean
}
