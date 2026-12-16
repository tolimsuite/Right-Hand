'use client'

import {useTranslation} from '@/locales'
import {useEffect, useMemo, useState} from 'react'
import {DatabaseOutlined, SelectOutlined, SwapOutlined} from '@ant-design/icons'
import {StudioChromeIcon} from '../theme/studio-chrome-icon'
import {useCreationStore} from '@/stores/canvas/creation'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {useUserStore} from '@/stores/canvas/user'
import type {
    CanvasNode as StudioCanvasNode,
    ComposerRef as StudioComposerRef,
    VideoGenMode as StudioVideoGenMode
} from '@/types'
import {
    replaceVideoReference as replaceStudioVideoReference,
    revokeComposerRefPreview as revokeStudioComposerRefPreview
} from '@/utils/studio/composer-refs'
import {
    hasSignedDisclaimer as hasSignedStudioDisclaimer,
    signDisclaimer as signStudioDisclaimer
} from '@/utils/studio/disclaimer'
import {studioVideoModeChoices, studioVideoModes} from '@/utils/studio/video-modes'
import {resolveComposerGenSceneCode as resolveStudioComposerGenSceneCode} from '@/utils/studio/composer-default-model'
import {useStudioStoryboardRecommendedDuration} from '@/hooks/studio/use-storyboard-recommended-duration'
import {useVideoOperation as useStudioVideoOperation} from '@/hooks/studio/use-video-operation'
import {useCanvasVideoToolQuote} from '@/hooks/studio/use-canvas-video-tool-quote'
import {createVideoClipRange as createStudioVideoClipRange} from '@/utils/studio/video-clip'
import {
    replaceVideoOperationPromptLead as replaceStudioVideoOperationPromptLead,
    videoOperationPromptLead as studioVideoOperationPromptLead,
    videoOperationUserPrompt as studioVideoOperationUserPrompt
} from '@/utils/studio/video-operation-prompt'
import {nodeToComposerRef as studioNodeToComposerRef} from '@/utils/studio/reference-picker'
import {getComposerPopupContainer as getStudioComposerPopupContainer} from '@/utils/studio/composer-popup-container'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {StudioAssetLibraryModal} from './studio-asset-library-modal'
import {StudioCameraMovePanel} from './studio-camera-move-panel'
import {StudioComposerChip} from './studio-composer-chip'
import {StudioComposerFrame} from './studio-composer-frame'
import {StudioDisclaimerModal} from './studio-disclaimer-modal'
import {StudioModelPicker} from './studio-model-picker'
import {StudioParamsPopover} from './studio-params-popover'
import {useCanvasComposerModel} from '@/hooks/studio/use-canvas-composer-model'
import {explicitModelSelection as studioExplicitModelSelection} from '@/utils/studio/explicit-model-selection'
import {StudioPromptAssistant} from './studio-prompt-assistant'
import {StudioVideoClipTimeline} from './studio-video-clip-timeline'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {
    useCanvasModelsByFunc as useStudioCanvasModelsByFunc,
    useModels as useStudioModels
} from '@/hooks/studio/use-catalog'
import {
    canvasOrdinaryVideoModels,
    canvasVideoCapabilityChoices,
    canvasVideoCapabilityLabel,
    resolveCanvasVideoCapability
} from '@/utils/studio/canvas-generation-models'
import {
    canvasVideoCapabilityAvailability,
    canvasVideoNodeLinkKey,
    canvasVideoNodeLinksFromKey
} from '@/utils/studio/canvas-video-linked-nodes'
import {modelForCapability, modelSupportsCapability} from '@/utils/model-capability'
import {parseReferenceVideoCapability} from '@/utils/reference-video-capability'
import {resolveVideoGenerationRequestSettings} from '@/utils/video-generation-request'

const MODE_LABEL_KEYS: Record<StudioVideoGenMode, string> = {
    imageToVideo: 'components.studio.composer.studio.video.composer.50a2e36d',
    multiParam: 'components.studio.composer.studio.video.composer.de92bc69',
    gridVideo: 'components.studio.composer.studio.video.composer.6b6307d0'
}

