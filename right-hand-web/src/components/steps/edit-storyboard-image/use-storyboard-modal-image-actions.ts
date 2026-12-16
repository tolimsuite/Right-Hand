'use client'

import {useTranslation} from '@/locales'
import {MEDIA_SOURCE} from '@/utils/steps/media-source'
import {message, Modal} from 'antd'
import {
    userStoryboardRecordDelete,
    userStoryboardSetFinalImage,
    userStoryboardUnSetFinalImage,
    userStoryboardUpload
} from '@/utils/business-api'
import {resolveStoryboardImageModalCloseDismiss} from '@/utils/storyboard-image-modal-auto-reopen'
import {
    clearModalImageGenSession,
    markModalImageGenUserDismissed,
    readModalImageGenSession
} from '@/utils/storyboard-image-modal-gen-session'
import {releaseStoryboardImageModalLiveOwned} from '@/utils/storyboard-image-modal-owned-follow'
import {clearProjectStoryboardRecordCache} from '@/utils/storyboard-record-batch'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {downloadMediaFileWithToast} from '@/utils/media-file-download'
import {createStoryboardModalImportOps} from './storyboard-modal-import-ops'
import type {EditStoryboardImageModalCtx} from './types'
import {STORYBOARD_GENERATED_IMAGE_DEFAULT_TITLE_KEY} from './types'
import {nextTick} from './use-mirrored'

export interface StoryboardModalImageActionsApi {
    isUploadingLocalImage: () => boolean
    switchScene: (index: number) => Promise<void>
    switchImage: (imageIndex: number) => void
    handleUploadLocalImage: () => void
    handleOpenAssetLibrary: () => void
    handleAssetLibraryImport: (asset: any) => void
    startEditImageTitle: (index: number) => void
    handleImageTitleBlur: (index: number) => void
    canDeleteHistoryImage: (img: any) => boolean
    removeLocalPendingImage: (index: number) => void
    handleDownloadImage: (imageIndex: number) => void
    handleDeleteImage: (imageIndex: number) => void
    persistManualStoryboardImageUrl: (imageUrl: string) => Promise<number | null>
    resolveOrPersistStoryboardImageRecordId: (img: any) => Promise<number | null>
    handleConfirmAddImage: (index: number) => Promise<void>
    handleAddStoryboardImage: () => Promise<void>
    handleCancelAddImage: (index: number) => Promise<void>
    handleSetMainFromHistory: (imageIndex: number) => Promise<void>
    handleCancel: () => void
}

