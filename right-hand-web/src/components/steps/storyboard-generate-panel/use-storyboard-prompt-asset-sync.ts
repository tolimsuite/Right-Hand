'use client'

import {type RefObject, useMemo, useRef} from 'react'
import type {RichTextEditorHandle} from '@/components/share/editor/rich-text-editor'
import {PROMPT_TYPE} from '@/hooks/use-prompt-dictionary'
import {type PromptAssetItem, storyboardPromptHtmlToPlain} from '@/utils/storyboard-prompt-asset-ref'
import {
    collectLocalStripImageAssets,
    diffPromptAssetsByIdentity,
    extractPromptAssetRefIdentityKeysFromHtml,
    extractPromptAudioRefIdentityKeysFromHtml,
    extractPromptVideoRefIdentityKeysFromHtml,
    findAudioIndexesLostFromPrompt,
    findStripIndexesLostFromPrompt,
    findVideoIndexesLostFromPrompt,
    promptAssetItemKey
} from '@/utils/storyboard-prompt-asset-strip-sync'
import type {PromptParamType} from '@/utils/storyboard-prompt-param-ref'
import {hasLegacyPromptImageAssetPlaceholder} from '@/utils/steps/legacy-zh'
import type {PanelSelection, ResolvedStoryboardGeneratePanelProps} from './types'

interface StoryboardPromptAssetSyncOptions {
    props: ResolvedStoryboardGeneratePanelProps
    propsRef: RefObject<ResolvedStoryboardGeneratePanelProps>
    promptEditorExpandedRef: RefObject<RichTextEditorHandle | null>
    promptEditorCollapsedRef: RefObject<RichTextEditorHandle | null>
    storyboardPromptAssetsRef: RefObject<PromptAssetItem[]>
    paramSettingsOpenRef: RefObject<boolean>
}