const EMPTY_STUDIO_NODES: StudioCanvasNode[] = []

export function StudioVideoComposer({node: original}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    const canvasRuntime = useCanvasProjectRuntime()
    const specialPurpose =
        original.data.videoPurpose === 'reshoot' || original.data.videoPurpose === 'continuation'
            ? original.data.videoPurpose
            : null
    const specialFuncCode =
        specialPurpose === 'reshoot'
            ? 'canvas.video.reshoot'
            : specialPurpose === 'continuation'
              ? 'canvas.video.continue'
              : null
    const specialCapability = specialPurpose === 'reshoot' ? 'video_edit' : 'video_extend'
    const specialCatalog = useStudioCanvasModelsByFunc(
        specialFuncCode ?? '',
        String(canvasRuntime?.project?.projectId ?? ''),
        Boolean(canvasRuntime && specialFuncCode)
    )
    const specialPool = {
        ...specialCatalog,
        models: specialCatalog.data.filter((item) => modelSupportsCapability(item, specialCapability))
    }
    const hasImageReference = Boolean(original.data.composerRefs?.some((ref) => ref.mediaKind === 'image'))
    const linkKey = useStudioUiStore((state) => canvasVideoNodeLinkKey(original.id, state.nodes, state.edges))
    const videoLinks = useMemo(() => canvasVideoNodeLinksFromKey(linkKey), [linkKey])
    const canvasModels = useStudioModels('video', {enabled: Boolean(canvasRuntime), canvas: Boolean(canvasRuntime)})
    const soundtrackModels = useStudioCanvasModelsByFunc(
        'canvas.video.soundtrack',
        String(canvasRuntime?.project?.projectId ?? ''),
        Boolean(canvasRuntime && !specialPurpose)
    )
    const requiresReferenceVideo = original.data.operationOrigin === 'director_reference'
    const canvasVideoModels = specialFuncCode
        ? specialPool.models
        : canvasOrdinaryVideoModels(canvasModels.data).filter(
              (model) =>
                  !requiresReferenceVideo ||
                  (parseReferenceVideoCapability(model).supportsReferenceVideo &&
                      Boolean(resolveCanvasVideoCapability({node: original, model, links: videoLinks})))
          )
    const {node, commit: commitModel} = useCanvasComposerModel(
        original,
        specialPurpose
            ? canvasVideoModels.map((item) => modelForCapability(item, specialCapability) ?? item)
            : canvasVideoModels,
        {
            enabled: Boolean(canvasRuntime),
            loading: specialFuncCode ? specialPool.loading : canvasModels.loading,
            preferredModelCode: specialFuncCode ? specialPool.defaultModelCode : canvasModels.defaultModelCode,
            capability: specialPurpose ? specialCapability : undefined
        }
    )
    const [disclaimerOpen, setDisclaimerOpen] = useState(false)
    const [libraryOpen, setLibraryOpen] = useState(false)
    const [modeOpen, setModeOpen] = useState(false)
    const [quoteDraft, setQuoteDraft] = useState(() => ({
        nodeId: node.id,
        source: node.data.prompt,
        value: node.data.prompt
    }))
    const quotePrompt =
        quoteDraft.nodeId === node.id && quoteDraft.source === node.data.prompt ? quoteDraft.value : node.data.prompt
    const nodes = useStudioUiStore((state) => (libraryOpen ? state.nodes : EMPTY_STUDIO_NODES))
    const assets = useStudioUiStore((state) => state.savedAssets)
    const studioMode = useStudioUiStore((state) => state.canvasMode)
    const referencePicker = useStudioUiStore((state) => state.referencePicker)
    const beginReferencePick = useStudioUiStore((state) => state.beginReferencePick)
    const cancelReferencePick = useStudioUiStore((state) => state.cancelReferencePick)
    const updateNodeData = useStudioUiStore((state) => state.updateNodeData)
    const sourceNode = useStudioUiStore((state) =>
        state.nodes.find((item) => item.id === node.data.videoToolOptions?.sourceNodeId)
    )
    const creationMode = useCreationStore((state) => state.formData.globalSetting.creationMode)
    const projectId = useCreationStore((state) => state.currentProjectId)
    const episodeId = useCreationStore((state) => state.currentEpisodeId)
    const userId = useUserStore((state) => state.user?.id)
    const sceneCode = resolveStudioComposerGenSceneCode(node.data, creationMode)
    const recommendedDurationSeconds = useStudioStoryboardRecommendedDuration(node)
    const operation = useStudioVideoOperation()
    const selectedClipRange = node.data.videoToolOptions?.clipRange
    const clipRange = selectedClipRange ?? createStudioVideoClipRange(10, 5)
    const rawOptions = node.data.generationOptions ?? {}
    const creationModeKey = creationMode === 'auto_grid' ? 'grid' : creationMode
    const modes = studioVideoModes({studioMode, creationMode: creationModeKey})
    const modeChoices = studioVideoModeChoices({
        studioMode,
        creationMode: creationModeKey,
        videoPurpose: node.data.videoPurpose
    })
    const activeMode = rawOptions.videoMode && modes.includes(rawOptions.videoMode) ? rawOptions.videoMode : modes[0]
    const options = {...rawOptions, videoMode: activeMode}
    const selectedVideoModel = canvasVideoModels.find((model) => model.modelCode === node.data.model)
    const videoCapability = specialPurpose
        ? specialCapability
        : resolveCanvasVideoCapability({
              node,
              model: selectedVideoModel,
              links: videoLinks
          })
    const videoCapabilityChoices = specialPurpose ? [] : canvasVideoCapabilityChoices(selectedVideoModel)
    const videoModeItems = (
        videoCapabilityChoices.length
            ? videoCapabilityChoices
            : videoCapability
              ? [{code: videoCapability, label: canvasVideoCapabilityLabel(videoCapability)}]
              : []
    ).map((choice) => {
        const availability = canvasVideoCapabilityAvailability(choice, videoLinks)
        return {
            key: choice.code,
            label: choice.label,
            disabled: !availability.allowed,
            disabledHint: availability.disabledHint
        }
    })
    const projectedVideoModel = selectedVideoModel
        ? (modelForCapability(selectedVideoModel, videoCapability) ?? selectedVideoModel)
        : undefined
    const specialModel = specialPurpose ? modelForCapability(selectedVideoModel, specialCapability) : null
    const specialSettings = (() => {
        try {
            return {
                value: specialModel ? resolveVideoGenerationRequestSettings(options, specialModel) : undefined,
                error: ''
            }
        } catch (error) {
            return {
                value: undefined,
                error:
                    error instanceof Error
                        ? error.message
                        : translate('components.studio.composer.studio.video.composer.5ff4a868')
            }
        }
    })()
    const composerNode =
        rawOptions.videoMode === activeMode ? node : {...node, data: {...node.data, generationOptions: options}}
    const addRef = (ref: StudioComposerRef) => {
        const replacement = replaceStudioVideoReference(node.data.composerRefs, options, ref)
        updateNodeData(node.id, {
            composerRefs: replacement.composerRefs,
            generationOptions: replacement.generationOptions,
            ...(canvasRuntime && ref.assetId && /^\d+$/.test(ref.assetId)
                ? {
                      canvasResourceIds: [
                          ...new Set([
                              ...(Array.isArray(node.data.canvasResourceIds)
                                  ? node.data.canvasResourceIds.map(String)
                                  : []),
                              ref.assetId
                          ])
                      ]
                  }
                : {})
        })
        if (replacement.previousRef && replacement.previousRef.previewUrl !== ref.previewUrl) {
            revokeStudioComposerRefPreview(replacement.previousRef)
        }
    }
    const requestLibrary = () => {
        if (hasSignedStudioDisclaimer(window.localStorage, userId)) setLibraryOpen(true)
        else setDisclaimerOpen(true)
    }

    const promptContext =
        specialPurpose && sourceNode
            ? studioVideoOperationPromptLead(specialPurpose, sourceNode.data.title, selectedClipRange)
            : undefined
    const toolQuote = useCanvasVideoToolQuote(
        specialPurpose && sourceNode && specialSettings.value
            ? {
                  source: sourceNode,
                  targetNodeId: node.id,
                  operation: specialPurpose === 'reshoot' ? 'RESHOOT' : 'CONTINUE',
                  label:
                      specialPurpose === 'reshoot'
                          ? translate('components.studio.composer.studio.video.composer.1e8b6b9d')
                          : translate('components.studio.composer.studio.video.composer.bea74b17'),
                  modelCode: node.data.model,
                  generationSettings: specialSettings.value,
                  clipRange: specialPurpose === 'reshoot' ? selectedClipRange : undefined,
                  prompt: studioVideoOperationUserPrompt(quotePrompt, node.data.videoToolOptions?.promptContext)
              }
            : null,
        canvasRuntime
    )
    useEffect(() => {
        if (!promptContext || !sourceNode || node.data.videoToolOptions?.promptContext) return
        updateNodeData(node.id, {
            prompt: replaceStudioVideoOperationPromptLead(node.data.prompt, undefined, promptContext),
            composerRefs: node.data.composerRefs?.some((ref) => ref.nodeId === sourceNode.id)
                ? node.data.composerRefs
                : [...(node.data.composerRefs ?? []), {...studioNodeToComposerRef(sourceNode), channel: 'mention'}],
            videoToolOptions: {...node.data.videoToolOptions, promptContext}
        })
    }, [
        node.data.composerRefs,
        node.data.prompt,
        node.data.videoToolOptions,
        node.id,
        promptContext,
        sourceNode,
        updateNodeData
    ])

    const submitSpecialOperation =
        specialPurpose && sourceNode
            ? (prompt: string) =>
                  operation.run({
                      source: sourceNode,
                      targetNodeId: node.id,
                      operation: specialPurpose === 'reshoot' ? 'RESHOOT' : 'CONTINUE',
                      label:
                          specialPurpose === 'reshoot'
                              ? translate('components.studio.composer.studio.video.composer.1e8b6b9d')
                              : translate('components.studio.composer.studio.video.composer.bea74b17'),
                      modelCode: node.data.model,
                      generationSettings: specialSettings.value,
                      clipRange: specialPurpose === 'reshoot' ? selectedClipRange : undefined,
                      prompt: studioVideoOperationUserPrompt(prompt, node.data.videoToolOptions?.promptContext)
                  })
            : undefined

    return (
        <div className={specialPurpose ? 'studio-video-operation-composer' : undefined}>
            {specialPurpose === 'reshoot' && sourceNode?.data.mediaUrl ? (
                <StudioVideoClipTimeline
                    videoUrl={sourceNode.data.mediaUrl}
                    value={clipRange}
                    selected={Boolean(selectedClipRange)}
                    onChange={(range) => {
                        const latest = useStudioUiStore.getState().nodes.find((item) => item.id === node.id) ?? node
                        const previous = latest.data.videoToolOptions?.promptContext
                        const next = studioVideoOperationPromptLead('reshoot', sourceNode.data.title, range)
                        updateNodeData(
                            node.id,
                            {
                                prompt: replaceStudioVideoOperationPromptLead(latest.data.prompt, previous, next),
                                videoToolOptions: {
                                    ...latest.data.videoToolOptions,
                                    clipRange: range,
                                    promptContext: next
                                }
                            },
                            false
                        )
                    }}
                />
            ) : null}
            <StudioComposerFrame
                node={composerNode}
                cameraLibrary={!node.data.videoPurpose}
                quoteOverride={
                    specialPurpose
                        ? specialSettings.error
                            ? {
                                  quote: null,
                                  loading: false,
                                  error: specialSettings.error,
                                  status: 'BLOCKED'
                              }
                            : toolQuote
                        : undefined
                }
                onPromptDraftChange={
                    specialPurpose
                        ? (value) =>
                              setQuoteDraft({
                                  nodeId: node.id,
                                  source: node.data.prompt,
                                  value
                              })
                        : undefined
                }
                pricingModel={
                    canvasRuntime ? (specialPurpose ? (specialModel ?? undefined) : selectedVideoModel) : undefined
                }
                pricingLoading={Boolean(
                    canvasRuntime && (specialFuncCode ? specialPool.loading : canvasModels.loading)
                )}
                showCredits
                placeholder={
                    specialPurpose === 'reshoot'
                        ? translate('components.studio.composer.studio.video.composer.55730364')
                        : specialPurpose === 'continuation'
                          ? translate('components.studio.composer.studio.video.composer.1d9a41fd')
                          : undefined
                }
                allowEmptySubmit={specialPurpose === 'reshoot'}
                onSubmit={
                    canvasRuntime
                        ? (prompt) => {
                              commitModel()
                              return submitSpecialOperation
                                  ? submitSpecialOperation(prompt)
                                  : canvasRuntime.generateNode('video', node.id, prompt)
                          }
                        : submitSpecialOperation
                }
                submitDisabledReason={
                    canvasRuntime && !canvasRuntime.canEdit
                        ? translate('components.studio.composer.studio.video.composer.1ec4b019')
                        : canvasRuntime && !canvasRuntime.canUseFeature('canvas.generate')
                          ? translate('components.studio.composer.studio.video.composer.ee5e93f1')
                          : canvasRuntime && canvasRuntime.isNodeBusy(node.id)
                            ? translate('components.studio.composer.studio.video.composer.0111368f')
                            : canvasRuntime && (specialFuncCode ? specialPool.loading : canvasModels.loading)
                              ? translate('components.studio.composer.studio.video.composer.b475b5f0')
                              : canvasRuntime && (specialFuncCode ? specialPool.error : canvasModels.error)
                                ? specialFuncCode
                                    ? specialPool.error
                                    : canvasModels.error
                                : canvasRuntime && !canvasVideoModels.length
                                  ? specialFuncCode
                                      ? translate('components.studio.composer.studio.video.composer.07988865')
                                      : requiresReferenceVideo
                                        ? translate('components.studio.composer.studio.video.composer.fb2a3efe')
                                        : hasImageReference
                                          ? translate('components.studio.composer.studio.video.composer.8f866904')
                                          : translate('components.studio.composer.studio.video.composer.4bcd006d')
                                  : canvasRuntime &&
                                      !canvasVideoModels.some((item) => item.modelCode === node.data.model)
                                    ? translate('components.studio.composer.studio.video.composer.61f4170e')
                                    : canvasRuntime && !specialPurpose && selectedVideoModel && !videoCapability
                                      ? translate('components.studio.composer.studio.video.composer.c877a81f')
                                      : specialPurpose && !sourceNode
                                        ? translate('components.studio.composer.studio.video.composer.3d6c517a')
                                        : specialPurpose === 'reshoot' && !selectedClipRange
                                          ? translate('components.studio.composer.studio.video.composer.53ec9b99')
                                          : null
                }
                topLeft={
                    <>
                        <StudioComposerChip
                            icon={<StudioChromeIcon name="reference" fallback={<SelectOutlined />} />}
                            label={
                                referencePicker?.targetNodeId === node.id
                                    ? translate('components.studio.composer.studio.video.composer.f8d44d98')
                                    : translate('components.studio.composer.studio.video.composer.2fc12261')
                            }
                            active={referencePicker?.targetNodeId === node.id}
                            onClick={() =>
                                referencePicker?.targetNodeId === node.id
                                    ? cancelReferencePick()
                                    : beginReferencePick(node.id)
                            }
                        />
                        {!node.data.videoPurpose ? <StudioCameraMovePanel /> : null}
                        <StudioComposerChip
                            icon={<StudioChromeIcon name="library" fallback={<DatabaseOutlined />} />}
                            label={translate('components.studio.composer.studio.video.composer.998be9ff')}
                            arrow={false}
                            onClick={requestLibrary}
                        />
                    </>
                }
                topRight={
                    <StudioPromptAssistant
                        nodeId={node.id}
                        mediaKind="video"
                        prompt={node.data.prompt}
                        onApply={(prompt) => updateNodeData(node.id, {prompt})}
                    />
                }
                bottomLeft={
                    <>
                        <StudioModelPicker
                            value={node.data.model}
                            mediaKind="video"
                            sceneCode={sceneCode}
                            options={canvasRuntime ? [...canvasVideoModels, ...soundtrackModels.data] : undefined}
                            optionsLoading={Boolean(
                                canvasRuntime && (specialFuncCode ? specialPool.loading : canvasModels.loading)
                            )}
                            optionsError={
                                canvasRuntime ? (specialFuncCode ? specialPool.error : canvasModels.error) : undefined
                            }
                            optionsReload={canvasRuntime && !specialFuncCode ? canvasModels.reload : undefined}
                            preferredModelCode={
                                specialFuncCode ? specialPool.defaultModelCode : canvasModels.defaultModelCode
                            }
                            selectedModelMeta={{
                                modelName: node.data.modelName,
                                isFree: node.data.modelIsFree,
                                costCredits: node.data.modelCostCredits
                            }}
                            syncDefaults={!canvasRuntime}
                            preserveInvalidSelection={Boolean(canvasRuntime)}
                            onChange={(model, item) => {
                                if (!canvasRuntime) {
                                    updateNodeData(node.id, {
                                        model,
                                        modelName: item.modelName,
                                        modelCostCredits: item.costCredits,
                                        modelIsFree: item.isFree
                                    })
                                    return
                                }
                                if (soundtrackModels.data.some((entry) => entry.modelCode === model)) {
                                    updateNodeData(node.id, {
                                        model,
                                        modelName: item.modelName,
                                        modelCostCredits: item.costCredits,
                                        modelIsFree: item.isFree,
                                        generationOptions: {
                                            ...options,
                                            audioFunction: 'canvas.video.soundtrack',
                                            audioCapability: item.capabilityCode ?? undefined,
                                            audioParameters: undefined,
                                            audioFiles: [],
                                            audioResourceIds: []
                                        }
                                    })
                                    return
                                }
                                const nextCapability = specialPurpose
                                    ? specialCapability
                                    : resolveCanvasVideoCapability({
                                          node: {
                                              ...node,
                                              data: {
                                                  ...node.data,
                                                  generationOptions: {...options, videoCapability: undefined}
                                              }
                                          },
                                          model: item,
                                          links: videoLinks
                                      })
                                updateNodeData(
                                    node.id,
                                    studioExplicitModelSelection(
                                        'video',
                                        modelForCapability(item, nextCapability) ?? item,
                                        {
                                            ...options,
                                            videoCapability: specialPurpose ? options.videoCapability : nextCapability
                                        },
                                        Boolean(specialPurpose)
                                    )
                                )
                            }}
                        />
                        {canvasRuntime && !node.data.videoPurpose ? (
                            <StudioCanvasDropdownPopover
                                items={videoModeItems}
                                activeKey={videoCapability}
                                onSelect={(code) => {
                                    if (videoModeItems.some((item) => item.key === code && item.disabled)) return
                                    commitModel({generationOptions: {...options, videoCapability: code}})
                                }}
                                open={modeOpen}
                                onOpenChange={setModeOpen}
                                nodePlacement
                                ariaLabel={translate('components.studio.composer.studio.video.composer.3f8cfcfe')}
                                getPopupContainer={getStudioComposerPopupContainer}
                                trigger={
                                    <StudioComposerChip
                                        className="studio-composer-chip--mode"
                                        icon={<StudioChromeIcon name="videoMode" fallback={<SwapOutlined />} />}
                                        label={
                                            videoCapabilityChoices.find((choice) => choice.code === videoCapability)
                                                ?.label ||
                                            (videoCapability
                                                ? canvasVideoCapabilityLabel(videoCapability)
                                                : translate(
                                                      'components.studio.composer.studio.video.composer.6c7cfd77'
                                                  ))
                                        }
                                        active={modeOpen}
                                    />
                                }
                            />
                        ) : !canvasRuntime && modeChoices.length > 1 ? (
                            <StudioCanvasDropdownPopover
                                items={modeChoices.map((mode) => ({
                                    key: mode,
                                    label: translate(MODE_LABEL_KEYS[mode])
                                }))}
                                activeKey={activeMode}
                                onSelect={(mode) =>
                                    updateNodeData(node.id, {
                                        generationOptions: {
                                            ...options,
                                            videoMode: mode as StudioVideoGenMode
                                        }
                                    })
                                }
                                open={modeOpen}
                                onOpenChange={setModeOpen}
                                nodePlacement
                                ariaLabel={translate('components.studio.composer.studio.video.composer.3f8cfcfe')}
                                getPopupContainer={getStudioComposerPopupContainer}
                                trigger={
                                    <StudioComposerChip
                                        className="studio-composer-chip--mode"
                                        icon={<StudioChromeIcon name="videoMode" fallback={<SwapOutlined />} />}
                                        label={translate(MODE_LABEL_KEYS[activeMode])}
                                        active={modeOpen}
                                    />
                                }
                            />
                        ) : null}
                        <StudioParamsPopover
                            mode="video"
                            singleResultVideo={Boolean(canvasRuntime)}
                            audioControls={Boolean(canvasRuntime && !node.data.videoPurpose)}
                            syncDefaults={!canvasRuntime}
                            allowAutomaticDuration={Boolean(specialPurpose)}
                            value={specialPurpose ? options : {...options, videoCapability}}
                            modelCode={node.data.model}
                            mediaKind="video"
                            sceneCode={sceneCode}
                            modelOptions={
                                canvasRuntime
                                    ? specialPurpose
                                        ? canvasVideoModels.map((model) =>
                                              modelForCapability(model, specialCapability)!
                                          )
                                        : canvasVideoModels.map((model) =>
                                              model.modelCode === node.data.model ? projectedVideoModel! : model
                                          )
                                    : undefined
                            }
                            recommendedDurationSeconds={specialPurpose ? undefined : recommendedDurationSeconds}
                            onChange={(generationOptions) =>
                                canvasRuntime
                                    ? commitModel({generationOptions})
                                    : updateNodeData(node.id, {generationOptions})
                            }
                        />
                    </>
                }
            />
            {options.endFrameEnabled ? (
                <div className="studio-composer-frame-slots">
                    <button
                        type="button"
                        style={options.startFrameUrl ? {backgroundImage: `url(${options.startFrameUrl})`} : undefined}
                        onClick={() =>
                            updateNodeData(node.id, {
                                generationOptions: {
                                    ...options,
                                    startFrameUrl: node.data.composerRefs?.find((ref) => ref.mediaKind === 'image')
                                        ?.previewUrl
                                }
                            })
                        }
                    >
                        {translate('components.studio.composer.studio.video.composer.b562915a')}
                    </button>
                    <button
                        type="button"
                        style={options.endFrameUrl ? {backgroundImage: `url(${options.endFrameUrl})`} : undefined}
                        onClick={() =>
                            updateNodeData(node.id, {
                                generationOptions: {
                                    ...options,
                                    endFrameUrl: [...(node.data.composerRefs ?? [])]
                                        .reverse()
                                        .find((ref) => ref.mediaKind === 'image')?.previewUrl
                                }
                            })
                        }
                    >
                        {translate('components.studio.composer.studio.video.composer.f38a87a5')}
                    </button>
                </div>
            ) : null}
            <StudioDisclaimerModal
                open={disclaimerOpen}
                variant={studioMode}
                onCancel={() => setDisclaimerOpen(false)}
                onAgree={() => {
                    signStudioDisclaimer(window.localStorage, userId)
                    setDisclaimerOpen(false)
                    setLibraryOpen(true)
                }}
            />
            <StudioAssetLibraryModal
                open={libraryOpen}
                variant={studioMode}
                onOpenChange={setLibraryOpen}
                nodes={nodes}
                assets={assets}
                projectId={Number(projectId) || 0}
                episodeId={Number(episodeId) || null}
                onSelect={addRef}
            />
        </div>
    )
}
