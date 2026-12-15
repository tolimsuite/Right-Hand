'use client'

import {useTranslation} from '@/locales'
import {message} from 'antd'
import {useMemo, useRef} from 'react'
import {type AsyncPromptApplyTicket, createAsyncPromptApplyGuard} from '@/utils/async-prompt-apply-guard'
import {matchesModalTaskOverlayKey} from '@/hooks/use-modal-task-scope'
import {PROMPT_TYPE, usePromptDictionary} from '@/hooks/use-prompt-dictionary'
import {resolveStoryboardGenConfigLlmFields, STORYBOARD_GEN_CONFIG_SCENE_CODES} from '@/utils/project-gen-config'
import {fetchUserStoryboardDetailOnce} from '@/utils/storyboard-detail-once'
import {placeStoryboardScriptImageBindings, storyboardBindingsToPromptAssets} from '@/utils/storyboard-image-bindings'
import {
    collectStoryboardPromptAssets,
    mergePromptAssets,
    storyboardPromptHtmlToPlain,
    storyboardPromptPlainToHtml
} from '@/utils/storyboard-prompt-asset-ref'
import {
    fetchStoryboardPromptPlainWithRetry,
    resolveStoryboardImageAssetsFromPlain,
    resolveStoryboardPromptAgentCode,
    resolveStoryboardPromptModelCode
} from '@/utils/storyboard-prompt-generate-flow'
import {
    buildStoryboardPromptParamGroups,
    extractImagePromptParamSelectionsFromPlain
} from '@/utils/storyboard-prompt-param-ref'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {replaceLegacyPromptImageTokens} from '@/utils/steps/legacy-zh'
import type {EditStoryboardImageModalCtx} from './types'
import {nextTick} from './use-mirrored'

