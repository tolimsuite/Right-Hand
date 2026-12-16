'use client'

import {useTranslation} from '@/locales'
import {message} from 'antd'
import {isStoryboardVideoTaskOngoing} from '@/hooks/use-storyboard-video-generate-task'
import {userReferenceAudioDelete} from '@/utils/business-api'
import {type ReferenceMediaItem} from '@/utils/reference-media-item'
import {fetchUserStoryboardDetailOnce} from '@/utils/storyboard-detail-once'
import {readStoryboardDetailPromptField} from '@/utils/storyboard-prompt-generate-flow'
import {validateImageToVideoPromptPlain} from '@/utils/storyboard-video-prompt-save'
import {
    collectNewlyAddedPromptAudioAssets,
    mergeReferenceAudioLists,
    removeAudioFromPromptAndList,
    syncAudioPlaceholdersIntoPrompt
} from '@/utils/storyboard-video-reference-audio-wire'
import {
    collectNewlyAddedPromptVideoAssets,
    mergeReferenceVideoLists,
    removeVideoFromPromptAndList,
    syncVideoPlaceholdersIntoPrompt
} from '@/utils/storyboard-video-reference-video-wire'
import type {VideoModalCtx, VideoModalPromptApi} from './types'

import {useVideoModalPromptEditorOps} from './use-video-modal-prompt-editor-ops'

