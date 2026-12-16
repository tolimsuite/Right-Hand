'use client'

import {useTranslation} from '@/locales'
import {useRouteLike} from '@/hooks/use-route-like'
import {useRef} from 'react'
import type {HorizontalScrollTabBarHandle} from '@/components/share/feedback/horizontal-scroll-tab-bar'
import {useCreationStore} from '@/stores/canvas/creation'
import type {AssetExtractType} from '@/types/business-api'
import {createFormImageTaskClaimOwner} from '@/utils/form-image-auto-use'
import {resolveFormImageEditPrefill} from '@/utils/form-image-edit-prefill'
import {plainPromptTextToEditorHtml} from '@/utils/storyboard-prompt-asset-ref'
import {createModalTabSkeletonController} from '@/utils/modal-tab-sse-mutex'
import {openImagePreviewModal} from '@/utils/open-image-preview-modal'
import {isSettingCardBaseImage} from '@/utils/setting-card-base-image'
import {createSceneModalInteractionHandlers} from './scene-modal-interaction-handlers'
import {
    buildCanvasOverlayKeyImpl,
    buildEditorScopeKeyForSceneIndexImpl,
    captureModalScopeSnapshotImpl,
    cloneScenesForTaskImpl,
    isSameModalScopeImpl,
    resolveFormIdForSceneIndexImpl,
    resolveSceneModalAssetTypeImpl,
    rpsAssetIdForSceneIndexImpl,
    rpsFormIdsForSceneIndexImpl
} from './scene-modal-scope-helpers'
import type {
    DialogueSourceImage,
    EditSceneImageControllerExtras,
    EditSceneImageModalCtx,
    EditSceneImageModalProps,
    EditSceneImageModalScene,
    ResolvedEditSceneImageModalProps,
    SceneModalUpscaleContext
} from './types'
import {useEditSceneImageModalEffects} from './use-edit-scene-image-modal-effects'
import {useMirrored} from './use-mirrored'
import {useSceneModalGenerate} from './use-scene-modal-generate'
import {useSceneModalImageActions} from './use-scene-modal-image-actions'
import {useSceneModalImageList} from './use-scene-modal-image-list'
import {useSceneModalModels} from './use-scene-modal-models'
import {useSceneModalTaskRestore} from './use-scene-modal-task-restore'
import {useSceneModalTaskState} from './use-scene-modal-task-state'

const TAB_SWITCH_SKELETON_MS = 380

export type {EditSceneImageControllerExtras}