export function useStoryboardModalPromptCore(ctx: EditStoryboardImageModalCtx) {
    const translate = useTranslation()
    const promptApplyGuardRef = useRef(createAsyncPromptApplyGuard())
    const promptScopeKey = (storyboardId = ctx.currentStoryboardId()) =>
        `storyboard-image:${String(storyboardId ?? '')}`
    const beginStoryboardPromptApply = (storyboardId: number) =>
        promptApplyGuardRef.current.begin(promptScopeKey(storyboardId))
    const canApplyStoryboardPrompt = (ticket: AsyncPromptApplyTicket) =>
        promptApplyGuardRef.current.isCurrent(ticket, promptScopeKey())
    const handleStoryboardPromptEditorChange = (value: string) => {
        promptApplyGuardRef.current.markEdited()
        ctx.storyboardPrompt.set(value)
    }
    const {
        ensureLoaded: ensurePromptDictLoaded,
        compositionOptions,
        shotSizeOptions,
        cameraAngleOptions,
        focalLengthOptions,
        colorToneOptions,
        lightingOptions,
        techniqueOptions
    } = usePromptDictionary()

    const storyboardPromptParamGroupsMemo = useMemo(
        () =>
            buildStoryboardPromptParamGroups({
                composition: compositionOptions,
                shotSize: shotSizeOptions,
                cameraAngle: cameraAngleOptions,
                focalLength: focalLengthOptions,
                colorTone: colorToneOptions,
                lighting: lightingOptions,
                technique: techniqueOptions
            }),
        [
            compositionOptions,
            shotSizeOptions,
            cameraAngleOptions,
            focalLengthOptions,
            colorToneOptions,
            lightingOptions,
            techniqueOptions
        ]
    )
    const storyboardPromptParamGroupsRef = useRef(storyboardPromptParamGroupsMemo)
    storyboardPromptParamGroupsRef.current = storyboardPromptParamGroupsMemo
    const storyboardPromptParamGroups = () => storyboardPromptParamGroupsRef.current

    const storyboardPromptAssets = () => {
        const resolvedImageAssets = ctx.resolvedPromptAssets
            .get()
            .filter((asset) => asset.assetType !== 'audio')
        const startIndex =
            resolvedImageAssets.length > 0
                ? Math.max(...resolvedImageAssets.map((asset) => asset.imageIndex)) + 1
                : 1
        const local = collectStoryboardPromptAssets(
            ctx.sceneImages.get(),
            ctx.characterImages.get(),
            ctx.propImages.get(),
            ctx.otherImages.get(),
            startIndex
        )
        return ctx.resolvedPromptAssets.get().length
            ? mergePromptAssets(ctx.resolvedPromptAssets.get(), local)
            : local
    }

    const storyboardPromptPlainText = () => storyboardPromptHtmlToPlain(ctx.storyboardPrompt.get())

    const showGeneratingPromptForScene = () => {
        const sid = ctx.currentStoryboardId()
        if (sid != null && ctx.activePromptFollowStoryboardIds.has(sid)) return true
        return matchesModalTaskOverlayKey(
            ctx.promptGenerateTargetKey.get(),
            ctx.overlayKeyParts(ctx.currentSceneIndex.get(), -1, 'prompt-gen')
        )
    }

    function applyParamSelectionsFromPlain(plain: string) {
        const selections = extractImagePromptParamSelectionsFromPlain(
            plain,
            storyboardPromptParamGroups()
        )
        ctx.selectedComposition.set(selections[PROMPT_TYPE.composition] ?? null)
        ctx.selectedShotSize.set(selections[PROMPT_TYPE.shot_size] ?? null)
        ctx.selectedCameraAngle.set(selections[PROMPT_TYPE.camera_angle] ?? null)
        ctx.selectedFocalLength.set(selections[PROMPT_TYPE.focal_length] ?? null)
        ctx.selectedColorTone.set(selections[PROMPT_TYPE.color_tone] ?? null)
        ctx.selectedLighting.set(selections[PROMPT_TYPE.lighting] ?? null)
        ctx.selectedTechnique.set(selections[PROMPT_TYPE.exposure_blur] ?? null)
    }

    async function applyStoryboardPromptFromApi(
        plain: string,
        ticket = beginStoryboardPromptApply(Number(ctx.currentStoryboardId()))
    ): Promise<boolean> {
        if (!canApplyStoryboardPrompt(ticket)) return false
        let text = String(plain || '').trim()
        if (!text) {
            if (!canApplyStoryboardPrompt(ticket)) return false
            ctx.resolvedPromptAssets.set([])
            ctx.storyboardPrompt.set('')
            return true
        }

        await ensurePromptDictLoaded()
        if (!canApplyStoryboardPrompt(ticket)) return false
        const saveCtx = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
        if (!canApplyStoryboardPrompt(ticket)) return false
        const detail = await fetchUserStoryboardDetailOnce(Number(ctx.currentStoryboardId()))
        const explicit = detail.imagePromptReferences == null
            ? placeStoryboardScriptImageBindings(text, detail.scriptImageReferences ?? [])
            : {prompt: text, bindings: detail.imagePromptReferences}
        text = explicit.prompt
        const boundIndices = new Set(explicit.bindings.map((ref) => ref.index))
        const legacyPrompt = replaceLegacyPromptImageTokens(text, (token, index) =>
            boundIndices.has(Number(index)) ? '' : token
        )
        const imageResolve = await resolveStoryboardImageAssetsFromPlain(legacyPrompt, saveCtx)
        if (!canApplyStoryboardPrompt(ticket)) return false

        ctx.storyboardPromptProgrammaticSyncDepth.set(
            ctx.storyboardPromptProgrammaticSyncDepth.get() + 1
        )
        try {
            ctx.resolvedPromptAssets.set([
                ...storyboardBindingsToPromptAssets(explicit.bindings),
                ...imageResolve.resolvedAssets
            ])
            if (imageResolve.unresolvedNames.length) {
                message.warning(translate('components.steps.edit.storyboard.image.use.storyboard.modal.prompt.core.a734fe9e', {
                    p0: imageResolve.unresolvedNames.join(translate('components.shared.bac0ba03'))
                }))
            }

            applyParamSelectionsFromPlain(text)
            ctx.storyboardPrompt.set(
                storyboardPromptPlainToHtml(text, storyboardPromptAssets(), storyboardPromptParamGroups(), {
                    enableImageLabeledParams: true
                })
            )
            await nextTick()
            return true
        } finally {
            ctx.storyboardPromptProgrammaticSyncDepth.set(
                ctx.storyboardPromptProgrammaticSyncDepth.get() - 1
            )
        }
    }

    function storyboardBizErr(e: unknown): string {
        const x = e as { msg?: string; message?: string }
        return x?.msg || x?.message || translate('components.steps.edit.storyboard.image.use.storyboard.modal.prompt.core.239244d4')
    }

    async function fetchStoryboardImagePrompt(storyboardId: number): Promise<string> {
        const row = await fetchUserStoryboardDetailOnce(storyboardId)
        return String(row?.imagePrompt ?? '').trim()
    }

    async function fetchStoryboardImagePromptAfterGenerate(storyboardId: number): Promise<string> {
        return fetchStoryboardPromptPlainWithRetry(storyboardId, 'imagePrompt')
    }

    async function resolveImagePromptSubmitFields() {
        const saveCtx = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
        const manualAgent = resolveStoryboardPromptAgentCode(
            ctx.store().storyboardStylistGenerateSettings
        )
        const manualModel = resolveStoryboardPromptModelCode(
            ctx.store().storyboardStylistGenerateSettings
        )
        const manualPick = Boolean(manualAgent || manualModel)
        return resolveStoryboardGenConfigLlmFields(
            saveCtx?.projectId ?? null,
            STORYBOARD_GEN_CONFIG_SCENE_CODES.stylist,
            manualPick,
            manualAgent,
            manualModel
        )
    }

    async function loadCurrentStoryboardPrompt() {
        const id = ctx.currentStoryboardId()
        if (!id) {
            promptApplyGuardRef.current.invalidate()
            ctx.resolvedPromptAssets.set([])
            ctx.storyboardPrompt.set('')
            return
        }
        const ticket = beginStoryboardPromptApply(id)
        try {
            const plain = await fetchStoryboardImagePrompt(id)
            await applyStoryboardPromptFromApi(plain, ticket)
        } catch {
        }
    }

    return {
        applyParamSelectionsFromPlain,
        applyStoryboardPromptFromApi,
        beginStoryboardPromptApply,
        handleStoryboardPromptEditorChange,
        ensurePromptDictLoaded,
        fetchStoryboardImagePrompt,
        fetchStoryboardImagePromptAfterGenerate,
        loadCurrentStoryboardPrompt,
        resolveImagePromptSubmitFields,
        showGeneratingPromptForScene,
        storyboardBizErr,
        storyboardPromptAssets,
        storyboardPromptParamGroups,
        storyboardPromptParamGroupsMemo,
        storyboardPromptPlainText,
    }
}
