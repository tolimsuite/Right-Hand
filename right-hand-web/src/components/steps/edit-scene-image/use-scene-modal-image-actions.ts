'use client'

import {useTranslation} from '@/locales'
import {message} from 'antd'
import {createSceneModalImageInteractionOps} from './scene-modal-image-interaction-ops'
import {isSinglePrimaryImageEditor, normalizeImageId, resolveRpsSourceType} from './scene-modal-task-parsers'
import type {EditSceneImageModalCtx} from './types'

export interface SceneModalImageActionsApi {
    isAddingSceneImage: () => boolean
    isCancellingAdd: () => boolean
    handleUploadLocalImage: () => void
    handleOpenAssetLibrary: () => void
    handleAssetLibraryImport: (asset: any) => Promise<void>
    startEditImageTitle: (index: number) => void
    handleImageTitleBlur: (index: number) => Promise<void>
    removeImage: (index: number) => void
    handleDialogueImportMultiple: (payload: {sceneIndex: number; images: any[]}) => void
    removeDialogueSourceImage: (index: number) => void
    handlePreviewImage: (index: number) => void
    handleReplaceImage: (index: number) => void
    handleDownloadImage: (index: number) => void
    handleDeleteImage: (index: number) => void
    handleModifyImage: (index: number) => void
    handleSetMainFromHistory: (imageIndex: number) => Promise<void>
    handleAddSceneImage: () => Promise<void>
    handleConfirmAddImage: (index: number) => Promise<void>
    handleCancelAddImage: (index: number) => Promise<void>
}

