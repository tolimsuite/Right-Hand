'use client'

import {useTranslation} from '@/locales'
import {message} from 'antd'
import {
    buildStoryboardVideoReferenceOverrides,
    collectStoryboardPromptAssets,
    mergePromptAssets,
    patchEmptyResolvedPromptAssets
} from '@/utils/storyboard-prompt-asset-ref'
import {buildStoryboardVideoResolutionField} from '@/utils/storyboard-video-generate-params'
import {
    validateEdgeVideoPromptPlain,
    validateGridVideoPromptPlain,
    validateImageToVideoPromptPlain,
    validateMultiParamVideoPromptPlain
} from '@/utils/storyboard-video-prompt-save'
import {buildGenerateReferenceAudioFields} from '@/utils/storyboard-video-reference-audio-wire'
import {buildGenerateReferenceVideoFields} from '@/utils/storyboard-video-reference-video-wire'
import {parseReferenceVideoCapability, validateReferenceVideoCount} from '@/utils/reference-video-capability'
import type {VideoModalCtx, VideoModalGenerateActionsApi} from './types'

export function useVideoModalGenerateActions(ctx: VideoModalCtx): void {
    const translate = useTranslation()

    async function runStoryboardImageVideoGenerateTaskForScene(opts: {
        sceneIdx: number
        progressSubmit: string
        progressRunning: string
        videoPrompt?: string
        userInputText?: string
    }) {
        const storyboardId = ctx.currentStoryboardId()
        if (!storyboardId) {
            message.warning(
                translate('components.steps.edit.storyboard.video.use.video.modal.generate.actions.0c691b92')
            )
            return
        }

        const images = ctx.collectReferenceImageUrls()
        if (!ctx.validateImageToVideoReferenceImages(images)) return

        const modelName = String(ctx.imageToVideoModel.get() || '').trim()
        if (!modelName) {
            message.warning(
                translate('components.steps.edit.storyboard.video.use.video.modal.generate.actions.2e469a7c')
            )
            return
        }

        const durationSec = Number(ctx.videoDuration.get())
        const body = {
            storyboardIds: [storyboardId],
            ...(images.length ? {images} : {}),
            modelName,
            videoPrompt: opts.videoPrompt?.trim() || undefined,
            baseImageRecordId: ctx.resolveBaseImageRecordId(),
            aspectRatio: ctx.videoAspectRatio.get() || undefined,
            durationSeconds:
                ctx.videoConfigShowDuration() && Number.isFinite(durationSec) && durationSec > 0
                    ? durationSec
                    : undefined,
            ...buildStoryboardVideoResolutionField(ctx.videoQuality.get()),
            count: ctx.videoCount.get(),
            generateAudio: ctx.resolveCurrentGenerateAudio(),
            ...buildGenerateReferenceAudioFields(ctx.referenceAudios.get()),
            userInputText: opts.userInputText
        }

        persistVideoGenerateSettings(modelName)

        await ctx.runStoryboardVideoGenerateForScene(opts.sceneIdx, {
            taskKind: 'i2v',
            submitImageVideoBody: body,
            progressSubmit: opts.progressSubmit,
            progressRunning: opts.progressRunning
        })
    }

    async function runStoryboardMultiVideoGenerateTaskForScene(opts: {
        sceneIdx: number
        progressSubmit: string
        progressRunning: string
        videoPrompt?: string
        userInputText?: string
    }) {
        const storyboardId = ctx.currentStoryboardId()
        if (!storyboardId) {
            message.warning(
                translate('components.steps.edit.storyboard.video.use.video.modal.generate.actions.0c691b92')
            )
            return
        }

        const modelName = String(ctx.multiParamVideoModel.get() || '').trim()
        if (!modelName) {
            message.warning(
                translate('components.steps.edit.storyboard.video.use.video.modal.generate.actions.01e241fa')
            )
            return
        }
        const referenceVideoCheck = validateReferenceVideoCount(
            parseReferenceVideoCapability(ctx.activeVideoRawModel()),
            ctx.referenceVideos.get().length
        )
        if (referenceVideoCheck.ok === false) {
            message.warning(referenceVideoCheck.message)
            return
        }

        const durationSec = Number(ctx.videoDuration.get())
        const promptPlain = opts.videoPrompt?.trim() || ctx.multiParamPromptPlain().trim()
        const localAssets = collectStoryboardPromptAssets(
            ctx.sceneImages.get(),
            ctx.characterImages.get(),
            ctx.propImages.get(),
            ctx.otherImages.get()
        )
        const mergedAssets = mergePromptAssets(
            patchEmptyResolvedPromptAssets(ctx.resolvedMultiParamPromptAssets.get(), localAssets),
            localAssets
        )
        const referenceOverrides = buildStoryboardVideoReferenceOverrides(promptPlain, mergedAssets)
        const body = {
            storyboardIds: [storyboardId],
            modelName,
            videoPrompt: promptPlain || undefined,
            ...(Object.keys(referenceOverrides).length ? {referenceOverrides} : {}),
            aspectRatio: ctx.videoAspectRatio.get() || undefined,
            durationSeconds:
                ctx.videoConfigShowDuration() && Number.isFinite(durationSec) && durationSec > 0
                    ? durationSec
                    : undefined,
            ...buildStoryboardVideoResolutionField(ctx.videoQuality.get()),
            count: ctx.videoCount.get(),
            generateAudio: ctx.resolveCurrentGenerateAudio(),
            ...buildGenerateReferenceAudioFields(ctx.referenceAudios.get()),
            ...buildGenerateReferenceVideoFields(ctx.referenceVideos.get()),
            userInputText: opts.userInputText
        }

        persistVideoGenerateSettings(modelName)

        await ctx.runStoryboardVideoGenerateForScene(opts.sceneIdx, {
            taskKind: 'multi',
            submitMultiBody: body,
            progressSubmit: opts.progressSubmit,
            progressRunning: opts.progressRunning
        })
    }

    async function runStoryboardGridVideoGenerateTaskForScene(opts: {
        sceneIdx: number
        progressSubmit: string
        progressRunning: string
        videoPrompt?: string
        userInputText?: string
    }) {
        const storyboardId = ctx.currentStoryboardId()
        if (!storyboardId) {
            message.warning(
                translate('components.steps.edit.storyboard.video.use.video.modal.generate.actions.0c691b92')
            )
            return
        }

        const modelName = String(ctx.gridVideoModel.get() || '').trim()
        if (!modelName) {
            message.warning(
                translate('components.steps.edit.storyboard.video.use.video.modal.generate.actions.3d77d9fe')
            )
            return
        }

        const durationSec = Number(ctx.videoDuration.get())
        const body = {
            storyboardIds: [storyboardId],
            modelName,
            videoPrompt: opts.videoPrompt?.trim() || undefined,
            aspectRatio: ctx.videoAspectRatio.get() || undefined,
            durationSeconds:
                ctx.videoConfigShowDuration() && Number.isFinite(durationSec) && durationSec > 0
                    ? durationSec
                    : undefined,
            ...buildStoryboardVideoResolutionField(ctx.videoQuality.get()),
            count: ctx.videoCount.get(),
            generateAudio: ctx.resolveCurrentGenerateAudio(),
            ...buildGenerateReferenceAudioFields(ctx.referenceAudios.get()),
            userInputText: opts.userInputText
        }

        persistVideoGenerateSettings(modelName)

        await ctx.runStoryboardVideoGenerateForScene(opts.sceneIdx, {
            taskKind: 'grid',
            submitGridBody: body,
            progressSubmit: opts.progressSubmit,
            progressRunning: opts.progressRunning
        })
    }

    async function runStoryboardEdgeVideoGenerateTaskForScene(opts: {
        sceneIdx: number
        progressSubmit: string
        progressRunning: string
        videoPrompt?: string
        userInputText?: string
    }) {
        const storyboardId = ctx.currentStoryboardId()
        if (!storyboardId) {
            message.warning(
                translate('components.steps.edit.storyboard.video.use.video.modal.generate.actions.0c691b92')
            )
            return
        }

        if (!ctx.validateEdgeFrameImages()) return

        const modelName = String(ctx.edgeVideoModel.get() || '').trim()
        const durationSec = Number(ctx.videoDuration.get())
        const promptPlain = opts.videoPrompt?.trim() || ctx.edgeVideoPromptPlain().trim()
        const firstFields = ctx.buildEdgeFrameApiFields(ctx.firstFrameImage.get(), 'first')
        const lastFields = ctx.buildEdgeFrameApiFields(ctx.lastFrameImage.get(), 'last')
        const audioFields = buildGenerateReferenceAudioFields(ctx.referenceAudios.get())
        const item = {
            storyboardId,
            ...firstFields,
            ...lastFields,
            ...(audioFields.referenceAudioIds ? {referenceAudioIds: audioFields.referenceAudioIds} : {})
        }
        const count = Math.min(4, Math.max(1, Number(ctx.videoCount.get()) || 1))
        const body = {
            storyboardIds: [storyboardId],
            items: [item],
            ...(modelName ? {modelName} : {}),
            ...(promptPlain ? {videoPrompt: promptPlain} : {}),
            aspectRatio: ctx.videoAspectRatio.get() || undefined,
            durationSeconds:
                ctx.videoConfigShowDuration() && Number.isFinite(durationSec) && durationSec > 0
                    ? durationSec
                    : undefined,
            ...buildStoryboardVideoResolutionField(ctx.videoQuality.get()),
            count,
            generateAudio: ctx.resolveCurrentGenerateAudio(),
            ...(opts.userInputText?.trim() ? {userInputText: opts.userInputText.trim().slice(0, 500)} : {})
        }

        if (modelName) persistVideoGenerateSettings(modelName)

        await ctx.runStoryboardVideoGenerateForScene(opts.sceneIdx, {
            taskKind: 'edge',
            submitEdgeBody: body,
            progressSubmit: opts.progressSubmit,
            progressRunning: opts.progressRunning
        })
    }

    function persistVideoGenerateSettings(modelName: string) {
        const ar = ctx.videoAspectRatio.get()
        const savedAspect = ar === '16:9' || ar === '9:16' || ar === '4:3' || ar === '1:1' ? ar : undefined
        const savedResolution = String(ctx.videoQuality.get() || '')
            .trim()
            .toLowerCase()
        const durationSec = Number(ctx.videoDuration.get())
        ctx.store().setStoryboardVideoGenerateSettings({
            videoModel: modelName,
            ...(savedAspect ? {aspectRatio: savedAspect} : {}),
            ...(savedResolution ? {resolution: savedResolution} : {}),
            ...(ctx.videoConfigShowDuration() && Number.isFinite(durationSec) && durationSec > 0
                ? {durationSeconds: durationSec}
                : {durationSeconds: null}),
            ...(ctx.videoConfigShowAudio()
                ? {soundEffects: ctx.videoAudio.get() === 'with_audio' ? 'with-sound' : 'none'}
                : {})
        })
    }

    async function handleImageToVideoStartGenerate() {
        if (ctx.showImageToVideoGenerateLoadingGet()) return
        const promptPlain = ctx.imageToVideoPromptPlain().trim()
        if (!promptPlain) {
            message.warning(
                translate('components.steps.edit.storyboard.video.use.video.modal.generate.actions.6a7f9df5')
            )
            return
        }
        const validation = validateImageToVideoPromptPlain(promptPlain, ctx.activeVideoPromptMaxLength(promptPlain))
        if (validation.ok === false) {
            message.warning(validation.message)
            return
        }
        const supplementary = ctx.cameraMovementDesc.get().trim().slice(0, 500)
        await runStoryboardImageVideoGenerateTaskForScene({
            sceneIdx: ctx.currentSceneIndex.get(),
            progressSubmit: translate(
                'components.steps.edit.storyboard.video.use.video.modal.generate.actions.6436b979'
            ),
            progressRunning: translate(
                'components.steps.edit.storyboard.video.use.video.modal.generate.actions.a05f89f0'
            ),
            videoPrompt: promptPlain,
            userInputText: supplementary || undefined
        })
    }

    async function handleGridVideoStartGenerate() {
        if (ctx.showGridVideoGenerateLoadingGet()) return
        const promptPlain = ctx.imageToVideoPromptPlain().trim()
        if (!promptPlain) {
            message.warning(
                translate('components.steps.edit.storyboard.video.use.video.modal.generate.actions.6a7f9df5')
            )
            return
        }
        const validation = validateGridVideoPromptPlain(promptPlain, ctx.activeVideoPromptMaxLength(promptPlain))
        if (validation.ok === false) {
            message.warning(validation.message)
            return
        }
        const supplementary = ctx.cameraMovementDesc.get().trim().slice(0, 500)
        await runStoryboardGridVideoGenerateTaskForScene({
            sceneIdx: ctx.currentSceneIndex.get(),
            progressSubmit: translate(
                'components.steps.edit.storyboard.video.use.video.modal.generate.actions.63990cc9'
            ),
            progressRunning: translate(
                'components.steps.edit.storyboard.video.use.video.modal.generate.actions.4bbc66a9'
            ),
            videoPrompt: promptPlain,
            userInputText: supplementary || undefined
        })
    }

    async function handleMultiParamStartGenerate() {
        if (ctx.showMultiParamGenerateLoadingGet()) return
        const promptPlain = ctx.multiParamPromptPlain().trim()
        if (!promptPlain) {
            message.warning(
                translate('components.steps.edit.storyboard.video.use.video.modal.generate.actions.51a3bf01')
            )
            return
        }
        const validation = validateMultiParamVideoPromptPlain(promptPlain, ctx.activeVideoPromptMaxLength(promptPlain))
        if (validation.ok === false) {
            message.warning(validation.message)
            return
        }
        if (!ctx.currentStoryboardId()) {
            message.warning(
                translate('components.steps.edit.storyboard.video.use.video.modal.generate.actions.0c691b92')
            )
            return
        }
        const supplementary = ctx.multiParamShootingTechnique.get()?.value?.trim().slice(0, 500)
        await runStoryboardMultiVideoGenerateTaskForScene({
            sceneIdx: ctx.currentSceneIndex.get(),
            progressSubmit: translate(
                'components.steps.edit.storyboard.video.use.video.modal.generate.actions.f1dee15c'
            ),
            progressRunning: translate(
                'components.steps.edit.storyboard.video.use.video.modal.generate.actions.cf16cea5'
            ),
            videoPrompt: promptPlain,
            userInputText: supplementary || undefined
        })
    }

    async function handleEdgeVideoStartGenerate() {
        if (ctx.showEdgeVideoGenerateLoadingGet()) return
        const promptPlain = ctx.edgeVideoPromptPlain().trim()
        if (promptPlain) {
            const validation = validateEdgeVideoPromptPlain(promptPlain, ctx.activeVideoPromptMaxLength(promptPlain))
            if (validation.ok === false) {
                message.warning(validation.message)
                return
            }
        }
        if (!ctx.currentStoryboardId()) {
            message.warning(
                translate('components.steps.edit.storyboard.video.use.video.modal.generate.actions.0c691b92')
            )
            return
        }
        await runStoryboardEdgeVideoGenerateTaskForScene({
            sceneIdx: ctx.currentSceneIndex.get(),
            progressSubmit: translate(
                'components.steps.edit.storyboard.video.use.video.modal.generate.actions.14d53f58'
            ),
            progressRunning: translate(
                'components.steps.edit.storyboard.video.use.video.modal.generate.actions.cba5174a'
            ),
            videoPrompt: promptPlain || undefined
        })
    }

    const api: VideoModalGenerateActionsApi = {
        handleImageToVideoStartGenerate,
        handleGridVideoStartGenerate,
        handleMultiParamStartGenerate,
        handleEdgeVideoStartGenerate,
        persistVideoGenerateSettings
    }
    Object.assign(ctx, api)
}
