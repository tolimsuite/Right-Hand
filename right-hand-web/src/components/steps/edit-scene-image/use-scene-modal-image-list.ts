'use client'

import {translate as translateGlobal, useTranslation} from '@/locales'
import {userAssetRpsFormImageList} from '@/utils/business-api'
import {createSceneModalImagePersistenceOps} from './scene-modal-image-persistence-ops'
import {isSinglePrimaryImageEditor, normalizeImageId} from './scene-modal-task-parsers'
import type {EditSceneImageModalCtx, EditSceneImageModalScene, ModalScopeSnapshot} from './types'

export interface SceneModalImageListApi {
    reserveSetRpsForm: (payload: {
        imageId?: number
        formId?: number
        imageType: 'scene' | 'character' | 'prop' | 'form'
    }) => Promise<boolean>
    reserveUnsetRpsForm: (payload: {imageId?: number; formId?: number}) => Promise<boolean>
    resolveImageIdFromFormImageList: (payload: {
        formId?: number
        imageId?: number
        imageUrl?: string
        imageTitle?: string
    }) => Promise<number | null>
    buildVisibleImagesForParent: () => any[]
    syncImageToRpsApi: (
        imageUrl: string,
        imageTitle: string,
        sourceType: 'upload' | 'official' | 'ai',
        currentImage?: any
    ) => Promise<{formId?: number; imageId?: number} | null>
    emitSceneTabUpdate: (images: any[], tabIndex?: number) => void
    syncLocalSceneImagesFromSceneIndex: (sceneIdx: number, opts?: {preservePending?: boolean}) => void
    scenesForImportModal: () => EditSceneImageModalScene[]
    syncAddedImageIdsFromParentScenes: () => void
    isCurrentImageCancelAddVisible: () => boolean
    currentSceneMainImageCount: () => number
    cancelAddDisabledTooltip: () => string
    canDeleteHistoryImage: (img: {rpsImageId?: number} | null | undefined) => boolean
    isHistoryItemMain: (imageIndex: number) => boolean
    canSetMainFromHistory: (imageIndex: number) => boolean
    buildInitFormImageListKey: () => string
    initFormImageListOnOpen: (options?: {focusImageId?: number | null}) => Promise<void>
    refreshAfterEditChatGenerate: (
        items: Array<{imageId: number; imageUrl: string}>,
        modalScope?: ModalScopeSnapshot
    ) => Promise<void>
    refreshFormImageListAfterTask: (
        focusImageId?: number | null,
        opts?: {
            imageUrl?: string | null
            retryDelaysMs?: number[]
            isCurrent?: () => boolean
        }
    ) => Promise<void>
    appendSettingCardToLocalListIfMissing: (payload: {
        imageId: number | null
        imageUrl: string
        title?: string
    }) => number
}

export function mapFormImageRowToLocalImage(row: any, formIdFallback: number, orderIndex: number) {
    const idRaw = Number(row?.id)
    const id = Number.isFinite(idRaw) ? `img-${idRaw}` : `form-${formIdFallback}-${orderIndex}`
    const url = String(row?.imageUrl || '').trim()
    return {
        id,
        url,
        thumbnail: url,
        title:
            String(row?.name || '').trim() ||
            translateGlobal('components.steps.edit.scene.image.use.scene.modal.image.list.10a20fe6', {
                p0: orderIndex + 1
            }),
        source: 'server',
        importDate: String(row?.updateTime || row?.createTime || '') || '',
        angles: [],
        rpsFormId: Number(row?.formId ?? formIdFallback),
        rpsImageId: Number(row?.id ?? NaN),
        promptText: typeof row?.promptText === 'string' ? row.promptText : null,
        referenceImages: Array.isArray(row?.referenceImages) ? [...row.referenceImages] : [],
        _serverSourceType: String(row?.sourceType || '').trim() || undefined,
        _isSet: Number(row?.isUse) === 1,
        canSplit: row?.canSplit === true
    }
}

