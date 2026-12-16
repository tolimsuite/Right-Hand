'use client'

import {translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import {buildModalTaskOverlayKey, matchesModalTaskOverlayKey} from '@/hooks/use-modal-task-scope'
import {userStoryboardUpload} from '@/utils/business-api'
import {uploadImageToOssWithToast} from '@/utils/oss-upload'
import {clearProjectStoryboardRecordCache} from '@/utils/storyboard-record-batch'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import type {EditStoryboardImageModalCtx} from './types'
import {nextTick} from './use-mirrored'

const TAB_SWITCH_SKELETON_MS = 380

export function createStoryboardModalImportOps(ctx: EditStoryboardImageModalCtx) {
    const isUploadingLocalImage = () =>
        matchesModalTaskOverlayKey(
            ctx.uploadingLocalImageAtKey.get(),
            ctx.overlayKeyParts(ctx.currentSceneIndex.get(), ctx.currentImageIndex.get(), 'local-upload')
        )

    const switchScene = async (index: number) => {
        if (index === ctx.currentSceneIndex.get()) return

        const keepSid = ctx.sceneStoryboardIdNum(index)
        ctx.suspendOtherStoryboardImageModalFollows(keepSid)

        ctx.showStoryboardScriptModal.set(false)
        ctx.leftPanelLoading.set(true)
        ctx.rightPanelLoading.set(true)
        ctx.currentSceneIndex.set(index)
        ctx.currentImageIndex.set(0)
        ctx.syncLocalSceneImagesFromSceneIndex(index)

        await nextTick()
        ctx.scrollActiveSceneTabIntoView()
        ctx.clearStaleModalGeneratingPlaceholders()
        void ctx.syncSceneDetailAndRestore(index)
        setTimeout(() => {
            ctx.leftPanelLoading.set(false)
            ctx.rightPanelLoading.set(false)
        }, TAB_SWITCH_SKELETON_MS)
    }

    const switchImage = (imageIndex: number) => {
        if (imageIndex === ctx.currentImageIndex.get()) return
        ctx.currentImageIndex.set(imageIndex)
    }

    const handleUploadLocalImage = () => {
        if (isUploadingLocalImage()) return
        const input = document.createElement('input')
        input.type = 'file'
        input.accept = 'image/*'
        input.onchange = async (e: Event) => {
            const file = (e.target as HTMLInputElement).files?.[0]
            if (!file) return

            const storyboardId = ctx.currentStoryboardId()
            if (!storyboardId) {
                message.warning(
                    translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.import.ops.e4caf04a')
                )
                return
            }

            const saveCtx = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
            if (!saveCtx) {
                message.warning(
                    translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.import.ops.7465eb32')
                )
                return
            }

            const sceneIdx = ctx.currentSceneIndex.get()
            const imgIdx = ctx.currentImageIndex.get()
            ctx.uploadingLocalImageAtKey.set(
                buildModalTaskOverlayKey(ctx.overlayKeyParts(sceneIdx, imgIdx, 'local-upload'))
            )
            const hideLoading = message.loading(
                translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.import.ops.3fa304a5'),
                0
            )
            try {
                const url = await uploadImageToOssWithToast(file)
                if (!url) return

                const record = await userStoryboardUpload({
                    projectId: saveCtx.projectId,
                    episodeId: saveCtx.episodeId,
                    storyboardId,
                    imageUrl: url,
                    mediaType: 'image'
                })

                const recordId = Number(record?.id)
                if (!Number.isFinite(recordId) || recordId <= 0) {
                    throw new Error(
                        translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.import.ops.353baf9c')
                    )
                }

                ctx.pendingImage.current = null
                const uploadCtx = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
                if (uploadCtx) clearProjectStoryboardRecordCache(uploadCtx)
                await ctx.refreshSceneRecords(ctx.currentSceneIndex.get(), recordId, undefined, {
                    force: true
                })
                message.success(
                    translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.import.ops.6ae0d599')
                )
            } catch (err: unknown) {
                const ax = err as {msg?: string; message?: string}
                message.error(
                    ax?.msg ||
                        ax?.message ||
                        translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.import.ops.aaeb748d')
                )
            } finally {
                hideLoading()
                if (
                    ctx.uploadingLocalImageAtKey.get() ===
                    buildModalTaskOverlayKey(
                        ctx.overlayKeyParts(ctx.currentSceneIndex.get(), ctx.currentImageIndex.get(), 'local-upload')
                    )
                ) {
                    ctx.uploadingLocalImageAtKey.set('')
                }
            }
        }
        input.click()
    }

    const handleOpenAssetLibrary = () => {
        ctx.showAssetLibraryModal.set(true)
    }

    const handleAssetLibraryImport = (asset: any) => {
        const imageUrl = String(asset?.url || asset?.thumbnail || '').trim()
        if (!imageUrl) {
            message.error(
                translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.import.ops.561c1817')
            )
            return
        }
        if (ctx.assetLibraryImportInFlight.current) return

        ctx.showAssetLibraryModal.set(false)
        ctx.assetLibraryImportInFlight.current = true

        void (async () => {
            const sceneIdx = ctx.currentSceneIndex.get()
            const imgIdx = ctx.currentImageIndex.get()
            ctx.uploadingLocalImageAtKey.set(
                buildModalTaskOverlayKey(ctx.overlayKeyParts(sceneIdx, imgIdx, 'asset-import'))
            )
            const hideLoading = message.loading(
                translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.import.ops.ef9b45b9'),
                0
            )
            try {
                const storyboardId = ctx.currentStoryboardId()
                if (!storyboardId) {
                    message.warning(
                        translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.import.ops.e4caf04a')
                    )
                    return
                }

                const saveCtx = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
                if (!saveCtx) {
                    message.warning(
                        translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.import.ops.7465eb32')
                    )
                    return
                }

                const existingRows = await ctx.fetchImageRecordsForStoryboard(storyboardId, {
                    force: true
                })
                const existing = existingRows.find(
                    (r) => String(r?.fileUrl ?? '').trim() === imageUrl && Number(r?.id) > 0
                )
                if (existing) {
                    ctx.pendingImage.current = null
                    await ctx.refreshSceneRecords(sceneIdx, Number(existing.id), undefined, {force: true})
                    message.success(
                        translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.import.ops.7849a85b')
                    )
                    return
                }

                const record = await userStoryboardUpload({
                    projectId: saveCtx.projectId,
                    episodeId: saveCtx.episodeId,
                    storyboardId,
                    imageUrl,
                    mediaType: 'image'
                })

                const recordId = Number(record?.id)
                if (!Number.isFinite(recordId) || recordId <= 0) {
                    throw new Error(
                        translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.import.ops.71b4f075')
                    )
                }

                ctx.pendingImage.current = null
                clearProjectStoryboardRecordCache(saveCtx)
                await ctx.refreshSceneRecords(sceneIdx, recordId, undefined, {force: true})
                message.success(
                    translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.import.ops.02288e4a')
                )
            } catch (err: unknown) {
                const ax = err as {msg?: string; message?: string}
                message.error(
                    ax?.msg ||
                        ax?.message ||
                        translateGlobal('components.steps.edit.storyboard.image.storyboard.modal.import.ops.8beb92af')
                )
            } finally {
                hideLoading()
                ctx.assetLibraryImportInFlight.current = false
                if (
                    ctx.uploadingLocalImageAtKey.get() ===
                    buildModalTaskOverlayKey(
                        ctx.overlayKeyParts(ctx.currentSceneIndex.get(), ctx.currentImageIndex.get(), 'asset-import')
                    )
                ) {
                    ctx.uploadingLocalImageAtKey.set('')
                }
            }
        })()
    }

    return {
        handleAssetLibraryImport,
        handleOpenAssetLibrary,
        handleUploadLocalImage,
        isUploadingLocalImage,
        switchImage,
        switchScene
    }
}