export function useStoryboardPromptAssetSync(
    options: StoryboardPromptAssetSyncOptions
) {
    const {
        props,
        propsRef,
        promptEditorExpandedRef,
        promptEditorCollapsedRef,
        storyboardPromptAssetsRef,
        paramSettingsOpenRef
    } = options

    function paramSelectionBindings(): Array<{
        paramType: PromptParamType
        get: () => PanelSelection | undefined
        emit: (v: PanelSelection) => void
    }> {
        const p = propsRef.current!
        if (p.mode === 'storyboard') {
            return [
                {
                    paramType: PROMPT_TYPE.composition as PromptParamType,
                    get: () => propsRef.current!.selectedComposition,
                    emit: (v) => propsRef.current!.onSelectedCompositionChange?.(v)
                },
                {
                    paramType: PROMPT_TYPE.shot_size as PromptParamType,
                    get: () => propsRef.current!.selectedShotSize,
                    emit: (v) => propsRef.current!.onSelectedShotSizeChange?.(v)
                },
                {
                    paramType: PROMPT_TYPE.camera_angle as PromptParamType,
                    get: () => propsRef.current!.selectedCameraAngle,
                    emit: (v) => propsRef.current!.onSelectedCameraAngleChange?.(v)
                },
                {
                    paramType: PROMPT_TYPE.focal_length as PromptParamType,
                    get: () => propsRef.current!.selectedFocalLength,
                    emit: (v) => propsRef.current!.onSelectedFocalLengthChange?.(v)
                },
                {
                    paramType: PROMPT_TYPE.color_tone as PromptParamType,
                    get: () => propsRef.current!.selectedColorTone,
                    emit: (v) => propsRef.current!.onSelectedColorToneChange?.(v)
                },
                {
                    paramType: PROMPT_TYPE.lighting as PromptParamType,
                    get: () => propsRef.current!.selectedLighting,
                    emit: (v) => propsRef.current!.onSelectedLightingChange?.(v)
                },
                {
                    paramType: PROMPT_TYPE.exposure_blur as PromptParamType,
                    get: () => propsRef.current!.selectedTechnique,
                    emit: (v) => propsRef.current!.onSelectedTechniqueChange?.(v)
                }
            ]
        }
        if (p.mode === 'storyboardVideo') {
            return [
                {
                    paramType: PROMPT_TYPE.camera_movement as PromptParamType,
                    get: () => propsRef.current!.selectedCameraMovement,
                    emit: (v) => propsRef.current!.onSelectedCameraMovementChange?.(v)
                },
                {
                    paramType: PROMPT_TYPE.shooting_technique as PromptParamType,
                    get: () => propsRef.current!.selectedShootingTechnique,
                    emit: (v) => propsRef.current!.onSelectedShootingTechniqueChange?.(v)
                }
            ]
        }
        if (p.mode === 'imageToVideo') {
            return [
                {
                    paramType: PROMPT_TYPE.shooting_technique as PromptParamType,
                    get: () =>
                        propsRef.current!.imageToVideoSelectedShootingTechnique ??
                        propsRef.current!.selectedShootingTechnique ??
                        null,
                    emit: (v) => propsRef.current!.onSelectedShootingTechniqueChange?.(v)
                },
                {
                    paramType: PROMPT_TYPE.camera_movement as PromptParamType,
                    get: () => propsRef.current!.imageToVideoSelectedCameraMovement ?? null,
                    emit: () => {
                    }
                }
            ]
        }
        return []
    }

    function enablePromptAssetRefsOf(p: ResolvedStoryboardGeneratePanelProps): boolean {
        return (
            p.mode === 'storyboard' ||
            p.mode === 'imageToVideo' ||
            p.mode === 'storyboardVideo' ||
            p.mode === 'edgeVideo'
        )
    }

    function getActivePromptEditor(): RichTextEditorHandle | null {
        const p = propsRef.current!
        if (p.useParamSettingsModal) {
            return promptEditorCollapsedRef.current
        }
        return p.isSettingExpanded ? promptEditorExpandedRef.current : promptEditorCollapsedRef.current
    }

    function getMainPromptEditor() {
        return promptEditorCollapsedRef.current
    }

    const prevLocalStripImageAssetsRef = useRef<PromptAssetItem[]>([])
    const prevPromptAssetRefIdentityKeysRef = useRef<Set<string>>(new Set())
    const prevPromptAudioRefIdentityKeysRef = useRef<Set<string>>(new Set())
    const prevPromptVideoRefIdentityKeysRef = useRef<Set<string>>(new Set())
    const promptStripSyncGuardRef = useRef(false)
    const stripAssetSyncSeededRef = useRef(false)

    function snapshotLocalStripImageAssets(): PromptAssetItem[] {
        const p = propsRef.current!
        return collectLocalStripImageAssets(p.sceneImages, p.characterImages, p.propImages, p.otherImages)
    }

    function resolveCanonicalPromptAsset(local: PromptAssetItem): PromptAssetItem {
        const key = promptAssetItemKey(local)
        if (!key) return local
        return (
            storyboardPromptAssetsRef.current.find(
                (a) => promptAssetItemKey(a) === key && a.assetType !== 'audio'
            ) || local
        )
    }

    function removePromptAssetRefsByAssets(assets: PromptAssetItem[]) {
        const editor = getActivePromptEditor()
        if (!editor || !assets.length) return
        editor.applyPromptAssetRefChanges({
            remove: assets.map((asset) => ({
                assetId: asset.assetId,
                assetType: asset.assetType,
                name: asset.name
            }))
        })
    }

    function insertPromptAssetRefsByAssets(assets: PromptAssetItem[]) {
        const editor = getActivePromptEditor()
        if (!editor || !assets.length) return
        editor.applyPromptAssetRefChanges({
            upsert: assets.map(resolveCanonicalPromptAsset)
        })
    }

    function refreshPromptAssetRefKeySnapshot(html?: string) {
        const raw = html ?? getActivePromptEditor()?.getHtml?.() ?? propsRef.current!.prompt ?? ''
        prevPromptAssetRefIdentityKeysRef.current = extractPromptAssetRefIdentityKeysFromHtml(raw || '')
        prevPromptAudioRefIdentityKeysRef.current = extractPromptAudioRefIdentityKeysFromHtml(raw || '')
        prevPromptVideoRefIdentityKeysRef.current = extractPromptVideoRefIdentityKeysFromHtml(raw || '')
    }

    function syncStoryboardPromptAssetRefsInEditor() {
        if (!enablePromptAssetRefsOf(propsRef.current!)) return
        const nextLocal = snapshotLocalStripImageAssets()
        if (
            propsRef.current!.suppressPromptReactiveSync ||
            promptStripSyncGuardRef.current ||
            paramSettingsOpenRef.current
        ) {
            prevLocalStripImageAssetsRef.current = nextLocal
            return
        }
        if (!getActivePromptEditor()) return
        if (propsRef.current!.mode !== 'imageToVideo') {
            prevLocalStripImageAssetsRef.current = nextLocal
            stripAssetSyncSeededRef.current = true
            return
        }
        if (!stripAssetSyncSeededRef.current) {
            prevLocalStripImageAssetsRef.current = nextLocal
            stripAssetSyncSeededRef.current = true
            return
        }
        const {added, removed} = diffPromptAssetsByIdentity(
            prevLocalStripImageAssetsRef.current,
            nextLocal
        )
        prevLocalStripImageAssetsRef.current = nextLocal
        if (!added.length && !removed.length) return
        promptStripSyncGuardRef.current = true
        try {
            getActivePromptEditor()?.applyPromptAssetRefChanges({
                remove: removed.map((asset) => ({
                    assetId: asset.assetId,
                    assetType: asset.assetType,
                    name: asset.name
                })),
                upsert: added.map(resolveCanonicalPromptAsset)
            })
        } finally {
            promptStripSyncGuardRef.current = false
            refreshPromptAssetRefKeySnapshot()
        }
    }

    function syncStripImagesFromPromptRefDiff(html: string) {
        const p = propsRef.current!
        if (p.mode !== 'imageToVideo' && p.mode !== 'storyboard') return
        if (!enablePromptAssetRefsOf(p) || paramSettingsOpenRef.current) return
        const nextKeys = extractPromptAssetRefIdentityKeysFromHtml(html || '')
        if (p.suppressPromptReactiveSync || promptStripSyncGuardRef.current) {
            prevPromptAssetRefIdentityKeysRef.current = nextKeys
            return
        }

        const stripImages = [
            ...p.sceneImages,
            ...p.characterImages,
            ...p.propImages,
            ...p.otherImages
        ].filter((img) => img?.url || img?.thumbnail)
        const indexes = findStripIndexesLostFromPrompt({
            images: stripImages,
            prevKeys: prevPromptAssetRefIdentityKeysRef.current,
            nextKeys,
            promptIsEmpty: !storyboardPromptHtmlToPlain(html || '').trim()
        })
        prevPromptAssetRefIdentityKeysRef.current = nextKeys
        if (!indexes.length) return

        promptStripSyncGuardRef.current = true
        try {
            for (const idx of indexes) {
                p.onRemoveMultiParamAssetReference?.(idx)
            }
        } finally {
            promptStripSyncGuardRef.current = false
            prevLocalStripImageAssetsRef.current = snapshotLocalStripImageAssets()
        }
    }

    function syncStripAudiosFromPromptRefDiff(html: string) {
        const p = propsRef.current!
        if (!enablePromptAssetRefsOf(p) || paramSettingsOpenRef.current) return
        const nextKeys = extractPromptAudioRefIdentityKeysFromHtml(html || '')
        if (p.suppressPromptReactiveSync || promptStripSyncGuardRef.current) {
            prevPromptAudioRefIdentityKeysRef.current = nextKeys
            return
        }

        const indexes = findAudioIndexesLostFromPrompt({
            audios: p.referenceAudios ?? [],
            prevKeys: prevPromptAudioRefIdentityKeysRef.current,
            nextKeys,
            promptIsEmpty: !storyboardPromptHtmlToPlain(html || '').trim()
        })
        prevPromptAudioRefIdentityKeysRef.current = nextKeys
        if (!indexes.length || !p.onRemoveReferenceAudio) return

        promptStripSyncGuardRef.current = true
        void (async () => {
            try {
                for (const index of indexes) {
                    await p.onRemoveReferenceAudio?.(index)
                }
            } finally {
                promptStripSyncGuardRef.current = false
                refreshPromptAssetRefKeySnapshot()
            }
        })()
    }

    function syncStripVideosFromPromptRefDiff(html: string) {
        const p = propsRef.current!
        if (p.mode !== 'imageToVideo' || !enablePromptAssetRefsOf(p) || paramSettingsOpenRef.current) return
        const nextKeys = extractPromptVideoRefIdentityKeysFromHtml(html || '')
        if (p.suppressPromptReactiveSync || promptStripSyncGuardRef.current) {
            prevPromptVideoRefIdentityKeysRef.current = nextKeys
            return
        }
        const indexes = findVideoIndexesLostFromPrompt({
            videos: p.referenceVideos ?? [],
            prevKeys: prevPromptVideoRefIdentityKeysRef.current,
            nextKeys
        })
        prevPromptVideoRefIdentityKeysRef.current = nextKeys
        if (!indexes.length || !p.onRemoveReferenceVideo) return
        promptStripSyncGuardRef.current = true
        try {
            for (const index of indexes) p.onRemoveReferenceVideo(index)
        } finally {
            promptStripSyncGuardRef.current = false
            refreshPromptAssetRefKeySnapshot()
        }
    }

    function plainHasPromptImageAssetPlaceholder(plain: string): boolean {
        return hasLegacyPromptImageAssetPlaceholder(plain)
    }

    const storyboardVideoReferenceList = useMemo(() => {
        const fromList = (props.referenceImages ?? []).filter((img) => img?.url || img?.thumbnail)
        if (fromList.length) return fromList
        const single = props.referenceImage
        if (single?.url || single?.thumbnail) return [single]
        return []
    }, [props.referenceImages, props.referenceImage])
    const storyboardVideoReferenceListRef = useRef(storyboardVideoReferenceList)
    storyboardVideoReferenceListRef.current = storyboardVideoReferenceList

    return {
        paramSelectionBindings,
        getActivePromptEditor,
        getMainPromptEditor,
        prevLocalStripImageAssetsRef,
        prevPromptAssetRefIdentityKeysRef,
        prevPromptAudioRefIdentityKeysRef,
        prevPromptVideoRefIdentityKeysRef,
        promptStripSyncGuardRef,
        stripAssetSyncSeededRef,
        snapshotLocalStripImageAssets,
        resolveCanonicalPromptAsset,
        removePromptAssetRefsByAssets,
        insertPromptAssetRefsByAssets,
        refreshPromptAssetRefKeySnapshot,
        syncStoryboardPromptAssetRefsInEditor,
        syncStripImagesFromPromptRefDiff,
        syncStripAudiosFromPromptRefDiff,
        syncStripVideosFromPromptRefDiff,
        plainHasPromptImageAssetPlaceholder,
        storyboardVideoReferenceList,
        storyboardVideoReferenceListRef
    }
}
