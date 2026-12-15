'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef} from 'react'
import type {HorizontalScrollTabBarHandle} from '@/components/share/feedback/horizontal-scroll-tab-bar'
import {useCreateFlowScopeChangedResume} from '@/hooks/use-create-flow-live-gen-resume'
import {useRouteLike} from '@/hooks/use-route-like'
import {useStoryboardModalHeaderTabs} from '@/hooks/use-storyboard-modal-header-tabs'
import {useCreationStore} from '@/stores/canvas/creation'
import type {UserModelListItem} from '@/types/business-api'
import {pickStoryboardCoverImage} from '@/utils/storyboard-image-cover'
import {clearModalImageGenUserDismissed} from '@/utils/storyboard-image-modal-gen-session'
import type {StoryboardModalHeaderTab} from '@/utils/storyboard-modal-header-tabs'
import type {PromptAssetItem} from '@/utils/storyboard-prompt-asset-ref'
import type {StoryboardGeneratePanelHandle} from '../storyboard-generate-panel'
import type {
    CanvasToolbarKey,
    DialogueSourceImage,
    EditStoryboardImageModalCtx,
    EditStoryboardImageModalProps,
    GenerationSettingsValue,
    LeftActiveTab,
    ResolvedEditStoryboardImageModalProps,
    SelectAssetModalType,
    SelectedParamValue,
    SettingKey,
    StoryboardCanvasOverlayTaskKind
} from './types'
import {nextTick, useMirrored} from './use-mirrored'
import {useStoryboardModalCanvasOverlay} from './use-storyboard-modal-canvas-overlay'
import {useStoryboardModalDialogue} from './use-storyboard-modal-dialogue'
import {useStoryboardModalGenerate} from './use-storyboard-modal-generate'
import {useStoryboardModalImageActions} from './use-storyboard-modal-image-actions'
import {useStoryboardModalModels} from './use-storyboard-modal-models'
import {useStoryboardModalPrompt} from './use-storyboard-modal-prompt'
import {useStoryboardModalRecords} from './use-storyboard-modal-records'
import {useStoryboardModalSessionState} from './use-storyboard-modal-session-state'