export function useEditSceneImageModalController(
    rawProps: EditSceneImageModalProps
): EditSceneImageModalCtx & EditSceneImageControllerExtras {
    const translate = useTranslation()
    const props: ResolvedEditSceneImageModalProps = {
        ...rawProps,
        imageType: rawProps.imageType ?? 'scene',
        rpsAssetId: rawProps.rpsAssetId ?? null,
        rpsFormIds: rawProps.rpsFormIds ?? [],
        formParentAssetType: rawProps.formParentAssetType ?? null,
        manualSettingEditBlockedTooltip: rawProps.manualSettingEditBlockedTooltip ?? null,
        editorScopeKey: rawProps.editorScopeKey ?? ''
    }
    const propsRef = useRef(props)
    propsRef.current = props

    const route = useRouteLike()
    const routeRef = useRef(route)
    routeRef.current = route

    useCreationStore((s) => s.step3GenVisualByScope)
    useCreationStore((s) => s.sceneGenerationStatus)
    useCreationStore((s) => s.characterFormGenerationStatus)
    useCreationStore((s) => s.propFormGenerationStatus)
    useCreationStore((s) => s.currentProjectId)
    useCreationStore((s) => s.currentEpisodeId)

    const ctxHolder = useRef<EditSceneImageModalCtx | null>(null)
    if (!ctxHolder.current) ctxHolder.current = {} as EditSceneImageModalCtx
    const ctx = ctxHolder.current

    const sceneModalFormImageClaimOwner = useRef(createFormImageTaskClaimOwner()).current

    const currentSceneIndex = useMirrored(props.sceneIndex)
    const viewMode = useRef<'list' | 'card'>('list')
    const currentImageIndex = useMirrored(
        props.initialImageIndex !== null && props.initialImageIndex !== undefined ? props.initialImageIndex : 0
    )
    const editingImageTitleIndex = useMirrored<number | null>(null)
    const editingImageTitle = useMirrored('')

    const dialogueSourceImages = useMirrored<DialogueSourceImage[]>([])
    const dialogueInstructionHtml = useMirrored('')
    const showDialogueImportModal = useMirrored(false)
    const preserveDialogueComposer = useRef(false)

    const localSceneImages = useMirrored<any[]>([])
    const lockLocalSceneImagesFromRps = useRef(false)

    const showSceneSettingModal = useMirrored(false)
    const sceneSettingContent = useMirrored('')
    const showAssetLibraryModal = useMirrored(false)
    const showMultiAngleModal = useMirrored(false)
    const multiAngleTargetIndex = useRef<number | null>(null)
    const multiAngleImageUrl = useMirrored('')
    const addingSceneImageAtKey = useMirrored('')
    const cancellingAddAtKey = useMirrored('')
    const isSelectingSceneImage = useMirrored(false)
    const selectedSceneImageIndex = useMirrored<number | null>(null)
    const addingAfterIndex = useRef<number | null>(null)
    const pendingImage = useRef<any | null>(null)
    const addedImageIds = useMirrored<Set<string>>(new Set())

    const showTouchEditToolbar = false
    const showTouchEditModal = useMirrored(false)
    const touchEditImageUrl = useMirrored('')

    const upscaleUiPhase = useMirrored<'idle' | 'running' | 'failed'>('idle')
    const upscaleTargetKey = useMirrored('')
    const upscaleProgressText = useMirrored(
        translate('components.steps.edit.scene.image.use.edit.scene.image.modal.controller.0970b0f4')
    )
    const upscaleFailedMessage = useMirrored('')
    const upscaleContext = useRef<SceneModalUpscaleContext | null>(null)
    const canvasOverlayTaskKind = useMirrored<import('@/stores/canvas/creation').SceneModalSseTaskKind | null>(null)

    const isSceneSplitting = useMirrored(false)
    const sceneSplitTargetKey = useMirrored('')
    const sceneSplitProgressText = useMirrored(
        translate('components.steps.edit.scene.image.use.edit.scene.image.modal.controller.6f5d032a')
    )

    const leftPanelLoading = useMirrored(false)
    const rightPanelLoading = useMirrored(false)
    const tabSwitchSkeleton = useRef(
        createModalTabSkeletonController((loading) => {
            leftPanelLoading.set(loading)
            rightPanelLoading.set(loading)
        }, TAB_SWITCH_SKELETON_MS)
    ).current
    const resumeSceneModalFollowGen = useRef(0)
    const sceneModalTabActivationGen = useRef(0)

    const initFormImageListSeq = useRef(0)
    const lastInitFormImageListKey = useRef('')

    const sceneTabBarRef = useRef<HorizontalScrollTabBarHandle | null>(null)
    const mainContentRef = useRef<HTMLElement | null>(null)
    const imageRefs = useRef<Array<HTMLElement | null>>([])

    const setImageRef = (el: any, index: number) => {
        if (el && el instanceof HTMLElement) {
            imageRefs.current[index] = el
        }
    }

    function scrollActiveSceneTabIntoView() {
        sceneTabBarRef.current?.scrollItemIntoView('.scene-image-tab.active')
        sceneTabBarRef.current?.refresh()
    }

    const addImageButtonLabel = () =>
        propsRef.current.imageType === 'scene'
            ? translate('components.steps.edit.scene.image.use.edit.scene.image.modal.controller.61bbe394')
            : translate('components.steps.edit.scene.image.use.edit.scene.image.modal.controller.2b897617')

    function getImageTitleFallback(index: number): string {
        const n = index + 1
        return propsRef.current.imageType === 'scene'
            ? translate('components.steps.edit.scene.image.use.edit.scene.image.modal.controller.697a70dd', {
                  p0: n ?? ''
              })
            : translate('components.steps.edit.scene.image.use.edit.scene.image.modal.controller.10a20fe6', {
                  p0: n ?? ''
              })
    }

    const isSceneEditMode = () => propsRef.current.imageType === 'scene'

    const rpsAssetIdForSceneIndex = (sceneIdx: number): number | null => rpsAssetIdForSceneIndexImpl(ctx, sceneIdx)

    const activeRpsAssetId = (): number | null => rpsAssetIdForSceneIndex(currentSceneIndex.get())

    const rpsFormIdsForSceneIndex = (sceneIdx: number): number[] => rpsFormIdsForSceneIndexImpl(ctx, sceneIdx)

    const activeRpsFormIds = (): number[] => rpsFormIdsForSceneIndex(currentSceneIndex.get())

    const resolveFormIdForSceneIndex = (sceneIdx: number): number | null =>
        resolveFormIdForSceneIndexImpl(ctx, sceneIdx)

    const buildCanvasOverlayKey = (sceneIdx: number, imgIdx: number): string =>
        buildCanvasOverlayKeyImpl(ctx, sceneIdx, imgIdx)

    function emitSceneUpdate(sceneIndex: number, data: any, scopeKey?: string) {
        propsRef.current.onUpdate(sceneIndex, data, scopeKey ?? buildEditorScopeKeyForSceneIndex(sceneIndex))
    }

    const buildEditorScopeKeyForSceneIndex = (sceneIdx: number): string =>
        buildEditorScopeKeyForSceneIndexImpl(ctx, sceneIdx)

    const captureModalScopeSnapshot = (sceneIdx = currentSceneIndex.get()) =>
        captureModalScopeSnapshotImpl(ctx, sceneIdx)

    const isSameModalScope = (snapshot: ReturnType<typeof captureModalScopeSnapshot>) =>
        isSameModalScopeImpl(ctx, snapshot)

    const cloneScenesForTask = () => cloneScenesForTaskImpl(ctx)

    const resolveSceneModalAssetType = (): AssetExtractType => resolveSceneModalAssetTypeImpl(ctx)

    const currentScene = (): EditSceneImageModalScene =>
        propsRef.current.scenes[currentSceneIndex.get()] || {name: '', images: []}

    const currentSceneImages = () => localSceneImages.get()

    const currentImg = () => currentSceneImages()[currentImageIndex.get()] || null

    function applyCurrentFormImageEditPrefill() {
        const prefill = resolveFormImageEditPrefill(currentImg())
        dialogueInstructionHtml.set(plainPromptTextToEditorHtml(prefill.promptText))
        dialogueSourceImages.set(prefill.sourceImages.map((item) => ({...item})))
    }

    function releaseDialogueComposerPreserve() {
        preserveDialogueComposer.current = false
    }

    const currentImageDisplayTitle = () => {
        const img = currentImg()
        if (!img) return ''
        const title = String(img.title || img.name || '').trim()
        if (title) return title
        return getImageTitleFallback(currentImageIndex.get())
    }

    function handlePreviewCanvasImage() {
        const img = currentImg()
        const url = String(img?.url || '').trim()
        if (!url) return
        openImagePreviewModal({
            url,
            title:
                img?.title ||
                translate('components.steps.edit.scene.image.use.edit.scene.image.modal.controller.16a0a9b0')
        })
    }

    const showToolbarSettingCard = () =>
        propsRef.current.imageType === 'character' ||
        (propsRef.current.imageType === 'form' && propsRef.current.formParentAssetType === 'character')

    const isSettingCardTypeSupported = () => showToolbarSettingCard()

    const whiteBaseImageReadyForSettingCard = () => {
        if (!isSettingCardTypeSupported()) return false
        return isSettingCardBaseImage(currentImg())
    }

    const switchScene = (index: number) => {
        if (index === currentSceneIndex.get()) return
        releaseDialogueComposerPreserve()

        const nextEditorScopeKey = buildEditorScopeKeyForSceneIndex(index)
        ctx.suspendSceneModalFollowsExceptEditorScope(nextEditorScopeKey)
        resumeSceneModalFollowGen.current++
        sceneModalTabActivationGen.current++

        tabSwitchSkeleton.start()
        currentSceneIndex.set(index)
        currentImageIndex.set(0)
        ctx.syncLocalSceneImagesFromSceneIndex(index)
    }

    const switchImage = async (index: number) => {
        if (index === currentImageIndex.get()) return
        releaseDialogueComposerPreserve()
        currentImageIndex.set(index)

        await new Promise<void>((resolve) => requestAnimationFrame(() => resolve()))
        const targetElement = imageRefs.current[index]
        if (targetElement && mainContentRef.current) {
            const container = mainContentRef.current
            const elementTop = targetElement.offsetTop

            const scrollTo = elementTop - container.offsetTop
            container.scrollTo({
                top: scrollTo,
                behavior: 'smooth'
            })
        }
    }

    Object.assign(ctx, {
        props: () => propsRef.current,
        route: () => routeRef.current,
        store: () => useCreationStore.getState(),
        emitOpenChange: (value: boolean) => propsRef.current.onOpenChange(value),
        currentSceneIndex,
        currentImageIndex,
        viewMode,
        editingImageTitleIndex,
        editingImageTitle,
        dialogueSourceImages,
        dialogueInstructionHtml,
        showDialogueImportModal,
        localSceneImages,
        lockLocalSceneImagesFromRps,
        showSceneSettingModal,
        sceneSettingContent,
        showAssetLibraryModal,
        showMultiAngleModal,
        multiAngleTargetIndex,
        multiAngleImageUrl,
        addingSceneImageAtKey,
        cancellingAddAtKey,
        isSelectingSceneImage,
        selectedSceneImageIndex,
        addingAfterIndex,
        pendingImage,
        addedImageIds,
        showTouchEditModal,
        touchEditImageUrl,
        upscaleUiPhase,
        upscaleTargetKey,
        upscaleProgressText,
        upscaleFailedMessage,
        upscaleContext,
        canvasOverlayTaskKind,
        isSceneSplitting,
        sceneSplitTargetKey,
        sceneSplitProgressText,
        leftPanelLoading,
        rightPanelLoading,
        tabSwitchSkeleton,
        resumeSceneModalFollowGen,
        sceneModalTabActivationGen,
        initFormImageListSeq,
        lastInitFormImageListKey,
        sceneTabBarRef,
        mainContentRef,
        imageRefs,
        sceneModalFormImageClaimOwner,
        scrollActiveSceneTabIntoView,
        addImageButtonLabel,
        getImageTitleFallback,
        isSceneEditMode,
        rpsAssetIdForSceneIndex,
        activeRpsAssetId,
        rpsFormIdsForSceneIndex,
        activeRpsFormIds,
        resolveFormIdForSceneIndex,
        buildCanvasOverlayKey,
        emitSceneUpdate,
        buildEditorScopeKeyForSceneIndex,
        captureModalScopeSnapshot,
        isSameModalScope,
        cloneScenesForTask,
        resolveSceneModalAssetType,
        currentScene,
        currentSceneImages,
        currentImg,
        applyCurrentFormImageEditPrefill,
        preserveDialogueComposer,
        releaseDialogueComposerPreserve,
        switchScene,
        switchImage,
        showToolbarSettingCard,
        isSettingCardTypeSupported,
        whiteBaseImageReadyForSettingCard
    })

    Object.assign(ctx, useSceneModalModels(ctx))
    Object.assign(ctx, useSceneModalTaskState(ctx))
    Object.assign(ctx, useSceneModalImageList(ctx))
    Object.assign(ctx, useSceneModalTaskRestore(ctx))
    Object.assign(ctx, useSceneModalImageActions(ctx))
    Object.assign(ctx, useSceneModalGenerate(ctx))
    const interactionHandlers = createSceneModalInteractionHandlers(ctx)
    Object.assign(ctx, interactionHandlers)

    useEditSceneImageModalEffects(ctx, props)
    return Object.assign(ctx, interactionHandlers, {
        currentImageDisplayTitle,
        handlePreviewCanvasImage,
        setImageRef,
        showTouchEditToolbar
    }) as EditSceneImageModalCtx & EditSceneImageControllerExtras
}
