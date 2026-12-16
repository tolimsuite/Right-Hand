'use client'

import {translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import {useCreationStore} from '@/stores/canvas/creation'
import {userAssetRpsFormImageCreate, userAssetRpsFormImageList, userAssetRpsFormImageUpdate} from '@/utils/business-api'
import {setFormImageInUse, unsetFormImageInUse} from '@/utils/form-image-auto-use'
import {isSinglePrimaryImageEditor} from './scene-modal-task-parsers'
import type {EditSceneImageModalCtx} from './types'

export function createSceneModalImagePersistenceOps(ctx: EditSceneImageModalCtx) {
    async function reserveSetRpsForm(payload: {
        imageId?: number
        formId?: number
        imageType: 'scene' | 'character' | 'prop' | 'form'
    }): Promise<boolean> {
        let imageId = payload.imageId
        if (
            (imageId == null || !Number.isFinite(Number(imageId))) &&
            payload.formId != null &&
            Number.isFinite(Number(payload.formId))
        ) {
            try {
                const list = await userAssetRpsFormImageList({formId: Number(payload.formId)})
                const preferred =
                    (Array.isArray(list) ? list : []).find(
                        (x: any) => Number(x?.isUse) === 1 && Number.isFinite(Number(x?.id))
                    ) ??
                    (Array.isArray(list) ? list : []).find((x: any) => Number.isFinite(Number(x?.id))) ??
                    null
                imageId = preferred ? Number(preferred.id) : undefined
            } catch {
                imageId = undefined
            }
        }
        if (imageId == null || !Number.isFinite(Number(imageId))) return true
        const ok = await setFormImageInUse(Number(imageId), {
            projectId: Number(useCreationStore.getState().currentProjectId) || undefined
        })
        if (!ok) {
            message.error(
                translateGlobal('components.steps.edit.scene.image.scene.modal.image.persistence.ops.8e3570ce')
            )
            return false
        }
        return true
    }

    async function resolveInUseImageIdByFormId(formId?: number): Promise<number | null> {
        if (formId == null || !Number.isFinite(Number(formId))) return null
        try {
            const list = await userAssetRpsFormImageList({formId: Number(formId), isUse: null})
            const first = Array.isArray(list) ? list[0] : null
            const id = Number(first?.id)
            return Number.isFinite(id) ? id : null
        } catch {
            return null
        }
    }

    async function reserveUnsetRpsForm(payload: {imageId?: number; formId?: number}): Promise<boolean> {
        let targetImageId =
            payload.imageId != null && Number.isFinite(Number(payload.imageId)) ? Number(payload.imageId) : null
        if (targetImageId == null) {
            targetImageId = await resolveInUseImageIdByFormId(payload.formId)
        }
        if (targetImageId == null) return true
        const pid = Number(useCreationStore.getState().currentProjectId)
        const result = await unsetFormImageInUse(Number(targetImageId), {
            projectId: Number.isFinite(pid) && pid > 0 ? pid : undefined
        })
        if (!result.ok) {
            message.error(
                result.reason ||
                    translateGlobal('components.steps.edit.scene.image.scene.modal.image.persistence.ops.113ad52b')
            )
            return false
        }
        return true
    }

    async function resolveImageIdFromFormImageList(payload: {
        formId?: number
        imageId?: number
        imageUrl?: string
        imageTitle?: string
    }): Promise<number | null> {
        const formId = payload.formId != null && Number.isFinite(Number(payload.formId)) ? Number(payload.formId) : null
        if (formId == null) {
            return payload.imageId != null && Number.isFinite(Number(payload.imageId)) ? Number(payload.imageId) : null
        }

        try {
            const list = await userAssetRpsFormImageList({formId})
            if (!Array.isArray(list) || list.length === 0) return null

            const normalizedInputId =
                payload.imageId != null && Number.isFinite(Number(payload.imageId)) ? Number(payload.imageId) : null
            if (normalizedInputId != null) {
                const hitById = list.find(
                    (x: any) => Number.isFinite(Number(x?.id)) && Number(x.id) === normalizedInputId
                )
                if (hitById?.id != null && Number.isFinite(Number(hitById.id))) return Number(hitById.id)
            }

            const normalizedUrl = String(payload.imageUrl || '').trim()
            if (normalizedUrl) {
                const hitByUrl = list.find((x: any) => String(x?.imageUrl || '').trim() === normalizedUrl)
                if (hitByUrl?.id != null && Number.isFinite(Number(hitByUrl.id))) return Number(hitByUrl.id)
            }

            const normalizedTitle = String(payload.imageTitle || '').trim()
            if (normalizedTitle) {
                const hitByName = list.find((x: any) => String(x?.name || '').trim() === normalizedTitle)
                if (hitByName?.id != null && Number.isFinite(Number(hitByName.id))) return Number(hitByName.id)
            }

            const fallback = list.find((x: any) => x?.id != null && Number.isFinite(Number(x.id)))
            return fallback?.id != null && Number.isFinite(Number(fallback.id)) ? Number(fallback.id) : null
        } catch {
            return null
        }
    }

    function buildVisibleImagesForParent() {
        const visibleImages = ctx.localSceneImages.get().filter((img) => !img._pending && img?._isSet === true)
        const normalizedImages = isSinglePrimaryImageEditor(ctx.props()) ? visibleImages.slice(-1) : visibleImages
        return normalizedImages.map((img) => {
            const {_pending, _rpsSourceType, _isSet, ...rest} = img
            return rest
        })
    }

    async function syncImageToRpsApi(
        imageUrl: string,
        imageTitle: string,
        sourceType: 'upload' | 'official' | 'ai',
        currentImage?: any
    ): Promise<{formId?: number; imageId?: number} | null> {
        const assetId = ctx.activeRpsAssetId()
        if (assetId == null || !imageUrl?.trim()) return null

        const formIds = ctx.activeRpsFormIds() ?? []
        let existingFormId: number | undefined
        const maybeCurrentFormId = Number(currentImage?.rpsFormId)

        if (ctx.props().imageType === 'form') {
            const id = formIds[ctx.currentSceneIndex.get()]
            existingFormId = id != null && Number.isFinite(Number(id)) ? Number(id) : undefined
        } else {
            const id = formIds[ctx.currentImageIndex.get()]
            existingFormId = id != null && Number.isFinite(Number(id)) ? Number(id) : undefined
        }

        const resolvedFormId = Number.isFinite(maybeCurrentFormId) ? maybeCurrentFormId : existingFormId
        if (resolvedFormId == null) {
            message.warning(
                translateGlobal('components.steps.edit.scene.image.scene.modal.image.persistence.ops.5ea9a603', {
                    p0: ctx.props().imageType ?? '',
                    p1: ctx.currentSceneIndex.get() ?? '',
                    p2: ctx.currentImageIndex.get() ?? ''
                })
            )
            return null
        }

        const maybeImageId = Number(currentImage?.rpsImageId)
        try {
            if (Number.isFinite(maybeImageId)) {
                const updated = await userAssetRpsFormImageUpdate({
                    imageId: maybeImageId,
                    imageUrl,
                    name: imageTitle
                })
                return {formId: resolvedFormId, imageId: Number(updated?.id ?? maybeImageId)}
            }
            const created = await userAssetRpsFormImageCreate({
                formId: resolvedFormId,
                imageUrl,
                name: imageTitle,
                sourceType: sourceType === 'ai' ? 'ai_auto' : sourceType,
                asInUse: false
            })
            return {formId: resolvedFormId, imageId: Number(created?.id)}
        } catch (e: unknown) {
            const err = e as {msg?: string; message?: string}
            message.warning(
                err?.msg ||
                    err?.message ||
                    translateGlobal('components.steps.edit.scene.image.scene.modal.image.persistence.ops.0a0beacf')
            )
            return null
        }
    }

    function emitSceneTabUpdate(images: any[], tabIndex?: number) {
        const ci = tabIndex ?? ctx.currentSceneIndex.get()
        const prev = ctx.props().scenes[ci] || {name: '', images: []}
        ctx.props().onUpdate(ci, {
            ...prev,
            images
        })
    }

    function syncLocalSceneImagesFromSceneIndex(sceneIdx: number, opts?: {preservePending?: boolean}) {
        const sceneImages = ctx.props().scenes[sceneIdx]?.images || []
        const sceneIds = new Set(sceneImages.map((img: any) => img.id).filter(Boolean))
        const pendingOnly = opts?.preservePending
            ? ctx.localSceneImages.get().filter((img: any) => img?._pending && img?.id && !sceneIds.has(img.id))
            : []
        const mainImageIndex = isSinglePrimaryImageEditor(ctx.props()) ? sceneImages.length - 1 : -1
        ctx.localSceneImages.set([
            ...sceneImages.map((img: any, index: number) => ({
                ...img,
                _isSet: mainImageIndex < 0 || index === mainImageIndex
            })),
            ...pendingOnly
        ])
        const n = ctx.localSceneImages.get().length
        if (n === 0) {
            ctx.currentImageIndex.set(0)
        } else if (ctx.currentImageIndex.get() >= n) {
            ctx.currentImageIndex.set(n - 1)
        }
    }

    return {
        buildVisibleImagesForParent,
        emitSceneTabUpdate,
        reserveSetRpsForm,
        reserveUnsetRpsForm,
        resolveImageIdFromFormImageList,
        syncImageToRpsApi,
        syncLocalSceneImagesFromSceneIndex
    }
}