export function useStoryboardModalImageActions(ctx: EditStoryboardImageModalCtx): StoryboardModalImageActionsApi {
    const translate = useTranslation()
    const {
        handleAssetLibraryImport,
        handleOpenAssetLibrary,
        handleUploadLocalImage,
        isUploadingLocalImage,
        switchImage,
        switchScene
    } = createStoryboardModalImportOps(ctx)
    const startEditImageTitle = (index: number) => {
        ctx.editingImageTitleIndex.set(index)
        ctx.editingImageTitle.set(
            ctx.currentSceneImages()[index]?.title || translate(STORYBOARD_GENERATED_IMAGE_DEFAULT_TITLE_KEY)
        )
    }

    const handleImageTitleBlur = (index: number) => {
        if (ctx.editingImageTitleIndex.get() === index) {
            const nextTitle =
                ctx.editingImageTitle.get().trim() || translate(STORYBOARD_GENERATED_IMAGE_DEFAULT_TITLE_KEY)
            const updatedScenes = [...ctx.props().scenes]
            if (updatedScenes[ctx.currentSceneIndex.get()].images?.[index]) {
                updatedScenes[ctx.currentSceneIndex.get()].images![index].title = nextTitle
                ctx.emitUpdate(ctx.currentSceneIndex.get(), {
                    images: updatedScenes[ctx.currentSceneIndex.get()].images
                })
                message.success(
                    translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.8f7812b4')
                )
            }
        }
        ctx.editingImageTitleIndex.set(null)
        ctx.editingImageTitle.set('')
    }

    function canDeleteHistoryImage(img: any): boolean {
        if (!img || img._generating || ctx.isDeletingRecord.get()) return false
        if (ctx.resolveStoryboardRecordId(img)) return true
        return !!img._pending
    }

    function removeLocalPendingImage(index: number) {
        const img = ctx.localSceneImages.get()[index] as Record<string, unknown> | undefined
        if (!img) return

        const imgId = String(img.id || '')
        const nextAddedIds = new Set(ctx.addedImageIds.get())
        nextAddedIds.delete(imgId)
        ctx.addedImageIds.set(nextAddedIds)

        const ci = ctx.currentSceneIndex.get()
        const parentImages = ctx.props().scenes[ci]?.images || []
        const inParent = parentImages.some((x: any) => x.id === img.id)

        if (inParent) {
            const nextImages = parentImages.filter((x: any) => x.id !== img.id)
            ctx.emitUpdate(ci, {...ctx.props().scenes[ci], images: nextImages})
        }

        ctx.localSceneImages.set(ctx.localSceneImages.get().filter((_, i) => i !== index))
        if (ctx.pendingImage.current?.id === img.id) ctx.pendingImage.current = null

        void nextTick(() => {
            const n = ctx.localSceneImages.get().length
            if (n === 0) {
                ctx.currentImageIndex.set(0)
            } else if (ctx.currentImageIndex.get() >= n) {
                ctx.currentImageIndex.set(n - 1)
            }
        })
    }

    const handleDownloadImage = (imageIndex: number) => {
        const img = ctx.currentSceneImages()[imageIndex]
        if (img && img.url) {
            void downloadMediaFileWithToast(
                img.url,
                img.title ||
                    translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.177a7241', {
                        p0: imageIndex + 1
                    }),
                translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.1f7ddfb7')
            )
        } else {
            message.warning(
                translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.11ac9743')
            )
        }
    }

    const handleDeleteImage = (imageIndex: number) => {
        const img = ctx.currentSceneImages()[imageIndex]
        if (!canDeleteHistoryImage(img)) {
            message.warning(
                translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.a128e644')
            )
            return
        }

        Modal.confirm({
            title: translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.4cb3632c'),
            content: translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.9db465a8'),
            okText: translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.276b46df'),
            cancelText: translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.000894d0'),
            onOk: async () => {
                const recordId = ctx.resolveStoryboardRecordId(img)
                const storyboardId = ctx.currentStoryboardId()

                if (recordId && storyboardId) {
                    ctx.isDeletingRecord.set(true)
                    try {
                        const saveCtx = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
                        await userStoryboardRecordDelete({storyboardId, recordId})
                        if (saveCtx) clearProjectStoryboardRecordCache(saveCtx)
                        await ctx.refreshSceneRecords(ctx.currentSceneIndex.get(), undefined, undefined, {
                            force: true
                        })
                        message.success(
                            translate(
                                'components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.0f3020fb'
                            )
                        )
                    } catch (e: unknown) {
                        const err = e as {msg?: string; message?: string}
                        message.error(
                            err?.msg ||
                                err?.message ||
                                translate(
                                    'components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.808279a7'
                                )
                        )
                        throw e
                    } finally {
                        ctx.isDeletingRecord.set(false)
                    }
                    return
                }

                removeLocalPendingImage(imageIndex)
                message.success(
                    translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.aa89f19c')
                )
            }
        })
    }

    async function persistManualStoryboardImageUrl(imageUrl: string): Promise<number | null> {
        const url = String(imageUrl || '').trim()
        if (!url) return null

        const storyboardId = ctx.currentStoryboardId()
        if (!storyboardId) return null

        const saveCtx = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
        if (!saveCtx) return null

        const record = await userStoryboardUpload({
            projectId: saveCtx.projectId,
            episodeId: saveCtx.episodeId,
            storyboardId,
            imageUrl: url,
            mediaType: 'image'
        })
        const recordId = Number(record?.id)
        return Number.isFinite(recordId) && recordId > 0 ? recordId : null
    }

    async function resolveOrPersistStoryboardImageRecordId(img: any): Promise<number | null> {
        const existing = ctx.resolveStoryboardRecordId(img)
        if (existing) return existing
        return persistManualStoryboardImageUrl(String(img?.url || ''))
    }

    const handleConfirmAddImage = async (index: number) => {
        if (ctx.isSettingFinalImage.get()) return

        const storyboardId = ctx.currentStoryboardId()
        if (!storyboardId) {
            message.warning(
                translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.e4caf04a')
            )
            return
        }

        const img = ctx.localSceneImages.get()[index] as any
        if (!img) {
            message.warning(
                translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.7dd237b1')
            )
            return
        }

        if (!String(img.url || '').trim()) {
            message.warning(
                translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.8d7d5165')
            )
            return
        }

        ctx.isSettingFinalImage.set(true)
        try {
            const saveCtx = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
            if (!saveCtx) {
                message.warning(
                    translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.4dd9a80c')
                )
                return
            }

            const recordId = await resolveOrPersistStoryboardImageRecordId(img)
            if (!recordId) {
                message.warning(
                    translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.e082b282')
                )
                return
            }

            await userStoryboardSetFinalImage({
                projectId: saveCtx.projectId,
                episodeId: saveCtx.episodeId,
                storyboardId,
                recordId
            })
            clearProjectStoryboardRecordCache(saveCtx)
            await ctx.refreshHeaderTabs(true)

            if (img._pending) {
                delete img._pending
                ctx.pendingImage.current = null
            }

            await ctx.refreshSceneRecords(ctx.currentSceneIndex.get(), recordId, undefined, {
                force: true
            })
            const imgId = String(recordId)
            ctx.addedImageIds.set(new Set([...ctx.addedImageIds.get(), imgId]))
            message.success(
                translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.f10852ab')
            )
        } catch (e: unknown) {
            const err = e as {msg?: string; message?: string}
            message.error(
                err?.msg ||
                    err?.message ||
                    translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.2cf0d1d3')
            )
        } finally {
            ctx.isSettingFinalImage.set(false)
        }
    }

    const handleAddStoryboardImage = async () => {
        const idx = ctx.currentImageIndex.get()
        const img = ctx.localSceneImages.get()[idx] as any
        if (!img) {
            message.warning(
                translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.c5e39d70')
            )
            return
        }
        if (img?._pending) {
            await handleConfirmAddImage(idx)
            return
        }
        if (ctx.pendingImage.current?.id) {
            const pendingIndex = ctx.localSceneImages
                .get()
                .findIndex((x: any) => x?.id === ctx.pendingImage.current?.id && x?._pending)
            if (pendingIndex >= 0) {
                ctx.currentImageIndex.set(pendingIndex)
                await handleConfirmAddImage(pendingIndex)
                return
            }
        }
        if (ctx.resolveStoryboardRecordId(img) || String(img.url || '').trim()) {
            await handleConfirmAddImage(idx)
            return
        }
        message.warning(translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.10614706'))
    }

    const handleCancelAddImage = async (index: number) => {
        if (ctx.isSettingFinalImage.get()) return

        const img = ctx.localSceneImages.get()[index] as Record<string, unknown> | undefined
        if (!img) return

        const imgId = String(img.id || '')
        const nextAddedIds = new Set(ctx.addedImageIds.get())
        nextAddedIds.delete(imgId)
        ctx.addedImageIds.set(nextAddedIds)

        if (img._fromServer) {
            const storyboardId = ctx.currentStoryboardId()
            const recordId = ctx.resolveStoryboardRecordId(img)
            if (!storyboardId || !recordId) {
                message.warning(
                    translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.e4caf04a')
                )
                return
            }

            ctx.isSettingFinalImage.set(true)
            try {
                const saveCtx = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
                await userStoryboardUnSetFinalImage({
                    ...(saveCtx ? {projectId: saveCtx.projectId, episodeId: saveCtx.episodeId} : {}),
                    storyboardId,
                    recordId
                })
                if (saveCtx) clearProjectStoryboardRecordCache(saveCtx)
                await ctx.refreshSceneRecords(ctx.currentSceneIndex.get(), undefined, undefined, {
                    force: true
                })
                message.success(
                    translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.6e69ec9e')
                )
            } catch (e: unknown) {
                const err = e as {msg?: string; message?: string}
                message.error(
                    err?.msg ||
                        err?.message ||
                        translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.aab44678')
                )
            } finally {
                ctx.isSettingFinalImage.set(false)
            }
            return
        }

        const ci = ctx.currentSceneIndex.get()
        const parentImages = ctx.props().scenes[ci]?.images || []
        const inParent = parentImages.some((x: any) => x.id === img.id)

        if (inParent) {
            const nextImages = parentImages.filter((x: any) => x.id !== img.id)
            ctx.emitUpdate(ci, {...ctx.props().scenes[ci], images: nextImages})
        }

        ctx.localSceneImages.set(ctx.localSceneImages.get().filter((_, i) => i !== index))
        if (ctx.pendingImage.current?.id === img.id) ctx.pendingImage.current = null

        void nextTick(() => {
            const n = ctx.localSceneImages.get().length
            if (n === 0) {
                ctx.currentImageIndex.set(0)
            } else if (ctx.currentImageIndex.get() >= n) {
                ctx.currentImageIndex.set(n - 1)
            }
        })

        message.success(translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.121943f6'))
    }

    async function handleSetMainFromHistory(imageIndex: number) {
        if (ctx.isSettingFinalImage.get()) return
        ctx.currentImageIndex.set(imageIndex)
        await handleConfirmAddImage(imageIndex)
    }

    const handleCancel = () => {
        const sceneIdx = ctx.currentSceneIndex.get()

        if (ctx.isSelectingSceneImage.get()) {
            if (ctx.selectedSceneImageIndex.get() !== null) {
                const selectedSceneIndex = ctx.selectedSceneImageIndex.get()!
                const firstImage = ctx.getFirstSceneImage(selectedSceneIndex)

                if (firstImage) {
                    const now = new Date()
                    const newImage = {
                        ...firstImage,
                        id: Date.now().toString() + Math.random().toString(36).substr(2, 9),
                        source: MEDIA_SOURCE.SCENE_LINK,
                        importDate: now.toISOString(),
                        createdAt: now.toISOString()
                    }

                    const updatedScenes = [...ctx.props().scenes]
                    if (!updatedScenes[ctx.currentSceneIndex.get()].images) {
                        updatedScenes[ctx.currentSceneIndex.get()].images = []
                    }

                    if (ctx.addingAfterIndex.current !== null) {
                        updatedScenes[ctx.currentSceneIndex.get()].images!.splice(
                            ctx.addingAfterIndex.current + 1,
                            0,
                            newImage
                        )
                        ctx.currentImageIndex.set(ctx.addingAfterIndex.current + 1)
                    } else {
                        updatedScenes[ctx.currentSceneIndex.get()].images!.push(newImage)
                        ctx.currentImageIndex.set(updatedScenes[ctx.currentSceneIndex.get()].images!.length - 1)
                    }

                    ctx.emitUpdate(ctx.currentSceneIndex.get(), updatedScenes[ctx.currentSceneIndex.get()])
                    message.success(
                        translate('components.steps.edit.storyboard.image.use.storyboard.modal.image.actions.73f9b5ab')
                    )
                }
            }

            ctx.isSelectingSceneImage.set(false)
            ctx.selectedSceneImageIndex.set(null)
            ctx.addingAfterIndex.current = null
        } else {
            const updatedScenes = [...ctx.props().scenes]
            if (!updatedScenes[ctx.currentSceneIndex.get()].images) {
                updatedScenes[ctx.currentSceneIndex.get()].images = []
            }
            updatedScenes[ctx.currentSceneIndex.get()].images = ctx.localSceneImages
                .get()
                .filter((img) => !img._pending)
                .map((img) => {
                    const {_pending, ...rest} = img
                    void _pending
                    return rest
                })

            if (updatedScenes[ctx.currentSceneIndex.get()].images!.length > 0) {
                ctx.emitUpdate(ctx.currentSceneIndex.get(), updatedScenes[ctx.currentSceneIndex.get()])
            }
        }

        const closeDismiss = resolveStoryboardImageModalCloseDismiss({
            session: readModalImageGenSession(ctx.storyboardImageModalSessionScope()),
            currentSceneIdx: sceneIdx,
            currentImageIdx: ctx.currentImageIndex.get(),
            currentStoryboardId: ctx.sceneStoryboardIdNum(sceneIdx),
            hasPendingForCurrent: ctx.isAnyModalGenerationPendingForScene(sceneIdx)
        })
        if (closeDismiss?.type === 'dialogue') {
            ctx.dismissModalDialogueUi(closeDismiss.storyboardId, closeDismiss.sceneIdx, closeDismiss.imageIdx)
        } else if (closeDismiss?.type === 'overlay') {
            markModalImageGenUserDismissed(closeDismiss.storyboardId, ctx.storyboardImageModalSessionScope())
            clearModalImageGenSession(ctx.storyboardImageModalSessionScope())
            releaseStoryboardImageModalLiveOwned(closeDismiss.storyboardId)
        } else if (closeDismiss?.type === 'storyboard') {
            ctx.dismissModalStoryboardImageUi(closeDismiss.storyboardId, closeDismiss.sceneIdx)
        } else {
            const sid = ctx.sceneStoryboardIdNum(sceneIdx)
            if (sid != null) releaseStoryboardImageModalLiveOwned(sid)
        }

        ctx.emitOpenChange(false)
    }

    return {
        isUploadingLocalImage,
        switchScene,
        switchImage,
        handleUploadLocalImage,
        handleOpenAssetLibrary,
        handleAssetLibraryImport,
        startEditImageTitle,
        handleImageTitleBlur,
        canDeleteHistoryImage,
        removeLocalPendingImage,
        handleDownloadImage,
        handleDeleteImage,
        persistManualStoryboardImageUrl,
        resolveOrPersistStoryboardImageRecordId,
        handleConfirmAddImage,
        handleAddStoryboardImage,
        handleCancelAddImage,
        handleSetMainFromHistory,
        handleCancel
    }
}