export function useVideoModalPrompt(ctx: VideoModalCtx): void {
    const translate = useTranslation()
    const {
        applyMultiParamPromptFromApi,
        applyVideoParamSelectionsFromPlain,
        applyVideoPromptFromApi,
        aspectRatioEnumOptions,
        beginVideoPromptApply,
        cameraMovementOptions,
        edgeVideoPromptPlain,
        ensureDictLoaded,
        handleEdgeVideoPromptEditorChange,
        handleImageToVideoPromptEditorChange,
        handleMultiParamPromptEditorChange,
        imageToVideoPromptPlain,
        invalidateVideoPromptApply,
        isStoryboardVideoPromptGeneratingForScene,
        multiParamPromptParamGroups,
        multiParamPromptPlain,
        renderStoryboardVideoPromptApiTextToEditor,
        shootingTechniqueOptions,
        showGeneratingMultiParamPromptForScene,
        showGeneratingVideoPromptForScene,
        videoPromptParamGroups
    } = useVideoModalPromptEditorOps(ctx)

    async function fetchStoryboardImageToVideoPrompt(storyboardId: number): Promise<string> {
        const row = await fetchUserStoryboardDetailOnce(storyboardId)
        return readStoryboardDetailPromptField(row, 'videoPromptImage')
    }

    async function fetchStoryboardMultiVideoPrompt(storyboardId: number): Promise<string> {
        const row = await fetchUserStoryboardDetailOnce(storyboardId)
        return readStoryboardDetailPromptField(row, 'videoPrompt')
    }

    function saveEdgeVideoPromptToCache(storyboardId: string | number | null | undefined) {
        if (!storyboardId) return
        ctx.edgeVideoPromptByStoryboardId.set({
            ...ctx.edgeVideoPromptByStoryboardId.get(),
            [String(storyboardId)]: ctx.edgeVideoPrompt.get()
        })
    }

    function restoreEdgeVideoPromptFromCache(storyboardId: string | number | null | undefined) {
        if (!storyboardId) {
            ctx.edgeVideoPrompt.set('')
            return
        }
        ctx.edgeVideoPrompt.set(ctx.edgeVideoPromptByStoryboardId.get()[String(storyboardId)] ?? '')
    }

    function loadStoryboardEdgeVideoPromptForScene() {
        restoreEdgeVideoPromptFromCache(ctx.currentStoryboardId())
    }

    async function loadStoryboardVideoPromptForScene() {
        if (isStoryboardVideoPromptGeneratingForScene()) return
        const id = ctx.currentStoryboardId()
        if (!id) {
            invalidateVideoPromptApply('imageToVideo')
            ctx.resolvedVideoPromptAssets.set([])
            ctx.imageToVideoPrompt.set('')
            return
        }
        const promptApplyTicket = beginVideoPromptApply('imageToVideo', id)
        const persisted = ctx.store().getStoryboardVideoPromptGenTask(id)
        if (
            (persisted?.taskKind === 'video-prompt-gen' || persisted?.taskKind === 'grid-video-prompt-gen') &&
            (await isStoryboardVideoTaskOngoing(persisted.taskId))
        ) {
            return
        }
        try {
            const plain = await fetchStoryboardImageToVideoPrompt(id)
            await applyVideoPromptFromApi(plain, promptApplyTicket)
        } catch {}
    }

    async function loadStoryboardMultiVideoPromptForScene() {
        if (isStoryboardVideoPromptGeneratingForScene()) return
        const id = ctx.currentStoryboardId()
        if (!id) {
            invalidateVideoPromptApply('multiParam')
            ctx.resolvedMultiParamPromptAssets.set([])
            ctx.multiParamPrompt.set('')
            return
        }
        const promptApplyTicket = beginVideoPromptApply('multiParam', id)
        const persisted = ctx.store().getStoryboardVideoPromptGenTask(id)
        if (
            persisted?.taskKind === 'multi-video-prompt-gen' &&
            (await isStoryboardVideoTaskOngoing(persisted.taskId))
        ) {
            return
        }
        try {
            const plain = await fetchStoryboardMultiVideoPrompt(id)
            await applyMultiParamPromptFromApi(plain, promptApplyTicket)
        } catch {}
    }

    function writePromptPlainToActiveEditor(plain: string) {
        const text = String(plain || '')
        if (ctx.leftActiveTab.get() === 'multiParam') {
            handleMultiParamPromptEditorChange(
                renderStoryboardVideoPromptApiTextToEditor(text, {
                    assets: ctx.resolvedMultiParamPromptAssets.get(),
                    paramGroups: multiParamPromptParamGroups(),
                    enableAssetRefs: true,
                    enableMarkdown: true
                })
            )
            return
        }
        if (ctx.leftActiveTab.get() === 'startEndFrame') {
            handleEdgeVideoPromptEditorChange(
                renderStoryboardVideoPromptApiTextToEditor(text, {
                    enableAssetRefs: true,
                    enableMarkdown: false
                })
            )
            return
        }
        handleImageToVideoPromptEditorChange(
            renderStoryboardVideoPromptApiTextToEditor(text, {
                assets: ctx.resolvedVideoPromptAssets.get(),
                paramGroups: videoPromptParamGroups(),
                enableAssetRefs: true,
                enableMarkdown: false
            })
        )
    }

    function basePlainForActiveTab(): string {
        return ctx.leftActiveTab.get() === 'multiParam'
            ? multiParamPromptPlain()
            : ctx.leftActiveTab.get() === 'startEndFrame'
              ? edgeVideoPromptPlain()
              : imageToVideoPromptPlain()
    }

    function applyImportedReferenceAudios(audios: ReferenceMediaItem[]) {
        if (!audios.length) return
        const prev = ctx.referenceAudios.get()
        const merged = mergeReferenceAudioLists(prev, audios)
        ctx.referenceAudios.set(merged)
        const addedAssets = collectNewlyAddedPromptAudioAssets(prev, merged)
        if (!addedAssets.length) return
        if (ctx.getActiveStoryboardPanel()?.insertPromptAssetRefsAtCaret?.(addedAssets)) return
        writePromptPlainToActiveEditor(syncAudioPlaceholdersIntoPrompt(basePlainForActiveTab(), audios))
    }

    async function removeReferenceAudioAt(index: number) {
        const target = ctx.referenceAudios.get()[index]
        if (!target) return
        if (target.audioSource === 'upload' && Number(target.referenceAudioId) > 0) {
            try {
                await userReferenceAudioDelete({id: Number(target.referenceAudioId)})
            } catch (e: unknown) {
                const err = e as {msg?: string; message?: string}
                message.error(
                    err?.msg ||
                        err?.message ||
                        translate('components.steps.edit.storyboard.video.use.video.modal.prompt.87534da6')
                )
                return
            }
        }
        const r = removeAudioFromPromptAndList(basePlainForActiveTab(), ctx.referenceAudios.get(), index)
        ctx.referenceAudios.set(r.audios)
        writePromptPlainToActiveEditor(r.plain)
    }

    function applyImportedReferenceVideos(videos: ReferenceMediaItem[]) {
        if (!videos.length) return
        const previous = ctx.referenceVideos.get()
        const merged = mergeReferenceVideoLists(previous, videos)
        ctx.referenceVideos.set(merged)
        const addedAssets = collectNewlyAddedPromptVideoAssets(previous, merged)
        if (!addedAssets.length) return
        ctx.resolvedMultiParamPromptAssets.set([
            ...ctx.resolvedMultiParamPromptAssets.get().filter((asset) => asset.assetType !== 'video'),
            ...collectNewlyAddedPromptVideoAssets([], merged)
        ])
        if (ctx.getActiveStoryboardPanel()?.insertPromptAssetRefsAtCaret?.(addedAssets)) return
        writePromptPlainToActiveEditor(syncVideoPlaceholdersIntoPrompt(basePlainForActiveTab(), merged))
    }

    function removeReferenceVideoAt(index: number) {
        const result = removeVideoFromPromptAndList(basePlainForActiveTab(), ctx.referenceVideos.get(), index)
        ctx.referenceVideos.set(result.videos)
        ctx.resolvedMultiParamPromptAssets.set([
            ...ctx.resolvedMultiParamPromptAssets.get().filter((asset) => asset.assetType !== 'video'),
            ...collectNewlyAddedPromptVideoAssets([], result.videos)
        ])
        writePromptPlainToActiveEditor(result.plain)
    }

    async function handleSaveVideoPrompt() {
        if (ctx.isSavingVideoPrompt.get() || showGeneratingVideoPromptForScene()) return
        const storyboardId = ctx.currentStoryboardId()
        if (!storyboardId) {
            message.warning(translate('components.steps.edit.storyboard.video.use.video.modal.prompt.99fc82ba'))
            return
        }

        const plain = imageToVideoPromptPlain().trim()
        const validation = validateImageToVideoPromptPlain(plain, ctx.activeVideoPromptMaxLength(plain))
        if (validation.ok === false) {
            message.warning(validation.message)
            return
        }

        ctx.isSavingVideoPrompt.set(true)
        const hideLoading = message.loading(
            translate('components.steps.edit.storyboard.video.use.video.modal.prompt.a6d09e04'),
            0
        )
        try {
            message.success(translate('components.steps.edit.storyboard.video.use.video.modal.prompt.61386419'))
        } finally {
            hideLoading()
            ctx.isSavingVideoPrompt.set(false)
        }
    }

    function copyCameraDesc() {
        if (ctx.cameraMovementDesc.get()) {
            navigator.clipboard.writeText(ctx.cameraMovementDesc.get())
            message.success(translate('components.steps.edit.storyboard.video.use.video.modal.prompt.b975768e'))
        }
    }

    function copyImageToVideoPrompt() {
        const plain = imageToVideoPromptPlain()
        if (plain) {
            navigator.clipboard.writeText(plain)
            message.success(translate('components.steps.edit.storyboard.video.use.video.modal.prompt.b975768e'))
        }
    }

    function copyMultiParamPrompt() {
        const plain = multiParamPromptPlain()
        if (plain) {
            navigator.clipboard.writeText(plain)
            message.success(translate('components.steps.edit.storyboard.video.use.video.modal.prompt.b975768e'))
        }
    }

    function copyEdgeVideoPrompt() {
        const plain = edgeVideoPromptPlain()
        if (plain) {
            navigator.clipboard.writeText(plain)
            message.success(translate('components.steps.edit.storyboard.video.use.video.modal.prompt.b975768e'))
        }
    }

    const api: VideoModalPromptApi = {
        imageToVideoPromptPlain,
        multiParamPromptPlain,
        edgeVideoPromptPlain,
        videoPromptParamGroups,
        multiParamPromptParamGroups,
        ensureDictLoaded,
        cameraMovementOptions,
        shootingTechniqueOptions,
        aspectRatioEnumOptions,
        showGeneratingVideoPromptForScene,
        showGeneratingMultiParamPromptForScene,
        isStoryboardVideoPromptGeneratingForScene,
        applyVideoPromptFromApi,
        applyMultiParamPromptFromApi,
        beginVideoPromptApply,
        invalidateVideoPromptApply,
        handleImageToVideoPromptEditorChange,
        handleMultiParamPromptEditorChange,
        handleEdgeVideoPromptEditorChange,
        loadStoryboardVideoPromptForScene,
        loadStoryboardMultiVideoPromptForScene,
        loadStoryboardEdgeVideoPromptForScene,
        saveEdgeVideoPromptToCache,
        handleSaveVideoPrompt,
        copyImageToVideoPrompt,
        copyMultiParamPrompt,
        copyEdgeVideoPrompt,
        copyCameraDesc,
        writePromptPlainToActiveEditor,
        applyImportedReferenceAudios,
        removeReferenceAudioAt,
        applyImportedReferenceVideos,
        removeReferenceVideoAt,
        applyVideoParamSelectionsFromPlain
    }
    Object.assign(ctx, api)
}
