'use client'

import {useTranslation} from '@/locales'
import {type RefObject, useEffect, useMemo, useRef, useState} from 'react'
import type {RichTextEditorHandle} from '@/components/share/editor/rich-text-editor'
import type {ParamSettingsConfirmPayload} from '@/components/steps/storyboard-param-settings-modal'
import {PROMPT_TYPE, usePromptDictionary,} from '@/hooks/use-prompt-dictionary'
import {
    collectPromptAudioAssetsFromMedia,
    collectPromptVideoAssetsFromMedia,
    collectStoryboardPromptAssets,
    mergePromptAssets,
    type PromptAssetItem,
    storyboardPromptHtmlToPlain,
    storyboardPromptPlainToHtml
} from '@/utils/storyboard-prompt-asset-ref'
import {
    buildMultiParamVideoPromptParamGroups,
    buildStoryboardPromptParamGroups,
    buildStoryboardVideoPromptParamGroups,
    insertParamLabelIntoMarkdownSection,
    type PromptParamType
} from '@/utils/storyboard-prompt-param-ref'
import type {ResolvedStoryboardGeneratePanelProps} from './types'
import {usePromptSelectionMigration} from './use-prompt-selection-migration'
import {useStoryboardPromptAssetSync} from './use-storyboard-prompt-asset-sync'

interface PromptSyncOptions {
    props: ResolvedStoryboardGeneratePanelProps
    propsRef: RefObject<ResolvedStoryboardGeneratePanelProps>
    promptEditorExpandedRef: RefObject<RichTextEditorHandle | null>
    promptEditorCollapsedRef: RefObject<RichTextEditorHandle | null>
}