export function useSceneModalImageList(ctx: EditSceneImageModalCtx): SceneModalImageListApi {
    const translate = useTranslation()
    const {
        buildVisibleImagesForParent,
        emitSceneTabUpdate,
        reserveSetRpsForm,
        reserveUnsetRpsForm,
        resolveImageIdFromFormImageList,
        syncImageToRpsApi,
        syncLocalSceneImagesFromSceneIndex
    } = createSceneModalImagePersistenceOps(ctx)

    function normalizeMainImageFlags(images: any[], focusImageId?: number | null) {
        if (!isSinglePrimaryImageEditor(ctx.props())) return images
        let mainIndex = -1
        for (let index = 0; index < images.length; index += 1) {
            if (images[index]?._isSet === true) mainIndex = index
        }
        if (focusImageId != null) {
            const focusIndex = images.findIndex(
                (image) => image?._isSet === true && Number(image?.rpsImageId) === Number(focusImageId)
            )
            if (focusIndex >= 0) mainIndex = focusIndex
        }
        return images.map((image, index) =>
            image?._isSet === true && index !== mainIndex ? {...image, _isSet: false} : image
        )
    }

    function scenesForImportModal() {
        return ctx.props().scenes.map((scene, index) => {
            if (index !== ctx.currentSceneIndex.get()) return scene
            const images = ctx.localSceneImages
                .get()
                .filter((img) => Boolean(img?.url))
                .map((img, i) => ({
                    id: img.id,
                    url: img.url,
                    thumbnail: img.thumbnail || img.url,
                    title:
                        img.title ||
                        img.name ||
                        translate('components.steps.edit.scene.image.use.scene.modal.image.list.697a70dd', {p0: i + 1}),
                    source: img.source,
                    importDate: img.importDate
                }))
            return {...scene, images}
        })
    }

    function syncAddedImageIdsFromParentScenes() {
        const si = ctx.currentSceneIndex.get()
        const sceneImages = ctx.props().scenes[si]?.images || []
        const next = new Set<string>()
        const visibleImages = isSinglePrimaryImageEditor(ctx.props()) ? sceneImages.slice(-1) : sceneImages
        for (const im of visibleImages) {
            const key = normalizeImageId(im?.id)
            if (key && !(im as {_pending?: boolean})?._pending) next.add(key)
        }
        ctx.addedImageIds.set(next)
    }

    const isCurrentImageCancelAddVisible = () => {
        const img = ctx.currentImg() as {id?: unknown} | null
        const key = normalizeImageId(img?.id)
        return Boolean(key && ctx.addedImageIds.get().has(key))
    }

    const currentSceneMainImageCount = () => {
        const sceneImages = ctx.props().scenes[ctx.currentSceneIndex.get()]?.images || []
        let count = 0
        for (const im of sceneImages) {
            const key = normalizeImageId((im as {id?: unknown})?.id)
            if (key && ctx.addedImageIds.get().has(key)) count += 1
        }
        return count
    }

    const cancelAddDisabledTooltip = () => {
        if (!isCurrentImageCancelAddVisible()) return ''
        if (currentSceneMainImageCount() <= 1) {
            return translate('components.steps.edit.scene.image.use.scene.modal.image.list.1c05620f')
        }
        return ''
    }

    function canDeleteHistoryImage(img: {rpsImageId?: number} | null | undefined): boolean {
        const rpsImageId = Number(img?.rpsImageId)
        return Number.isFinite(rpsImageId)
    }

    function isHistoryItemMain(imageIndex: number): boolean {
        const img = ctx.localSceneImages.get()[imageIndex] as {_isSet?: boolean} | undefined
        return img?._isSet === true
    }

    function canSetMainFromHistory(imageIndex: number): boolean {
        const img = ctx.localSceneImages.get()[imageIndex] as {url?: string} | undefined
        if (!img?.url || ctx.isHistoryItemGenerating(imageIndex) || isHistoryItemMain(imageIndex)) return false
        return true
    }

    function buildInitFormImageListKey() {
        const formIds = ctx.activeRpsFormIds() ?? []
        return `${ctx.props().imageType}|${ctx.currentSceneIndex.get()}|${ctx.activeRpsAssetId() ?? ''}|${Array.isArray(formIds) ? formIds.join(',') : ''}`
    }

    async function initFormImageListOnOpen(options?: {focusImageId?: number | null}) {
        if (!ctx.props().open) return
        const seq = ++ctx.initFormImageListSeq.current
        const expectedSceneIdx = ctx.currentSceneIndex.get()
        const expectedEditorScopeKey = ctx.buildEditorScopeKeyForSceneIndex(expectedSceneIdx)
        const canApply = () =>
            ctx.props().open &&
            ctx.currentSceneIndex.get() === expectedSceneIdx &&
            ctx.buildEditorScopeKeyForSceneIndex(ctx.currentSceneIndex.get()) === expectedEditorScopeKey

        const focusImageId =
            options?.focusImageId != null && Number.isFinite(Number(options.focusImageId))
                ? Number(options.focusImageId)
                : null

        function applyFocusIndex() {
            if (focusImageId == null) return
            const idx = ctx.localSceneImages.get().findIndex((img: any) => Number(img?.rpsImageId) === focusImageId)
            if (idx >= 0) ctx.currentImageIndex.set(idx)
        }

        const formIds = ctx.activeRpsFormIds() ?? []
        if (ctx.props().imageType === 'form' && formIds.length === 0) return

        const hasRpsContext = ctx.activeRpsAssetId() != null || (formIds?.length ?? 0) > 0
        if (hasRpsContext) ctx.lockLocalSceneImagesFromRps.current = true

        const pendingOnly = ctx.localSceneImages.get().filter((img: any) => img?._pending)

        if (ctx.props().imageType === 'form') {
            const formId = formIds[ctx.currentSceneIndex.get()]
            const fid = Number(formId)
            if (fid == null || !Number.isFinite(fid)) return
            try {
                const list = await userAssetRpsFormImageList({formId: fid, isUse: null})
                if (seq !== ctx.initFormImageListSeq.current || !canApply()) return
                const images = normalizeMainImageFlags(
                    (Array.isArray(list) ? list : []).map((r: any, i: number) =>
                        mapFormImageRowToLocalImage(r, fid, i)
                    ),
                    focusImageId
                )
                ctx.localSceneImages.set(ctx.finalizeLocalImagesWhileGenerating([...images, ...pendingOnly]))
                if (focusImageId != null) {
                    applyFocusIndex()
                } else {
                    ctx.currentImageIndex.set(images.length ? 0 : Math.max(0, pendingOnly.length - 1))
                }
            } catch {}
            return
        }

        try {
            const images: any[] = []

            if (formIds.length === 0) {
                const assetId = ctx.activeRpsAssetId()
                const assetType =
                    ctx.props().imageType === 'scene'
                        ? 'scene'
                        : ctx.props().imageType === 'character'
                          ? 'character'
                          : 'prop'

                const list = await userAssetRpsFormImageList({
                    formId: undefined,
                    assetId: assetId != null && Number.isFinite(Number(assetId)) ? Number(assetId) : undefined,
                    assetType,
                    isUse: null
                })

                if (seq !== ctx.initFormImageListSeq.current || !canApply()) return
                const arr = Array.isArray(list) ? list : []
                for (const [idx, r] of arr.entries()) {
                    const fidFallback = Number(r?.formId)
                    images.push(mapFormImageRowToLocalImage(r, Number.isFinite(fidFallback) ? fidFallback : 0, idx))
                }
            } else {
                const results = await Promise.all(
                    formIds
                        .map((f) => Number(f))
                        .filter((n) => Number.isFinite(n))
                        .map(async (fid) => {
                            const list = await userAssetRpsFormImageList({formId: fid, isUse: null})
                            return [fid, list] as const
                        })
                )
                if (seq !== ctx.initFormImageListSeq.current || !canApply()) return

                for (const [fid, list] of results) {
                    const arr = Array.isArray(list) ? list : []
                    for (const r of arr) {
                        if (!r) continue
                        images.push(mapFormImageRowToLocalImage(r, fid, images.length))
                    }
                }
            }

            if (!canApply()) return
            ctx.localSceneImages.set(
                ctx.finalizeLocalImagesWhileGenerating([
                    ...normalizeMainImageFlags(images, focusImageId),
                    ...pendingOnly
                ])
            )
            if (focusImageId != null) {
                applyFocusIndex()
            } else {
                ctx.currentImageIndex.set(images.length ? 0 : Math.max(0, pendingOnly.length - 1))
            }
        } catch {}
    }

    async function refreshAfterEditChatGenerate(
        items: Array<{imageId: number; imageUrl: string}>,
        modalScope?: ModalScopeSnapshot
    ) {
        ctx.preserveDialogueComposer.current = true
        if (modalScope && !ctx.isSameModalScope(modalScope)) return
        const focusImageId = items.length ? (items[items.length - 1]?.imageId ?? null) : null
        await refreshFormImageListAfterTask(focusImageId, {
            isCurrent: modalScope ? () => ctx.isSameModalScope(modalScope) : undefined
        })
        if (modalScope && !ctx.isSameModalScope(modalScope)) return
        emitSceneTabUpdate(buildVisibleImagesForParent())
    }

    async function refreshFormImageListAfterTask(
        focusImageId?: number | null,
        opts?: {
            imageUrl?: string | null
            retryDelaysMs?: number[]
            isCurrent?: () => boolean
        }
    ) {
        const isCurrent = opts?.isCurrent ?? (() => true)
        const fid = focusImageId != null && Number.isFinite(Number(focusImageId)) ? Number(focusImageId) : null
        const imageUrl = String(opts?.imageUrl || '').trim()
        const delays = opts?.retryDelaysMs ?? [450, 900, 1500]

        const isFound = () =>
            ctx.localSceneImages.get().some((img: any) => {
                if (fid != null && Number(img?.rpsImageId) === fid) return true
                if (imageUrl && String(img?.url || '').trim() === imageUrl) return true
                return false
            })

        if (!isCurrent()) return
        ctx.lastInitFormImageListKey.current = ''
        await initFormImageListOnOpen({focusImageId: fid})
        if (!isCurrent()) return
        if (isFound()) return

        for (const delay of delays) {
            await new Promise((r) => setTimeout(r, delay))
            if (!isCurrent()) return
            await initFormImageListOnOpen({focusImageId: fid})
            if (!isCurrent()) return
            if (isFound()) return
        }
    }

    function appendSettingCardToLocalListIfMissing(payload: {
        imageId: number | null
        imageUrl: string
        title?: string
    }): number {
        const url = String(payload.imageUrl || '').trim()
        if (!url) return -1

        const existingIdx = ctx.localSceneImages.get().findIndex((x: any) => {
            if (payload.imageId != null && Number(x?.rpsImageId) === payload.imageId) return true
            return String(x?.url || '').trim() === url
        })
        if (existingIdx >= 0) return existingIdx

        const formIds = ctx.activeRpsFormIds() ?? []
        const rawFormId =
            ctx.props().imageType === 'form'
                ? formIds[ctx.currentSceneIndex.get()]
                : formIds[ctx.currentSceneIndex.get()]
        const fid = Number(rawFormId)
        const newRow = {
            id:
                payload.imageId != null && Number.isFinite(payload.imageId)
                    ? `img-${payload.imageId}`
                    : `card-${Date.now()}`,
            url,
            thumbnail: url,
            title: payload.title || translate('components.steps.edit.scene.image.use.scene.modal.image.list.255b6f67'),
            source: 'server',
            importDate: new Date().toISOString(),
            angles: [],
            rpsFormId: Number.isFinite(fid) ? fid : 0,
            rpsImageId: payload.imageId ?? undefined,
            _serverSourceType: 'ai_builder',
            _isSet: true,
            canSplit: false
        }
        const currentImages = isSinglePrimaryImageEditor(ctx.props())
            ? ctx.localSceneImages.get().map((image) => (image._isSet ? {...image, _isSet: false} : image))
            : ctx.localSceneImages.get()
        ctx.localSceneImages.set([...currentImages, newRow])
        return ctx.localSceneImages.get().length - 1
    }

    return {
        reserveSetRpsForm,
        reserveUnsetRpsForm,
        resolveImageIdFromFormImageList,
        buildVisibleImagesForParent,
        syncImageToRpsApi,
        emitSceneTabUpdate,
        syncLocalSceneImagesFromSceneIndex,
        scenesForImportModal,
        syncAddedImageIdsFromParentScenes,
        isCurrentImageCancelAddVisible,
        currentSceneMainImageCount,
        cancelAddDisabledTooltip,
        canDeleteHistoryImage,
        isHistoryItemMain,
        canSetMainFromHistory,
        buildInitFormImageListKey,
        initFormImageListOnOpen,
        refreshAfterEditChatGenerate,
        refreshFormImageListAfterTask,
        appendSettingCardToLocalListIfMissing
    }
}
