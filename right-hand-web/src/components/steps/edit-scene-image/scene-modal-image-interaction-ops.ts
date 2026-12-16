'use client'

import {translate as translateGlobal} from '@/locales'
import {message, Modal} from 'antd'
import {userAssetRpsFormImageDelete, userAssetRpsFormImageUpdate} from '@/utils/business-api'
import {FORM_IMAGE_REFERENCE_LIMIT} from '@/utils/form-image-edit-prefill'
import {openImagePreviewModal} from '@/utils/open-image-preview-modal'
import {downloadMediaFileWithToast} from '@/utils/media-file-download'
import {uploadImageToOssWithToast} from '@/utils/oss-upload'
import {handleAssetLibraryImportImpl, handleUploadLocalImageImpl} from './scene-modal-import-images'
import {resolveRpsImageIdFromLocalImage} from './scene-modal-task-parsers'
import type {DialogueSourceImage, EditSceneImageModalCtx} from './types'

export function createSceneModalImageInteractionOps(ctx: EditSceneImageModalCtx) {
    const isAddingSceneImage = () =>
        !!ctx.addingSceneImageAtKey.get() &&
        ctx.addingSceneImageAtKey.get() ===
            ctx.buildCanvasOverlayKey(ctx.currentSceneIndex.get(), ctx.currentImageIndex.get())

    const isCancellingAdd = () =>
        !!ctx.cancellingAddAtKey.get() &&
        ctx.cancellingAddAtKey.get() ===
            ctx.buildCanvasOverlayKey(ctx.currentSceneIndex.get(), ctx.currentImageIndex.get())

    const handleUploadLocalImage = () => handleUploadLocalImageImpl(ctx)

    const handleOpenAssetLibrary = () => {
        ctx.showAssetLibraryModal.set(true)
    }

    const handleAssetLibraryImport = (asset: any) => handleAssetLibraryImportImpl(ctx, asset)

    const startEditImageTitle = (index: number) => {
        ctx.editingImageTitleIndex.set(index)
        const img = ctx.currentSceneImages()[index]
        ctx.editingImageTitle.set(String(img?.title || img?.name || '').trim() || ctx.getImageTitleFallback(index))
    }

    const handleImageTitleBlur = async (index: number) => {
        if (ctx.editingImageTitleIndex.get() !== index) return
        const nextTitle = ctx.editingImageTitle.get().trim()
        ctx.editingImageTitleIndex.set(null)
        ctx.editingImageTitle.set('')
        if (!nextTitle) return

        const img = ctx.localSceneImages.get()[index] || ctx.currentSceneImages()[index]
        const prevTitle = String(img?.title || img?.name || '').trim() || ctx.getImageTitleFallback(index)
        if (nextTitle === prevTitle) return

        const imageId = resolveRpsImageIdFromLocalImage(img)
        const localId = img?.id
        if (imageId != null) {
            try {
                await userAssetRpsFormImageUpdate({imageId, name: nextTitle})
            } catch (e: unknown) {
                const err = e as {msg?: string; message?: string}
                message.error(
                    err?.msg ||
                        err?.message ||
                        translateGlobal('components.steps.edit.scene.image.scene.modal.image.interaction.ops.a576a8eb')
                )
                return
            }
        }

        let writeIndex = index
        if (imageId != null) {
            const byRps = ctx.localSceneImages
                .get()
                .findIndex((row) => resolveRpsImageIdFromLocalImage(row) === imageId)
            if (byRps >= 0) writeIndex = byRps
        } else if (localId != null) {
            const byId = ctx.localSceneImages.get().findIndex((row) => row?.id === localId)
            if (byId >= 0) writeIndex = byId
        }

        if (ctx.localSceneImages.get()[writeIndex]) {
            const arr = [...ctx.localSceneImages.get()]
            arr[writeIndex] = {
                ...arr[writeIndex],
                title: nextTitle,
                name: nextTitle
            }
            ctx.localSceneImages.set(arr)
        }

        ctx.props().onUpdate(ctx.currentSceneIndex.get(), {images: ctx.buildVisibleImagesForParent()})
        message.success(translateGlobal('components.steps.edit.scene.image.scene.modal.image.interaction.ops.8f7812b4'))
    }

    const removeImage = (index: number) => {
        const updatedScenes = [...ctx.props().scenes]
        if (updatedScenes[ctx.currentSceneIndex.get()].images) {
            updatedScenes[ctx.currentSceneIndex.get()].images!.splice(index, 1)
            if (ctx.currentImageIndex.get() >= updatedScenes[ctx.currentSceneIndex.get()].images!.length) {
                ctx.currentImageIndex.set(Math.max(0, updatedScenes[ctx.currentSceneIndex.get()].images!.length - 1))
            }
            ctx.props().onUpdate(ctx.currentSceneIndex.get(), updatedScenes[ctx.currentSceneIndex.get()])
            message.success(
                translateGlobal('components.steps.edit.scene.image.scene.modal.image.interaction.ops.300d1f61')
            )
        }
    }

    function handleDialogueImportMultiple(payload: {sceneIndex: number; images: any[]}) {
        void payload.sceneIndex
        const list = (payload.images || [])
            .map((img) => {
                const url = String(img?.url || img?.thumbnail || '').trim()
                if (!url) return null
                return {url, title: img?.title || img?.name}
            })
            .filter(Boolean) as DialogueSourceImage[]
        const existed = new Set(ctx.dialogueSourceImages.get().map((item) => item.url))
        const toAppend = list.filter((item) => !existed.has(item.url))
        const remaining = FORM_IMAGE_REFERENCE_LIMIT - ctx.dialogueSourceImages.get().length
        const finalAppend = toAppend.slice(0, Math.max(0, remaining))
        if (finalAppend.length < toAppend.length) {
            message.warning(
                translateGlobal('components.steps.edit.scene.image.scene.modal.image.interaction.ops.dc097ca2', {
                    p0: FORM_IMAGE_REFERENCE_LIMIT ?? ''
                })
            )
        }
        ctx.dialogueSourceImages.set([...ctx.dialogueSourceImages.get(), ...finalAppend])
        if (finalAppend.length > 0) {
            message.success(
                translateGlobal('components.steps.edit.scene.image.scene.modal.image.interaction.ops.e1bce3cd', {
                    p0: finalAppend.length ?? ''
                })
            )
        }
    }

    function removeDialogueSourceImage(index: number) {
        ctx.dialogueSourceImages.set(ctx.dialogueSourceImages.get().filter((_, i) => i !== index))
    }

    const handlePreviewImage = (index: number) => {
        const img = ctx.currentSceneImages()[index]
        if (img && img.url) {
            openImagePreviewModal({
                url: img.url,
                title:
                    img.title ||
                    translateGlobal('components.steps.edit.scene.image.scene.modal.image.interaction.ops.697a70dd', {
                        p0: index + 1
                    })
            })
        } else {
            message.warning(
                translateGlobal('components.steps.edit.scene.image.scene.modal.image.interaction.ops.c11e2022')
            )
        }
    }

    const handleReplaceImage = (index: number) => {
        const input = document.createElement('input')
        input.type = 'file'
        input.accept = 'image/*'
        input.onchange = async (e: any) => {
            const file = e.target.files[0]
            if (file) {
                const url = await uploadImageToOssWithToast(file)
                if (!url) return
                const tabIdx = ctx.currentSceneIndex.get()
                const updatedScenes = [...ctx.props().scenes]
                if (updatedScenes[tabIdx].images && updatedScenes[tabIdx].images![index]) {
                    updatedScenes[tabIdx].images![index].url = url
                    updatedScenes[tabIdx].images![index].thumbnail = url
                    ctx.currentImageIndex.set(index)
                    const snapshotImages = [...updatedScenes[tabIdx].images!]
                    const title = snapshotImages[index]?.title || ''
                    const rpsImageIdRaw = Number(snapshotImages[index]?.rpsImageId)
                    if (Number.isFinite(rpsImageIdRaw)) {
                        try {
                            await userAssetRpsFormImageUpdate({
                                imageId: rpsImageIdRaw,
                                imageUrl: url,
                                name: title
                            })
                        } catch (e: unknown) {
                            const err = e as {msg?: string; message?: string}
                            message.warning(
                                err?.msg ||
                                    err?.message ||
                                    translateGlobal(
                                        'components.steps.edit.scene.image.scene.modal.image.interaction.ops.f6c84ff4'
                                    )
                            )
                        }
                    }
                    if (Number.isFinite(rpsImageIdRaw)) {
                        ctx.emitSceneTabUpdate(snapshotImages, tabIdx)
                    } else {
                        ;(async () => {
                            const result = await ctx.syncImageToRpsApi(url, title, 'upload', snapshotImages[index])
                            if (result?.imageId != null) {
                                snapshotImages[index] = {...snapshotImages[index], rpsImageId: result.imageId}
                            }
                            if (result?.formId != null) {
                                snapshotImages[index] = {...snapshotImages[index], rpsFormId: result.formId}
                            }
                            ctx.emitSceneTabUpdate(snapshotImages, tabIdx)
                        })()
                    }
                    message.success(
                        translateGlobal('components.steps.edit.scene.image.scene.modal.image.interaction.ops.0320094b')
                    )
                }
            }
        }
        input.click()
    }

    const handleDownloadImage = (index: number) => {
        const img = ctx.currentSceneImages()[index]
        if (img && img.url) {
            void downloadMediaFileWithToast(
                img.url,
                img.title ||
                    translateGlobal('components.steps.edit.scene.image.scene.modal.image.interaction.ops.177a7241', {
                        p0: index + 1
                    }),
                translateGlobal('components.steps.edit.scene.image.scene.modal.image.interaction.ops.1f7ddfb7')
            )
        } else {
            message.warning(
                translateGlobal('components.steps.edit.scene.image.scene.modal.image.interaction.ops.11ac9743')
            )
        }
    }

    const handleDeleteImage = (index: number) => {
        Modal.confirm({
            title: translateGlobal('components.steps.edit.scene.image.scene.modal.image.interaction.ops.4cb3632c'),
            content: translateGlobal('components.steps.edit.scene.image.scene.modal.image.interaction.ops.cc1709e2'),
            okText: translateGlobal('components.steps.edit.scene.image.scene.modal.image.interaction.ops.276b46df'),
            cancelText: translateGlobal('components.steps.edit.scene.image.scene.modal.image.interaction.ops.000894d0'),
            onOk: async () => {
                const img = ctx.currentSceneImages()[index] as {rpsImageId?: number} | undefined
                const rpsImageId = Number(img?.rpsImageId)
                if (Number.isFinite(rpsImageId)) {
                    try {
                        await userAssetRpsFormImageDelete({imageId: rpsImageId})
                    } catch (e: unknown) {
                        const err = e as {msg?: string; message?: string}
                        message.warning(
                            err?.msg ||
                                err?.message ||
                                translateGlobal(
                                    'components.steps.edit.scene.image.scene.modal.image.interaction.ops.a03e3473'
                                )
                        )
                    }
                }
                await ctx.initFormImageListOnOpen()
                ctx.emitSceneTabUpdate(ctx.buildVisibleImagesForParent())
            }
        })
    }

    const handleModifyImage = (index: number) => {
        const img = ctx.currentSceneImages()[index]
        if (!img?.url) {
            message.warning(
                translateGlobal('components.steps.edit.scene.image.scene.modal.image.interaction.ops.d03e6b1f')
            )
            return
        }
        ctx.touchEditImageUrl.set(img.url)
        ctx.showTouchEditModal.set(true)
    }

    return {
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
    }
}