export function useStoryboardPanelPromptSync(options: PromptSyncOptions) {
    const translate = useTranslation()
    const {props, propsRef, promptEditorExpandedRef, promptEditorCollapsedRef} = options

    const [paramSettingsOpen, setParamSettingsOpenState] = useState(false)
    const paramSettingsConfirmRevisionRef = useRef(0)
    const pendingSyncTimersRef = useRef<Set<ReturnType<typeof setTimeout>>>(new Set())
    const schedulePromptSync = (fn: () => void) => {
        const timer = setTimeout(() => {
            pendingSyncTimersRef.current.delete(timer)
            fn()
        }, 0)
        pendingSyncTimersRef.current.add(timer)
        return () => {
            clearTimeout(timer)
            pendingSyncTimersRef.current.delete(timer)
        }
    }
    useEffect(
        () => () => {
            for (const timer of pendingSyncTimersRef.current) clearTimeout(timer)
            pendingSyncTimersRef.current.clear()
        },
        []
    )
    const paramSettingsOpenRef = useRef(false)
    const setParamSettingsOpen = (v: boolean) => {
        paramSettingsOpenRef.current = v
        setParamSettingsOpenState(v)
    }

    const {
        ensureLoaded,
        cameraMovementOptions,
        shootingTechniqueOptions,
        compositionOptions,
        shotSizeOptions,
        cameraAngleOptions,
        focalLengthOptions,
        colorToneOptions,
        lightingOptions,
        techniqueOptions
    } = usePromptDictionary()

    useEffect(() => {
        void ensureLoaded()
    }, [])

    const enablePromptAssetRefs =
        props.mode === 'storyboard' ||
        props.mode === 'imageToVideo' ||
        props.mode === 'storyboardVideo' ||
        props.mode === 'edgeVideo'

    const enablePromptParamRefs =
        props.mode === 'storyboard' ||
        props.mode === 'storyboardVideo' ||
        props.mode === 'imageToVideo' ||
        props.mode === 'edgeVideo'

    const storyboardPromptAssets = useMemo(() => {
        const audioAssets = collectPromptAudioAssetsFromMedia(props.referenceAudios ?? [])
        const videoAssets = collectPromptVideoAssetsFromMedia(props.referenceVideos ?? [])
        const extraImageAssets = (props.extraPromptAssets ?? []).filter(
            (asset) => asset.assetType !== 'audio' && asset.assetType !== 'video'
        )
        const startIndex =
            extraImageAssets.length > 0
                ? Math.max(...extraImageAssets.map((asset) => asset.imageIndex)) + 1
                : 1

        if (props.mode === 'storyboard' || props.mode === 'imageToVideo') {
            const local = collectStoryboardPromptAssets(
                props.sceneImages,
                props.characterImages,
                props.propImages,
                props.otherImages,
                startIndex
            )
            const base = props.extraPromptAssets?.length
                ? mergePromptAssets(props.extraPromptAssets, local)
                : local
            const withVideos = videoAssets.length ? mergePromptAssets(base, videoAssets) : base
            return audioAssets.length ? mergePromptAssets(withVideos, audioAssets) : withVideos
        }
        if (props.mode === 'storyboardVideo' || props.mode === 'edgeVideo') {
            const base = props.extraPromptAssets?.length ? [...props.extraPromptAssets] : []
            return audioAssets.length ? mergePromptAssets(base, audioAssets) : base
        }
        return props.extraPromptAssets?.length ? [...props.extraPromptAssets] : []
    }, [
        props.mode,
        props.referenceAudios,
        props.referenceVideos,
        props.extraPromptAssets,
        props.sceneImages,
        props.characterImages,
        props.propImages,
        props.otherImages
    ])
    const storyboardPromptAssetsRef = useRef(storyboardPromptAssets)
    storyboardPromptAssetsRef.current = storyboardPromptAssets

    const storyboardPromptParamGroups = useMemo(() => {
        if (props.mode === 'storyboard') {
            return buildStoryboardPromptParamGroups({
                composition: compositionOptions,
                shotSize: shotSizeOptions,
                cameraAngle: cameraAngleOptions,
                focalLength: focalLengthOptions,
                colorTone: colorToneOptions,
                lighting: lightingOptions,
                technique: techniqueOptions
            })
        }
        if (props.mode === 'storyboardVideo') {
            return buildStoryboardVideoPromptParamGroups({
                cameraMovement: cameraMovementOptions,
                shootingTechnique: shootingTechniqueOptions
            })
        }
        if (props.mode === 'imageToVideo' || props.mode === 'edgeVideo') {
            return buildMultiParamVideoPromptParamGroups({
                cameraMovement: cameraMovementOptions,
                shootingTechnique: shootingTechniqueOptions
            })
        }
        return []
    }, [
        props.mode,
        compositionOptions,
        shotSizeOptions,
        cameraAngleOptions,
        focalLengthOptions,
        colorToneOptions,
        lightingOptions,
        techniqueOptions,
        cameraMovementOptions,
        shootingTechniqueOptions
    ])
    const storyboardPromptParamGroupsRef = useRef(storyboardPromptParamGroups)
    storyboardPromptParamGroupsRef.current = storyboardPromptParamGroups

    const promptAssetSync = useStoryboardPromptAssetSync({
        props,
        propsRef,
        promptEditorExpandedRef,
        promptEditorCollapsedRef,
        storyboardPromptAssetsRef,
        paramSettingsOpenRef
    })
    const {
        paramSelectionBindings,
        getActivePromptEditor,
        getMainPromptEditor,
        prevLocalStripImageAssetsRef,
        promptStripSyncGuardRef,
        stripAssetSyncSeededRef,
        snapshotLocalStripImageAssets,
        removePromptAssetRefsByAssets,
        refreshPromptAssetRefKeySnapshot,
        syncStoryboardPromptAssetRefsInEditor,
        syncStripImagesFromPromptRefDiff,
        syncStripAudiosFromPromptRefDiff,
        syncStripVideosFromPromptRefDiff,
        storyboardVideoReferenceList
    } = promptAssetSync

    function syncStoryboardPromptParamRefsInEditor() {
        if (!enablePromptParamRefsOf(propsRef.current!) || paramSettingsOpenRef.current) return
        const editor = getActivePromptEditor()
        if (!editor) return
        for (const binding of paramSelectionBindings()) {
            editor.syncPromptParamRef(binding.paramType, binding.get())
        }
    }

    function onDraftToggleAssetRef(payload: { asset: PromptAssetItem; selected: boolean }) {
        getMainPromptEditor()?.togglePromptAssetRef(payload.asset, payload.selected)
    }

    function onDraftSyncAssetRefs(assets: PromptAssetItem[]) {
        const editor = getMainPromptEditor()
        if (!editor) return
        editor.applyPromptAssetRefChanges({upsert: assets})
    }

    function syncParamRefsFromPayload(payload: ParamSettingsConfirmPayload) {
        const editor = getMainPromptEditor()
        if (!editor || !enablePromptParamRefsOf(propsRef.current!)) return

        const p = propsRef.current!
        if (p.mode === 'storyboard') {
            editor.syncPromptParamRef(PROMPT_TYPE.composition as PromptParamType, payload.selectedComposition)
            editor.syncPromptParamRef(PROMPT_TYPE.shot_size as PromptParamType, payload.selectedShotSize)
            editor.syncPromptParamRef(PROMPT_TYPE.camera_angle as PromptParamType, payload.selectedCameraAngle)
            editor.syncPromptParamRef(PROMPT_TYPE.focal_length as PromptParamType, payload.selectedFocalLength)
            editor.syncPromptParamRef(PROMPT_TYPE.color_tone as PromptParamType, payload.selectedColorTone)
            editor.syncPromptParamRef(PROMPT_TYPE.lighting as PromptParamType, payload.selectedLighting)
            editor.syncPromptParamRef(PROMPT_TYPE.exposure_blur as PromptParamType, payload.selectedTechnique)
        } else if (p.mode === 'storyboardVideo') {
            editor.syncPromptParamRef(
                PROMPT_TYPE.camera_movement as PromptParamType,
                payload.selectedCameraMovement
            )
            editor.syncPromptParamRef(
                PROMPT_TYPE.shooting_technique as PromptParamType,
                payload.selectedShootingTechnique
            )
        } else if (p.mode === 'imageToVideo') {
            editor.syncPromptParamRef(
                PROMPT_TYPE.shooting_technique as PromptParamType,
                payload.imageToVideoSelectedShootingTechnique ?? payload.selectedShootingTechnique
            )
            if (payload.imageToVideoSelectedCameraMovement !== undefined) {
                editor.syncPromptParamRef(
                    PROMPT_TYPE.camera_movement as PromptParamType,
                    payload.imageToVideoSelectedCameraMovement ?? null
                )
            }
        }
    }

    function onParamSettingsConfirm(payload: ParamSettingsConfirmPayload) {
        const confirmRevision = ++paramSettingsConfirmRevisionRef.current
        propsRef.current!.onParamSettingsConfirm?.(payload)
        schedulePromptSync(() => {
            if (confirmRevision !== paramSettingsConfirmRevisionRef.current) return
            prevLocalStripImageAssetsRef.current = snapshotLocalStripImageAssets()
            stripAssetSyncSeededRef.current = true
            refreshPromptAssetRefKeySnapshot()

            let promptPatched = false
            const p = propsRef.current!
            if (p.mode === 'imageToVideo') {
                const cameraMovement = payload.imageToVideoSelectedCameraMovement ?? null
                if (cameraMovement?.value && cameraMovement.key !== 'none') {
                    const editor = getMainPromptEditor()
                    const plain = editor?.getPlainPrompt?.() || storyboardPromptHtmlToPlain(p.prompt)
                    const nextPlain = insertParamLabelIntoMarkdownSection(plain, translate('components.steps.storyboard.generate.panel.use.storyboard.panel.prompt.sync.6e0af0ad'), cameraMovement.value)
                    if (nextPlain !== plain) {
                        const html = storyboardPromptPlainToHtml(
                            nextPlain,
                            storyboardPromptAssetsRef.current,
                            storyboardPromptParamGroupsRef.current
                        )
                        p.onPromptChange?.(html)
                        promptPatched = true
                    }
                }
            }

            const runParamSync = () => {
                if (confirmRevision !== paramSettingsConfirmRevisionRef.current) return
                syncParamRefsFromPayload(payload)
                refreshPromptAssetRefKeySnapshot()
            }

            if (promptPatched) schedulePromptSync(runParamSync)
            else runParamSync()
        })
    }

    function insertPromptAssetRefsAtCaret(assets: PromptAssetItem[], focus = true): boolean {
        return getActivePromptEditor()?.insertPromptAssetRefs(assets, focus) ?? false
    }

    function onPromptParamChange(payload: {
        paramType: PromptParamType
        selection: { key: string; value: string } | null
    }) {
        const binding = paramSelectionBindings().find((b) => b.paramType === payload.paramType)
        binding?.emit(payload.selection)
    }

    const multiParamAssetReferenceList = useMemo(() => {
        if (props.mode !== 'imageToVideo' && !(props.mode === 'storyboard' && props.onImportReference)) return []
        return [...props.sceneImages, ...props.characterImages, ...props.propImages, ...props.otherImages].filter(
            (img) => img?.url || img?.thumbnail
        )
    }, [props.mode, props.onImportReference, props.sceneImages, props.characterImages, props.propImages, props.otherImages])
    const multiParamAssetReferenceListRef = useRef(multiParamAssetReferenceList)
    multiParamAssetReferenceListRef.current = multiParamAssetReferenceList

    function onMultiParamStripRemove(index: number) {
        const list = multiParamAssetReferenceListRef.current
        const imgCount = list.length
        if (index < imgCount) {
            const img = list[index]
            const localAssets = snapshotLocalStripImageAssets()
            const matched =
                localAssets.find((a) => String(a.assetId) === String(img?.id ?? '')) ||
                localAssets.find(
                    (a) =>
                        String(a.name || '').trim() ===
                        String(img?.title || img?.name || '')
                            .replace(/^@/, '')
                            .trim()
                )
            promptStripSyncGuardRef.current = true
            try {
                if (matched) {
                    removePromptAssetRefsByAssets([matched])
                } else if (img) {
                    getActivePromptEditor()?.removePromptAssetRefByMatch({
                        assetId: String(img.id || ''),
                        assetType: 'other',
                        name: String(img.title || img.name || '')
                    })
                }
                propsRef.current!.onRemoveMultiParamAssetReference?.(index)
            } finally {
                promptStripSyncGuardRef.current = false
                prevLocalStripImageAssetsRef.current = snapshotLocalStripImageAssets()
                refreshPromptAssetRefKeySnapshot()
            }
            return
        }
        const videoCount = propsRef.current!.referenceVideos.length
        if (index < imgCount + videoCount) {
            propsRef.current!.onRemoveReferenceVideo?.(index - imgCount)
            return
        }
        propsRef.current!.onRemoveReferenceAudio?.(index - imgCount - videoCount)
    }


    useEffect(() => {
        let cancelRetry: (() => void) | undefined
        const cancel = schedulePromptSync(() => {
            const p = propsRef.current!
            syncStoryboardPromptAssetRefsInEditor()
            if (
                !paramSettingsOpenRef.current &&
                !p.suppressPromptReactiveSync &&
                !getActivePromptEditor()
            ) {
                cancelRetry = schedulePromptSync(() => syncStoryboardPromptAssetRefsInEditor())
            }
            if (!paramSettingsOpenRef.current && !p.suppressPromptReactiveSync) {
                getActivePromptEditor()?.hydratePromptRefEmbeds()
            }
        })
        return () => {
            cancel()
            cancelRetry?.()
        }
    }, [
        props.sceneImages,
        props.characterImages,
        props.propImages,
        props.otherImages,
        props.referenceImage,
        props.referenceImages,
        props.referenceVideos,
        props.isSettingExpanded,
        props.mode
    ])

    useEffect(() => {
        const cancel = schedulePromptSync(() => {
            const html = propsRef.current!.prompt || ''
            syncStripImagesFromPromptRefDiff(html || '')
            syncStripAudiosFromPromptRefDiff(html || '')
            syncStripVideosFromPromptRefDiff(html || '')
        })
        return cancel
    }, [props.prompt])

    const prevParamSettingsOpenRef = useRef(paramSettingsOpen)
    useEffect(() => {
        const wasOpen = prevParamSettingsOpenRef.current
        prevParamSettingsOpenRef.current = paramSettingsOpen
        if (wasOpen && !paramSettingsOpen) {
            return schedulePromptSync(() => {
                prevLocalStripImageAssetsRef.current = snapshotLocalStripImageAssets()
                stripAssetSyncSeededRef.current = true
                refreshPromptAssetRefKeySnapshot()
                syncStoryboardPromptAssetRefsInEditor()
            })
        }
    }, [paramSettingsOpen])

    useEffect(() => {
        const cancel = schedulePromptSync(() => {
            if (propsRef.current!.suppressPromptReactiveSync) return
            if (paramSettingsOpenRef.current) return
            syncStoryboardPromptParamRefsInEditor()
        })
        return cancel
    }, [
        props.selectedComposition,
        props.selectedShotSize,
        props.selectedCameraAngle,
        props.selectedFocalLength,
        props.selectedColorTone,
        props.selectedLighting,
        props.selectedTechnique,
        props.selectedCameraMovement,
        props.selectedShootingTechnique,
        props.imageToVideoSelectedCameraMovement,
        props.imageToVideoSelectedShootingTechnique,
        props.isSettingExpanded,
        props.mode,
        storyboardPromptParamGroups
    ])

    usePromptSelectionMigration({
        props,
        propsRef,
        compositionOptions,
        shotSizeOptions,
        cameraAngleOptions,
        focalLengthOptions,
        colorToneOptions,
        lightingOptions,
        techniqueOptions,
        cameraMovementOptions,
        shootingTechniqueOptions
    })
    return {
        paramSettingsOpen,
        setParamSettingsOpen,
        paramSettingsOpenRef,
        enablePromptAssetRefs,
        enablePromptParamRefs,
        storyboardPromptAssets,
        storyboardPromptParamGroups,
        storyboardVideoReferenceList,
        multiParamAssetReferenceList,
        onPromptParamChange,
        onDraftToggleAssetRef,
        onDraftSyncAssetRefs,
        onParamSettingsConfirm,
        insertPromptAssetRefsAtCaret,
        onMultiParamStripRemove,
        dictionary: {
            cameraMovementOptions,
            shootingTechniqueOptions,
            compositionOptions,
            shotSizeOptions,
            cameraAngleOptions,
            focalLengthOptions,
            colorToneOptions,
            lightingOptions,
            techniqueOptions
        }
    }
}

function enablePromptParamRefsOf(p: ResolvedStoryboardGeneratePanelProps): boolean {
    return (
        p.mode === 'storyboard' ||
        p.mode === 'storyboardVideo' ||
        p.mode === 'imageToVideo' ||
        p.mode === 'edgeVideo'
    )
}