export function useEditStoryboardImageModalController(rawProps: EditStoryboardImageModalProps): {
    ctx: EditStoryboardImageModalCtx
    headerTabsForDisplay: StoryboardModalHeaderTab[]
} {
    const translate = useTranslation()
    const props: ResolvedEditStoryboardImageModalProps = {
        ...rawProps,
        editorScopeKey: rawProps.editorScopeKey ?? 'storyboard-image'
    }
    const propsRef = useRef(props)
    propsRef.current = props

    const route = useRouteLike()
    const routeRef = useRef(route)
    routeRef.current = route

    useCreationStore()

    const ctx = useRef({} as EditStoryboardImageModalCtx).current

    const {headerTabs, refreshHeaderTabs} = useStoryboardModalHeaderTabs({
        open: props.open,
        recordType: 'image',
        autoRefreshOnOpen: false,
        scenes: () =>
            propsRef.current.scenes.map((scene) => ({
                name: scene.name,
                storyboardId: scene.storyboardId
            })),
        route,
        headerOptions: () => ({
            resolveFallbackThumbnailUrl: (sceneIndex: number) => {
                const cover = pickStoryboardCoverImage(propsRef.current.scenes[sceneIndex]?.images)
                return String(cover?.url || cover?.thumbnail || '').trim()
            }
        })
    })

    const headerTabsForDisplay: StoryboardModalHeaderTab[] = headerTabs.length
        ? headerTabs
        : props.scenes.map((scene, sceneIndex) => ({
            sceneIndex,
            storyboardId: Number.isFinite(Number(scene.storyboardId))
                ? Number(scene.storyboardId)
                : undefined,
            name: scene.name,
            thumbnailUrl: String(
                pickStoryboardCoverImage(scene.images)?.url ||
                pickStoryboardCoverImage(scene.images)?.thumbnail ||
                ''
            ).trim(),
            hasFinalAsset: false
        }))

    const currentSceneIndex = useMirrored<number>(props.sceneIndex)
    const currentImageIndex = useMirrored<number>(
        props.initialImageIndex !== null && props.initialImageIndex !== undefined
            ? props.initialImageIndex
            : 0
    )
    const leftActiveTab = useMirrored<LeftActiveTab>('generate')
    const showStoryboardScriptModal = useMirrored(false)
    const scriptEditorKey = useMirrored(0)
    const editingImageTitleIndex = useMirrored<number | null>(null)
    const editingImageTitle = useMirrored('')
    const localSceneImages = useMirrored<any[]>([])
    const canvasToolbarHoverKey = useMirrored<CanvasToolbarKey | null>(null)

    const modelDropdownExpanded = useMirrored(false)
    const initImageModelGen = useRef(0)
    const cachedStoryboardImageAgentModelCodes = useRef<string[]>([])
    const dialogueSourceImages = useMirrored<DialogueSourceImage[]>([])
    const dialogueInstructionHtml = useMirrored('')
    const showDialogueImportModal = useMirrored(false)
    const dialogueModelDropdownExpanded = useMirrored(false)
    const dialogueSettings = useMirrored<GenerationSettingsValue>({
        model: '',
        aspectRatio: '16:9',
        count: 1,
        quality: '2k'
    })
    const generationSettings = useMirrored<GenerationSettingsValue>({
        model: '',
        aspectRatio: '16:9',
        count: 1,
        quality: '3k'
    })
    const multiViewModelDropdownExpanded = useMirrored(false)
    const upscaleModelPool = useMirrored<UserModelListItem[]>([])
    const multiViewSettings = useMirrored<{ model: string }>({model: ''})
    const nineGridSettings = useMirrored<{ model: string }>({model: ''})
    const nineGridAspectRatio = useMirrored('1:1')

    const sceneImages = useMirrored<any[]>([])
    const characterImages = useMirrored<any[]>([])
    const propImages = useMirrored<any[]>([])
    const otherImages = useMirrored<any[]>([])
    const storyboardGeneratePanelRef = useRef<StoryboardGeneratePanelHandle | null>(null)

    const selectAssetModalOpen = useMirrored(false)
    const selectAssetModalType = useMirrored<SelectAssetModalType>('scene')
    const showOtherListDropdown = useMirrored(false)

    const activeSettingKey = useMirrored<SettingKey | null>(null)

    const isSettingExpanded = useMirrored(false)
    const compositionDesc = useMirrored('')
    const selectedComposition = useMirrored<SelectedParamValue>(null)
    const selectedShotSize = useMirrored<SelectedParamValue>(null)
    const selectedCameraAngle = useMirrored<SelectedParamValue>(null)
    const selectedFocalLength = useMirrored<SelectedParamValue>(null)
    const selectedColorTone = useMirrored<SelectedParamValue>(null)
    const selectedLighting = useMirrored<SelectedParamValue>(null)
    const selectedTechnique = useMirrored<SelectedParamValue>(null)

    const storyboardPrompt = useMirrored('')
    const resolvedPromptAssets = useMirrored<PromptAssetItem[]>([])
    const storyboardPromptProgrammaticSyncDepth = useMirrored(0)
    const isGeneratingPrompt = useMirrored(false)
    const isGeneratingStoryboardImage = useMirrored(false)
    const storyboardGenerateProgressText = useMirrored(translate('components.steps.edit.storyboard.image.use.edit.storyboard.image.modal.controller.e010c7d7'))
    const storyboardGenerateTargetKey = useMirrored('')
    const promptGenerateTargetKey = useMirrored('')

    const resumeStoryboardImageFollowGen = useRef(0)
    const resumeStoryboardPromptFollowGen = useRef(0)
    const resumeDialogueFollowGen = useRef(0)
    const activePromptFollowStoryboardIdsRef = useRef(new Set<number>())
    const resumeCanvasOverlayFollowGen = useRef(0)

    const showAssetLibraryModal = useMirrored(false)
    const showMaterialFromLibraryModal = useMirrored(false)
    const showMultiAngleModal = useMirrored(false)
    const multiAngleTargetIndex = useRef<number | null>(null)
    const multiAngleImageUrl = useMirrored('')
    const materialLibraryCategoryKey = useMirrored<string>('pose')
    const materialImportAppendToStoryPrompt = useMirrored(false)
    const isSelectingSceneImage = useMirrored(false)
    const selectedSceneImageIndex = useMirrored<number | null>(null)
    const addingAfterIndex = useRef<number | null>(null)
    const pendingImage = useRef<any | null>(null)
    const addedImageIds = useMirrored<Set<string>>(() => new Set())
    const isSettingFinalImage = useMirrored(false)
    const uploadingLocalImageAtKey = useMirrored('')
    const assetLibraryImportInFlight = useRef(false)
    const isDeletingRecord = useMirrored(false)

    const mainContentRef = useRef<HTMLDivElement | null>(null)
    const sceneTabBarRef = useRef<HorizontalScrollTabBarHandle | null>(null)

    const leftPanelLoading = useMirrored(false)
    const rightPanelLoading = useMirrored(false)

    const showTouchEditModal = useMirrored(false)
    const touchEditImageUrl = useMirrored('')

    const upscaleUiPhase = useMirrored<'idle' | 'running' | 'failed'>('idle')
    const upscaleTargetKey = useMirrored('')
    const upscaleProgressText = useMirrored(translate('components.steps.edit.storyboard.image.use.edit.storyboard.image.modal.controller.0970b0f4'))
    const upscaleFailedMessage = useMirrored('')
    const upscaleContext = useRef<{ sceneIndex: number; imageIndex: number } | null>(null)
    const canvasOverlayTaskKind = useMirrored<StoryboardCanvasOverlayTaskKind | null>(null)

    function scrollActiveSceneTabIntoView() {
        sceneTabBarRef.current?.scrollItemIntoView('.scene-image-tab.active')
        sceneTabBarRef.current?.refresh()
    }

    async function syncSceneDetailAndRestore(sceneIdx: number) {
        void ctx.loadCurrentStoryboardPrompt()
        await ctx.ensureModalLoadingRestored(sceneIdx)
        await refreshHeaderTabs(true)
        await ctx.refreshSceneRecords(sceneIdx)
        void ctx.restoreStoryboardImageGenerateIfNeeded(sceneIdx)
        void ctx.restoreStoryboardDialogueGenerateIfNeeded(sceneIdx)
        void ctx.restoreStoryboardPromptGenerateIfNeeded(sceneIdx)
        void ctx.restoreStoryboardCanvasOverlayGenerateIfNeeded(sceneIdx)
    }

    Object.assign(ctx, {
        props: () => propsRef.current,
        route: () => routeRef.current,
        store: () => useCreationStore.getState(),
        emitOpenChange: (value: boolean) => propsRef.current.onOpenChange(value),
        emitUpdate: (sceneIndex: number, data: any) => propsRef.current.onUpdate(sceneIndex, data),

        currentSceneIndex,
        currentImageIndex,
        leftActiveTab,
        showStoryboardScriptModal,
        scriptEditorKey,
        editingImageTitleIndex,
        editingImageTitle,
        localSceneImages,
        canvasToolbarHoverKey,

        modelDropdownExpanded,
        initImageModelGen,
        cachedStoryboardImageAgentModelCodes,
        dialogueSourceImages,
        dialogueInstructionHtml,
        showDialogueImportModal,
        dialogueModelDropdownExpanded,
        dialogueSettings,
        generationSettings,
        multiViewModelDropdownExpanded,
        upscaleModelPool,
        multiViewSettings,
        nineGridSettings,
        nineGridAspectRatio,

        sceneImages,
        characterImages,
        propImages,
        otherImages,
        storyboardGeneratePanelRef,

        selectAssetModalOpen,
        selectAssetModalType,
        showOtherListDropdown,

        activeSettingKey,

        isSettingExpanded,
        compositionDesc,
        selectedComposition,
        selectedShotSize,
        selectedCameraAngle,
        selectedFocalLength,
        selectedColorTone,
        selectedLighting,
        selectedTechnique,

        storyboardPrompt,
        resolvedPromptAssets,
        storyboardPromptProgrammaticSyncDepth,
        isGeneratingPrompt,
        isGeneratingStoryboardImage,
        storyboardGenerateProgressText,
        storyboardGenerateTargetKey,
        promptGenerateTargetKey,

        resumeStoryboardImageFollowGen,
        resumeStoryboardPromptFollowGen,
        resumeDialogueFollowGen,
        activePromptFollowStoryboardIds: activePromptFollowStoryboardIdsRef.current,
        resumeCanvasOverlayFollowGen,

        showAssetLibraryModal,
        showMaterialFromLibraryModal,
        showMultiAngleModal,
        multiAngleTargetIndex,
        multiAngleImageUrl,
        materialLibraryCategoryKey,
        materialImportAppendToStoryPrompt,
        isSelectingSceneImage,
        selectedSceneImageIndex,
        addingAfterIndex,
        pendingImage,
        addedImageIds,
        isSettingFinalImage,
        uploadingLocalImageAtKey,
        assetLibraryImportInFlight,
        isDeletingRecord,

        mainContentRef,
        sceneTabBarRef,

        leftPanelLoading,
        rightPanelLoading,

        showTouchEditToolbar: false,
        showTouchEditModal,
        touchEditImageUrl,

        upscaleUiPhase,
        upscaleTargetKey,
        upscaleProgressText,
        upscaleFailedMessage,
        upscaleContext,
        canvasOverlayTaskKind,

        refreshHeaderTabs,
        scrollActiveSceneTabIntoView,
        syncSceneDetailAndRestore
    })

    Object.assign(ctx, useStoryboardModalSessionState(ctx))
    Object.assign(ctx, useStoryboardModalRecords(ctx))
    Object.assign(ctx, useStoryboardModalModels(ctx))
    Object.assign(ctx, useStoryboardModalCanvasOverlay(ctx))
    Object.assign(ctx, useStoryboardModalGenerate(ctx))
    Object.assign(ctx, useStoryboardModalPrompt(ctx))
    Object.assign(ctx, useStoryboardModalDialogue(ctx))
    Object.assign(ctx, useStoryboardModalImageActions(ctx))

    useEffect(() => {
        ctx.syncLocalSceneImagesFromSceneIndex(currentSceneIndex.get(), {preservePending: true})
    }, [props.scenes, currentSceneIndex.value])

    const prevSceneIndexPropRef = useRef(props.sceneIndex)
    useEffect(() => {
        if (prevSceneIndexPropRef.current === props.sceneIndex) return
        prevSceneIndexPropRef.current = props.sceneIndex
        if (props.sceneIndex !== currentSceneIndex.get()) {
            void ctx.switchScene(props.sceneIndex)
        }
    }, [props.sceneIndex])

    useEffect(() => {
        const isOpen = props.open
        const imageIndex = props.initialImageIndex
        if (isOpen && typeof imageIndex === 'number' && imageIndex >= 0) {
            void nextTick(() => {
                if (ctx.currentSceneImages().length > imageIndex) {
                    currentImageIndex.set(imageIndex)
                }
            })
        }
    }, [props.open, props.initialImageIndex])

    useEffect(() => {
        const isOpen = props.open
        if (isOpen) {
            const si = propsRef.current.sceneIndex
            const sid = ctx.sceneStoryboardIdNum(si)
            if (sid != null) {
                clearModalImageGenUserDismissed(ctx.storyboardImageModalSessionScope())
            }
            ctx.ensureModalSessionFromStoreTask(si)
            void ctx.ensurePromptDictLoaded()
            void ctx.initImageModelOptions()
            currentSceneIndex.set(propsRef.current.sceneIndex)
            showStoryboardScriptModal.set(false)
            const sceneImagesList = propsRef.current.scenes[si]?.images || []
            ctx.syncAddedImageIdsFromList(sceneImagesList)
            ctx.primeStoryboardImageLoadingUi(si)
            ctx.primeDialogueLoadingUi(si)
            ctx.primeCanvasOverlayFromSession(si)
            void syncSceneDetailAndRestore(si)
            void nextTick(() => scrollActiveSceneTabIntoView())
        } else {
            initImageModelGen.current++
            const si = currentSceneIndex.get()
            if (!ctx.isAnyModalGenerationPendingForScene(si)) {
                resumeStoryboardImageFollowGen.current++
                resumeDialogueFollowGen.current++
            }
            resumeStoryboardPromptFollowGen.current++
            showStoryboardScriptModal.set(false)
            addedImageIds.get().clear()
            pendingImage.current = null
        }
    }, [props.open])

    const currentStoryboardIdValue = ctx.currentStoryboardId()
    const prevStoryboardIdRef = useRef<number | null | undefined>(undefined)
    useEffect(() => {
        const prevId = prevStoryboardIdRef.current
        prevStoryboardIdRef.current = currentStoryboardIdValue
        if (prevId === undefined) return
        const id = currentStoryboardIdValue
        if (!propsRef.current.open) return
        if (!id || id === prevId) return
        if (prevId == null) return
        void syncSceneDetailAndRestore(currentSceneIndex.get())
    }, [currentStoryboardIdValue])

    const prevScenesLenRef = useRef(props.scenes.length)
    useEffect(() => {
        if (prevScenesLenRef.current === props.scenes.length) return
        prevScenesLenRef.current = props.scenes.length
        if (!propsRef.current.open) return
        void nextTick(() => sceneTabBarRef.current?.refresh())

    }, [props.scenes.length])

    const prevMaterialModalOpenRef = useRef(showMaterialFromLibraryModal.value)
    useEffect(() => {
        if (prevMaterialModalOpenRef.current === showMaterialFromLibraryModal.value) return
        prevMaterialModalOpenRef.current = showMaterialFromLibraryModal.value
        if (!showMaterialFromLibraryModal.value) materialImportAppendToStoryPrompt.set(false)
    }, [showMaterialFromLibraryModal.value])

    useCreateFlowScopeChangedResume(() => {
        if (!propsRef.current.open) return
        const si = currentSceneIndex.get()
        void (async () => {
            await ctx.ensureModalLoadingRestored(si)
            void ctx.restoreStoryboardImageGenerateIfNeeded(si)
            void ctx.restoreStoryboardDialogueGenerateIfNeeded(si)
            void ctx.restoreStoryboardPromptGenerateIfNeeded(si)
            void ctx.restoreStoryboardCanvasOverlayGenerateIfNeeded(si)
        })()
    })

    return {ctx, headerTabsForDisplay}
}
