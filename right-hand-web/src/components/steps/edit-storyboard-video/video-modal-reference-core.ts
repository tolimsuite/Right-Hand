'use client'

import {translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import {resolveStoryboardPanelCoverImage} from '@/utils/storyboard-image-cover'
import {
    isEmptyPromptAssetUrl,
    mergeReferenceImageItems,
    type PromptAssetItem,
    splitResolvedPromptAssetsToReferenceBuckets
} from '@/utils/storyboard-prompt-asset-ref'
import {
    inferLegacyAssetTypeFromTitle,
    stripLegacyStoryboardGenerating,
    stripLegacyStoryboardScriptPrefix,
    stripLegacyStoryboardVideoPrefix
} from '@/utils/steps/legacy-zh'
import type {ReferenceImageItem, VideoModalCtx} from './types'

const MAX_IMAGE_TO_VIDEO_REFERENCE_COUNT = 1

export function createVideoModalReferenceCore(ctx: VideoModalCtx) {
    function referenceImageGet(): ReferenceImageItem | null {
        const first = ctx.referenceImages.get()[0]
        return first ?? null
    }

    function setReferenceImage(v: ReferenceImageItem | null) {
        if (!v) {
            ctx.referenceImages.set([])
            return
        }
        if (ctx.referenceImages.get().length === 0) {
            ctx.referenceImages.set([v])
        } else {
            ctx.referenceImages.set([v, ...ctx.referenceImages.get().slice(1)])
        }
    }

    function cleanStoryboardScriptTabLabel(raw: string, fallbackIndex: number): string {
        const t = String(raw || '').trim()
        const cleaned = stripLegacyStoryboardGenerating(stripLegacyStoryboardVideoPrefix(t)).trim()
        return (
            cleaned ||
            translateGlobal('components.steps.edit.storyboard.video.video.modal.reference.core.bd6083f2', {
                p0: fallbackIndex + 1
            })
        )
    }

    function referenceStepTabName(): string {
        const sp = ctx.resolveScriptPanelForSceneIndex(ctx.currentSceneIndex.get())
        return cleanStoryboardScriptTabLabel(sp?.title || ctx.scriptRowLabel(), ctx.currentSceneIndex.get())
    }

    function currentPanelStoryboardImages(): any[] {
        const idx = ctx.currentSceneIndex.get()
        const cached = ctx.stepPanelImagesCache.get()[idx]
        if (cached?.length) return cached
        return ctx.localStoryboardImagesForScene(idx)
    }

    function storyboardScriptAssetGroups(): {label: string; images: any[]}[] {
        return ctx
            .scriptPanels()
            .map((panel, idx) => {
                const images = (Array.isArray(panel.images) ? panel.images : [])
                    .filter((img: any) => String(img?.url || img?.thumbnail || '').trim())
                    .map((img: any, j: number) => ({
                        ...img,
                        id: img.id || `sb-ref-${idx}-${j}-${img.url || img.thumbnail || j}`
                    }))
                const shortName = stripLegacyStoryboardScriptPrefix(cleanStoryboardScriptTabLabel(panel.title, idx))
                return {
                    label: translateGlobal(
                        'components.steps.edit.storyboard.video.video.modal.reference.core.28b0016f',
                        {
                            p0: idx + 1,
                            p1:
                                (shortName ||
                                    translateGlobal(
                                        'components.steps.edit.storyboard.video.video.modal.reference.core.e62776b1'
                                    )) ??
                                ''
                        }
                    ),
                    images
                }
            })
            .filter((g) => g.images.length > 0)
    }

    function resolveSceneCoverImageUrl(sceneIdx: number): string {
        const sp = ctx.resolveScriptPanelForSceneIndex(sceneIdx)
        const scene = ctx.props().scenes[sceneIdx]
        const cover = resolveStoryboardPanelCoverImage({
            images: sp?.images ?? scene?.storyboardImages,
            finalImageUrl: sp?.finalImageUrl
        })
        return String(cover?.thumbnail || cover?.url || '').trim()
    }

    function mapStoryboardCoverToReferenceImage(cover: {
        id?: string | number
        url?: string
        thumbnail?: string
        title?: string
        name?: string
        isSelected?: boolean
        _fromServer?: boolean
        _serverRow?: {id?: number}
    }) {
        const url = String(cover?.url || cover?.thumbnail || '').trim()
        if (!url) return null
        const rawId = cover?.id ?? cover?._serverRow?.id
        return {
            id: rawId != null && String(rawId).trim() ? String(rawId) : `storyboard-cover-${Date.now()}`,
            url,
            thumbnail: String(cover?.thumbnail || cover?.url || url),
            title:
                cover?.title ||
                cover?.name ||
                translateGlobal('components.steps.edit.storyboard.video.video.modal.reference.core.69249bbd'),
            name:
                cover?.name ||
                cover?.title ||
                translateGlobal('components.steps.edit.storyboard.video.video.modal.reference.core.69249bbd'),
            ...(cover?._fromServer ? {_fromServer: true, _serverRow: cover._serverRow} : {}),
            ...(cover?.isSelected != null ? {isSelected: cover.isSelected} : {})
        }
    }

    function resolveDefaultStoryboardReferenceImage(sceneIdx: number) {
        const sp = ctx.resolveScriptPanelForSceneIndex(sceneIdx)
        const scene = ctx.props().scenes[sceneIdx]
        const cover = resolveStoryboardPanelCoverImage({
            images: sp?.images ?? scene?.storyboardImages,
            finalImageUrl: sp?.finalImageUrl
        })
        if (!cover) return null
        return mapStoryboardCoverToReferenceImage(cover)
    }

    function resetStoryboardReferenceState() {
        ctx.referenceImages.set([])
        ctx.referenceVideos.set([])
        ctx.sceneImages.set([])
        ctx.characterImages.set([])
        ctx.propImages.set([])
        ctx.otherImages.set([])
    }

    function collectReferenceImageUrls(): string[] {
        return ctx.referenceImages
            .get()
            .map((r) => String(r.url || r.thumbnail || '').trim())
            .filter(Boolean)
    }

    function validateImageToVideoReferenceImages(images: string[]): boolean {
        if (images.length > MAX_IMAGE_TO_VIDEO_REFERENCE_COUNT) {
            message.warning(
                translateGlobal('components.steps.edit.storyboard.video.video.modal.reference.core.00e39c36')
            )
            return false
        }
        return true
    }

    function normalizeImageToVideoReferenceItems<T extends {url?: string; thumbnail?: string}>(items: T[]): T[] {
        if (items.length <= MAX_IMAGE_TO_VIDEO_REFERENCE_COUNT) return items
        message.warning(translateGlobal('components.steps.edit.storyboard.video.video.modal.reference.core.5cb5e738'))
        return items.slice(0, MAX_IMAGE_TO_VIDEO_REFERENCE_COUNT)
    }

    function applyDefaultStoryboardReferenceImages(sceneIdx: number) {
        const main = resolveDefaultStoryboardReferenceImage(sceneIdx)
        if (!main) return
        ctx.referenceImages.set(normalizeImageToVideoReferenceItems([main]))
        ctx.sceneImages.set([main])
    }

    function syncResolvedPromptAssetsToImportReferences(
        assets: PromptAssetItem[],
        mode: 'imageToVideo' | 'multiParam'
    ) {
        const withUrl = assets.filter((a) => !isEmptyPromptAssetUrl(a.url))
        if (!withUrl.length) return

        if (mode === 'imageToVideo') return

        const buckets = splitResolvedPromptAssetsToReferenceBuckets(withUrl, (item) => inferMultiParamAssetType(item))
        ctx.sceneImages.set(mergeReferenceImageItems(ctx.sceneImages.get(), buckets.scene))
        ctx.characterImages.set(mergeReferenceImageItems(ctx.characterImages.get(), buckets.character))
        ctx.propImages.set(mergeReferenceImageItems(ctx.propImages.get(), buckets.prop))
        ctx.otherImages.set(mergeReferenceImageItems(ctx.otherImages.get(), buckets.other))
    }

    function resolveBaseImageRecordId(): number | undefined {
        const refId = Number(referenceImageGet()?.id)
        if (Number.isFinite(refId) && refId > 0) return refId
        return undefined
    }

    function handleImportReference() {
        ctx.selectReferenceModalOpen.set(true)
    }

    function handleMultiParamImportReference() {
        ctx.selectMultiParamReferenceModalOpen.set(true)
    }

    function mapMultiParamReferenceImportItem(item: any, idx: number) {
        return {
            ...item,
            id: item.id || `multi-ref-${Date.now()}-${idx}-${Math.random().toString(36).slice(2, 6)}`,
            url: item.url || item.thumbnail,
            thumbnail: item.thumbnail || item.url,
            title: item.title || item.name
        }
    }

    function inferMultiParamAssetType(item: any): 'scene' | 'character' | 'prop' | 'other' {
        const id = String(item?.id ?? '')
        if (id.includes('proj-scene') || id.includes('scene')) return 'scene'
        if (id.includes('proj-char') || id.includes('character')) return 'character'
        if (id.includes('proj-prop') || id.includes('prop')) return 'prop'
        const title = String(item?.title || item?.name || '')
        return inferLegacyAssetTypeFromTitle(title)
    }

    return {
        applyDefaultStoryboardReferenceImages,
        cleanStoryboardScriptTabLabel,
        collectReferenceImageUrls,
        currentPanelStoryboardImages,
        handleImportReference,
        handleMultiParamImportReference,
        inferMultiParamAssetType,
        mapMultiParamReferenceImportItem,
        normalizeImageToVideoReferenceItems,
        referenceImageGet,
        referenceStepTabName,
        resetStoryboardReferenceState,
        resolveBaseImageRecordId,
        resolveDefaultStoryboardReferenceImage,
        resolveSceneCoverImageUrl,
        setReferenceImage,
        storyboardScriptAssetGroups,
        syncResolvedPromptAssetsToImportReferences,
        validateImageToVideoReferenceImages
    }
}