export function useSceneModalImageActions(ctx: EditSceneImageModalCtx): SceneModalImageActionsApi {
    const translate = useTranslation()
    const {
        handleAssetLibraryImport,
        handleDeleteImage,
        handleDialogueImportMultiple,
        handleDownloadImage,
        handleImageTitleBlur,
        handleModifyImage,
        handleOpenAssetLibrary,
        handlePreviewImage,
        handleReplaceImage,
        handleUploadLocalImage,
        isAddingSceneImage,
        isCancellingAdd,
        removeDialogueSourceImage,
        removeImage,
        startEditImageTitle
    } = createSceneModalImageInteractionOps(ctx)

    function applyMainImageSelection(imageIndex: number, ids?: {imageId?: number | null; formId?: number | null}) {
        const nextImages = ctx.localSceneImages.get().map((image, index) => {
            if (index === imageIndex) {
                const nextImage = {...image, _isSet: true}
                delete nextImage._pending
                if (ids?.imageId != null && Number.isFinite(Number(ids.imageId))) {
                    nextImage.rpsImageId = Number(ids.imageId)
                }
                if (ids?.formId != null && Number.isFinite(Number(ids.formId))) {
                    nextImage.rpsFormId = Number(ids.formId)
                }
                return nextImage
            }
            if (isSinglePrimaryImageEditor(ctx.props()) && image._isSet) {
                return {...image, _isSet: false}
            }
            return image
        })

        ctx.localSceneImages.set(nextImages)
        const selectedKey = normalizeImageId(nextImages[imageIndex]?.id)
        if (isSinglePrimaryImageEditor(ctx.props())) {
            ctx.addedImageIds.set(selectedKey ? new Set([selectedKey]) : new Set())
        } else if (selectedKey) {
            ctx.addedImageIds.set(new Set([...ctx.addedImageIds.get(), selectedKey]))
        }
        ctx.emitSceneTabUpdate(ctx.buildVisibleImagesForParent())
    }

    async function handleSetMainFromHistory(imageIndex: number) {
        if (isAddingSceneImage()) return
        ctx.currentImageIndex.set(imageIndex)
        await handleAddSceneImage()
    }

    const handleAddSceneImage = async () => {
        if (isAddingSceneImage()) return

        const currentImg = ctx.localSceneImages.get()[ctx.currentImageIndex.get()] as any
        if (currentImg?._pending) {
            await handleConfirmAddImage(ctx.currentImageIndex.get())
            return
        }

        if (currentImg && !currentImg._pending) {
            const imageUrl = String(currentImg?.url || '').trim()
            const formId = Number(currentImg?.rpsFormId)
            const currentRpsImageId = Number(currentImg?.rpsImageId)

            if (imageUrl && Number.isFinite(formId) && Number.isFinite(currentRpsImageId)) {
                const sceneIdx = ctx.currentSceneIndex.get()
                const imgIdx = ctx.currentImageIndex.get()
                ctx.addingSceneImageAtKey.set(ctx.buildCanvasOverlayKey(sceneIdx, imgIdx))
                try {
                    const resolvedImageId = await ctx.resolveImageIdFromFormImageList({
                        formId,
                        imageId: currentRpsImageId,
                        imageUrl,
                        imageTitle: String(currentImg?.title || '')
                    })

                    const targetImageId = Number(resolvedImageId ?? currentRpsImageId)
                    const setOk = await ctx.reserveSetRpsForm({
                        imageId: targetImageId,
                        formId,
                        imageType: ctx.props().imageType
                    })

                    if (setOk) {
                        applyMainImageSelection(imgIdx, {imageId: targetImageId, formId})
                        message.success(
                            translate('components.steps.edit.scene.image.use.scene.modal.image.actions.21675bb3')
                        )
                    }
                } finally {
                    if (
                        ctx.addingSceneImageAtKey.get() ===
                        ctx.buildCanvasOverlayKey(ctx.currentSceneIndex.get(), ctx.currentImageIndex.get())
                    ) {
                        ctx.addingSceneImageAtKey.set('')
                    }
                }
                return
            }
        }

        if (ctx.pendingImage.current?.id) {
            const pendingIndex = ctx.localSceneImages
                .get()
                .findIndex((img: any) => img?.id === ctx.pendingImage.current?.id && img?._pending)
            if (pendingIndex >= 0) {
                ctx.currentImageIndex.set(pendingIndex)
                await handleConfirmAddImage(pendingIndex)
                return
            }
        }

        message.warning(
            translate('components.steps.edit.scene.image.use.scene.modal.image.actions.4722c8ac', {
                p0: ctx.addImageButtonLabel() ?? ''
            })
        )
    }

    const handleConfirmAddImage = async (index: number) => {
        const sceneIdx = ctx.currentSceneIndex.get()
        const overlayKey = ctx.buildCanvasOverlayKey(sceneIdx, index)
        if (ctx.addingSceneImageAtKey.get() === overlayKey) return
        ctx.addingSceneImageAtKey.set(overlayKey)
        try {
            if (!ctx.pendingImage.current) {
                const img = ctx.localSceneImages.get()[index]
                if (!img || !img._pending) {
                    message.warning(
                        translate('components.steps.edit.scene.image.use.scene.modal.image.actions.c1560a92')
                    )
                    return
                }
            }

            const img = ctx.localSceneImages.get()[index]

            let synced = false
            if (img?.url && (img?.rpsImageId == null || !Number.isFinite(Number(img?.rpsImageId)))) {
                const result = await ctx.syncImageToRpsApi(img.url, img.title || '', resolveRpsSourceType(img), img)
                if (result?.imageId != null) {
                    img.rpsImageId = result.imageId
                    synced = true
                }
                if (result?.formId != null) {
                    img.rpsFormId = result.formId
                }
            }
            void synced
            const formId =
                img?.rpsFormId != null && Number.isFinite(Number(img.rpsFormId)) ? Number(img.rpsFormId) : undefined
            const resolvedImageId = await ctx.resolveImageIdFromFormImageList({
                formId,
                imageId:
                    img?.rpsImageId != null && Number.isFinite(Number(img.rpsImageId))
                        ? Number(img.rpsImageId)
                        : undefined,
                imageUrl: img?.url,
                imageTitle: img?.title
            })
            const setOk = !img?.url
                ? true
                : await ctx.reserveSetRpsForm({
                      imageId: resolvedImageId ?? undefined,
                      formId,
                      imageType: ctx.props().imageType
                  })
            if (!setOk) {
                message.warning(translate('components.steps.edit.scene.image.use.scene.modal.image.actions.1107fbd3'))
                return
            }
            applyMainImageSelection(index, {imageId: resolvedImageId, formId})
            ctx.pendingImage.current = null

            message.success(translate('components.steps.edit.scene.image.use.scene.modal.image.actions.b250ad72'))
        } finally {
            if (ctx.addingSceneImageAtKey.get() === ctx.buildCanvasOverlayKey(sceneIdx, index)) {
                ctx.addingSceneImageAtKey.set('')
            }
        }
    }

    const handleCancelAddImage = async (index: number) => {
        const sceneIdx = ctx.currentSceneIndex.get()
        const overlayKey = ctx.buildCanvasOverlayKey(sceneIdx, index)
        if (ctx.cancellingAddAtKey.get() === overlayKey) return
        const img = ctx.localSceneImages.get()[index]
        if (!img) return

        if (ctx.cancelAddDisabledTooltip()) {
            return
        }

        if (!img._isSet) {
            message.info(translate('components.steps.edit.scene.image.use.scene.modal.image.actions.5d04bed8'))
            return
        }

        ctx.cancellingAddAtKey.set(overlayKey)
        try {
            const ci = ctx.currentSceneIndex.get()
            const parentImages = ctx.props().scenes[ci]?.images || []
            const inParent = parentImages.some((x: any) => x.id === img.id)
            const formId = (img as {rpsFormId?: number}).rpsFormId
            const imageId = (img as {rpsImageId?: number}).rpsImageId
            const resolvedImageId = await ctx.resolveImageIdFromFormImageList({
                formId: formId != null && Number.isFinite(Number(formId)) ? Number(formId) : undefined,
                imageId: imageId != null && Number.isFinite(Number(imageId)) ? Number(imageId) : undefined,
                imageUrl: (img as {url?: string}).url,
                imageTitle: (img as {title?: string}).title
            })
            const unsetOk =
                ctx.activeRpsAssetId() == null
                    ? true
                    : await ctx.reserveUnsetRpsForm({
                          imageId: resolvedImageId ?? undefined,
                          formId
                      })
            if (!unsetOk) {
                return
            }

            if (inParent) {
                img._isSet = false
                ctx.localSceneImages.set([...ctx.localSceneImages.get()])
                ctx.emitSceneTabUpdate(ctx.buildVisibleImagesForParent())
            }

            const delKey = normalizeImageId(img.id)
            if (delKey) {
                const n = new Set(ctx.addedImageIds.get())
                n.delete(delKey)
                ctx.addedImageIds.set(n)
            }

            setTimeout(() => {
                const n = ctx.localSceneImages.get().length
                if (n === 0) {
                    ctx.currentImageIndex.set(0)
                } else if (ctx.currentImageIndex.get() >= n) {
                    ctx.currentImageIndex.set(n - 1)
                }
            }, 0)

            message.success(translate('components.steps.edit.scene.image.use.scene.modal.image.actions.811f3d65'))
        } finally {
            if (ctx.cancellingAddAtKey.get() === overlayKey) {
                ctx.cancellingAddAtKey.set('')
            }
        }
    }

    return {
        isAddingSceneImage,
        isCancellingAdd,
        handleUploadLocalImage,
        handleOpenAssetLibrary,
        handleAssetLibraryImport,
        startEditImageTitle,
        handleImageTitleBlur,
        removeImage,
        handleDialogueImportMultiple,
        removeDialogueSourceImage,
        handlePreviewImage,
        handleReplaceImage,
        handleDownloadImage,
        handleDeleteImage,
        handleModifyImage,
        handleSetMainFromHistory,
        handleAddSceneImage,
        handleConfirmAddImage,
        handleCancelAddImage
    }
}
