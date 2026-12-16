'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {message} from 'antd'
import {useCreationStore} from '@/stores/canvas/creation'
import {normalizeCreationMode} from '@/utils/creation-mode-ui-rules'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {
    formatAssetApiPlaceholder,
    mergePromptAssets,
    parseApiImagePlaceholders,
    type PromptAssetItem,
    storyboardPromptPlainToHtml
} from '@/utils/storyboard-prompt-asset-ref'
import {
    importStoryboardReferenceImages,
    storyboardReferenceImageKey,
    type StoryboardReferencePick
} from './storyboard-reference-images'
import type {EditStoryboardImageModalCtx} from './types'

export function useStoryboardReferenceImport(ctx: EditStoryboardImageModalCtx, dialogOpen: boolean) {
    const translate = useTranslation()
    const enabled = useCreationStore((state) => {
        const mode = normalizeCreationMode(state.formData.globalSetting?.creationMode)
        return mode === 'i2v' || mode === 'auto_grid'
    })
    const [importState, setImportState] = useState<{
        storyboardId: number
        status: 'picking' | 'importing'
    } | null>(null)
    const requestRef = useRef<{storyboardId: number; importing: boolean} | null>(null)
    const storyboardId = ctx.currentStoryboardId()
    const allowed = dialogOpen && enabled && ctx.leftActiveTab.value === 'generate'

    useEffect(() => {
        if (!allowed) return
        return () => {
            requestRef.current = null
            setImportState(null)
        }
    }, [allowed, storyboardId])

    const openPicker = () => {
        if (!allowed || !storyboardId || requestRef.current?.importing) return
        requestRef.current = {storyboardId, importing: false}
        setImportState({storyboardId, status: 'picking'})
    }

    const onOpenChange = (open: boolean) => {
        if (open || requestRef.current?.importing) return
        requestRef.current = null
        setImportState(null)
    }

    const onConfirm = async (items: StoryboardReferencePick[]) => {
        const pending = requestRef.current
        if (!pending || pending.importing || !items.length) return
        pending.importing = true
        setImportState({storyboardId: pending.storyboardId, status: 'importing'})
        const current = () =>
            requestRef.current === pending &&
            ctx.props().open &&
            ctx.currentStoryboardId() === pending.storyboardId &&
            ctx.leftActiveTab.get() === 'generate'

        try {
            const scope = await resolveStoryScriptSaveContext(ctx.store(), ctx.route())
            if (!current()) return
            if (!scope)
                throw new Error(
                    translate('components.steps.edit.storyboard.image.use.storyboard.reference.import.35a60db8')
                )
            const before = () => {
                const references = [
                    ...ctx.sceneImages.get(),
                    ...ctx.characterImages.get(),
                    ...ctx.propImages.get(),
                    ...ctx.otherImages.get()
                ]
                return new Set([
                    ...references.map((item) => storyboardReferenceImageKey(item.url || item.thumbnail)),
                    ...ctx.storyboardPromptAssets().map((item) => storyboardReferenceImageKey(item.url))
                ])
            }
            const previouslyAdded = before()
            const picks = items.filter(
                (item) => !previouslyAdded.has(storyboardReferenceImageKey(item.url || item.thumbnail))
            )
            if (!picks.length) {
                message.info(
                    translate('components.steps.edit.storyboard.image.use.storyboard.reference.import.8164aa22')
                )
                return
            }
            const result = await importStoryboardReferenceImages(scope, picks, current)
            if (!current()) return
            const currentUrls = before()
            const newImages = result.images.filter((item) => !currentUrls.has(storyboardReferenceImageKey(item.url)))
            if (newImages.length) {
                const existingAssets = ctx.storyboardPromptAssets()
                const plain = ctx.storyboardPromptPlainText()
                const maxIndex = Math.max(
                    0,
                    ...existingAssets.map((item) => item.imageIndex),
                    ...parseApiImagePlaceholders(plain).map((item) => item.imageIndex)
                )
                const assets: PromptAssetItem[] = newImages.map((item, index) => ({
                    assetId: item.id,
                    assetType: 'other',
                    name: item.promptReferenceName,
                    label: '@' + item.title,
                    imageIndex: maxIndex + index + 1,
                    url: item.url
                }))
                const allAssets = mergePromptAssets(existingAssets, assets)
                ctx.otherImages.set([...ctx.otherImages.get(), ...newImages])
                ctx.resolvedPromptAssets.set(mergePromptAssets(ctx.resolvedPromptAssets.get(), assets))
                const panel = ctx.storyboardGeneratePanelRef.current
                const inInspiration = Boolean(panel?.isParamSettingsOpen())
                if (inInspiration) panel?.applyParamDraftAssets('other', newImages, false)
                if (!panel?.insertPromptAssetRefsAtCaret(assets, !inInspiration)) {
                    const inserts = assets
                        .map((item) => formatAssetApiPlaceholder(item.imageIndex, item.name))
                        .join(' ')
                    ctx.handleStoryboardPromptEditorChange(
                        storyboardPromptPlainToHtml(
                            [plain.trimEnd(), inserts].filter(Boolean).join(' '),
                            allAssets,
                            ctx.storyboardPromptParamGroups(),
                            {enableImageLabeledParams: true}
                        )
                    )
                }
                message.success(
                    translate('components.steps.edit.storyboard.image.use.storyboard.reference.import.e1bce3cd', {
                        p0: newImages.length ?? ''
                    })
                )
            }
            if (result.failures.length) {
                message.error(result.failures.join(translate('components.shared.9b091a81')))
            } else if (!newImages.length)
                message.warning(
                    translate('components.steps.edit.storyboard.image.use.storyboard.reference.import.d222eb6f')
                )
        } catch (cause: unknown) {
            const error = cause as {msg?: string; message?: string}
            if (current())
                message.error(
                    error?.msg ||
                        error?.message ||
                        translate('components.steps.edit.storyboard.image.use.storyboard.reference.import.79e3bb8e')
                )
        } finally {
            if (requestRef.current === pending) {
                requestRef.current = null
                setImportState(null)
            }
        }
    }

    return {
        enabled,
        pickerOpen: allowed && importState?.storyboardId === storyboardId && importState?.status === 'picking',
        busy: allowed && importState?.storyboardId === storyboardId && importState?.status === 'importing',
        openPicker,
        onOpenChange,
        onConfirm
    }
}
