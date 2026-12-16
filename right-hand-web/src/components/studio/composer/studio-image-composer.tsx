'use client'

import {useTranslation} from '@/locales'
import {SelectOutlined} from '@ant-design/icons'
import {StudioChromeIcon} from '../theme/studio-chrome-icon'
import {useModels as useStudioModels} from '@/hooks/studio/use-catalog'
import {useImageActions as useStudioImageActions} from '@/hooks/studio/use-image-actions'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import {StudioBenchPanel} from './studio-bench-panel'
import {StudioCameraMovePanel} from './studio-camera-move-panel'
import {StudioComposerChip} from './studio-composer-chip'
import {StudioComposerFrame} from './studio-composer-frame'
import {StudioModelPicker} from './studio-model-picker'
import {StudioParamsPopover} from './studio-params-popover'
import {StudioPromptAssistant} from './studio-prompt-assistant'
import {StudioStylePicker} from './studio-style-picker'
import {StudioStoryboardCompositionTag} from './studio-storyboard-composition-tag'
import {resolveComposerGenSceneCode as resolveStudioComposerGenSceneCode} from '@/utils/studio/composer-default-model'
import {getStoryboardComposition as getStudioStoryboardComposition} from '@/utils/studio/storyboard-composition'
import {resolveImageActionSourceUrl as resolveStudioImageActionSourceUrl} from '@/utils/studio/image-action-capabilities'
import {canvasGenerationCapability, compatibleCanvasGenerationModels} from '@/utils/studio/canvas-generation-models'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {useCanvasComposerModel} from '@/hooks/studio/use-canvas-composer-model'
import {explicitModelSelection as studioExplicitModelSelection} from '@/utils/studio/explicit-model-selection'

export function StudioImageComposer({node: original}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    const referencePicker = useStudioUiStore((state) => state.referencePicker)
    const beginReferencePick = useStudioUiStore((state) => state.beginReferencePick)
    const cancelReferencePick = useStudioUiStore((state) => state.cancelReferencePick)
    const updateNodeData = useStudioUiStore((state) => state.updateNodeData)
    const studioMode = useStudioUiStore((state) => state.canvasMode)
    const canvasRuntime = useCanvasProjectRuntime()
    const hasImageReference = Boolean(
        original.data.mediaUrl || original.data.composerRefs?.some((ref) => ref.mediaKind === 'image')
    )
    const canvasModels = useStudioModels('image', {
        enabled: Boolean(canvasRuntime),
        generateMode: canvasGenerationCapability('image', hasImageReference),
        canvas: Boolean(canvasRuntime)
    })
    const actions = useStudioImageActions(original)
    const composition = getStudioStoryboardComposition(original.data.storyboardCompositionId)
    const hasComposition = Boolean(composition)
    const hasSource = Boolean(resolveStudioImageActionSourceUrl(original))
    const composerModels = canvasRuntime
        ? compatibleCanvasGenerationModels(canvasModels.data, 'image', hasImageReference)
        : hasSource || hasComposition
          ? actions.pools.edit
          : actions.pools.storyboard
    const {node, commit: commitModel} = useCanvasComposerModel(original, composerModels, {
        enabled: Boolean(canvasRuntime),
        loading: canvasModels.loading,
        preferredModelCode: canvasModels.defaultModelCode
    })
    const options = node.data.generationOptions ?? {}
    const sceneCode = resolveStudioComposerGenSceneCode(node.data)
    const submitDisabledReason =
        canvasRuntime && canvasModels.loading
            ? translate('components.studio.composer.studio.image.composer.1760667c')
            : canvasRuntime && canvasModels.error
              ? canvasModels.error
              : canvasRuntime && !composerModels.some((item) => item.modelCode === node.data.model)
                ? translate('components.studio.composer.studio.image.composer.61f4170e')
                : hasComposition
                  ? hasSource
                      ? actions.reasonFor('edit')
                      : translate('components.studio.composer.studio.image.composer.485f1a6d')
                  : node.data.mediaUrl
                    ? actions.reasonFor('edit')
                    : actions.reasonFor('storyboard')

    const togglePicking = () => {
        if (referencePicker?.targetNodeId === node.id) cancelReferencePick()
        else beginReferencePick(node.id)
    }
    const pickingRef = referencePicker?.targetNodeId === node.id

    return (
        <StudioComposerFrame
            node={node}
            cameraLibrary={Boolean(canvasRuntime)}
            pricingModel={canvasRuntime ? composerModels.find((item) => item.modelCode === node.data.model) : undefined}
            pricingLoading={Boolean(canvasRuntime && canvasModels.loading)}
            placeholder={composition?.description}
            promptLeading={composition ? <StudioStoryboardCompositionTag node={node} /> : null}
            allowEmptySubmit={hasComposition}
            submitDisabledReason={submitDisabledReason}
            resolveBillingRequest={actions.resolveBillingRequest}
            onSubmit={(prompt) => {
                if (canvasRuntime) commitModel()
                if (hasComposition) return actions.runStoryboardComposition(prompt)
                return node.data.mediaUrl ? actions.edit(prompt) : actions.regenerate(prompt)
            }}
            topLeft={
                <>
                    <StudioComposerChip
                        icon={<StudioChromeIcon name="reference" fallback={<SelectOutlined />} />}
                        label={
                            pickingRef
                                ? translate('components.studio.composer.studio.image.composer.f8d44d98')
                                : translate('components.studio.composer.studio.image.composer.2fc12261')
                        }
                        active={pickingRef}
                        onClick={togglePicking}
                    />
                    <StudioStylePicker node={node} />
                    {canvasRuntime ? <StudioCameraMovePanel imageOnly /> : null}
                </>
            }
            topRight={
                <StudioPromptAssistant
                    nodeId={node.id}
                    mediaKind="image"
                    prompt={node.data.prompt}
                    onApply={(prompt) => updateNodeData(node.id, {prompt})}
                />
            }
            bottomLeft={
                <>
                    <StudioModelPicker
                        value={node.data.model}
                        mediaKind="image"
                        sceneCode={sceneCode}
                        options={composerModels}
                        optionsLoading={Boolean(canvasRuntime && canvasModels.loading)}
                        optionsError={canvasRuntime ? canvasModels.error : undefined}
                        optionsReload={canvasRuntime ? canvasModels.reload : undefined}
                        ariaLabel={translate('components.studio.composer.studio.image.composer.2decaa81')}
                        selectedModelMeta={{
                            modelName: node.data.modelName,
                            isFree: node.data.modelIsFree,
                            costCredits: node.data.modelCostCredits
                        }}
                        syncDefaults={!canvasRuntime}
                        preserveInvalidSelection={Boolean(canvasRuntime)}
                        onChange={(model, item) =>
                            updateNodeData(
                                node.id,
                                canvasRuntime
                                    ? studioExplicitModelSelection('image', item, options)
                                    : {
                                          model,
                                          modelName: item.modelName,
                                          modelCostCredits: item.costCredits,
                                          modelIsFree: item.isFree
                                      }
                            )
                        }
                    />
                    <StudioParamsPopover
                        mode="image"
                        value={options}
                        modelCode={node.data.model}
                        mediaKind="image"
                        sceneCode={sceneCode}
                        modelOptions={composerModels}
                        syncDefaults={!canvasRuntime}
                        onChange={(generationOptions) =>
                            canvasRuntime
                                ? commitModel({generationOptions})
                                : updateNodeData(node.id, {generationOptions})
                        }
                    />
                    {studioMode !== 'free' ? (
                        <StudioBenchPanel
                            node={node}
                            onChange={(generationOptions, imagePurpose) =>
                                updateNodeData(node.id, {generationOptions, ...(imagePurpose ? {imagePurpose} : {})})
                            }
                            onDerive={(generationOptions, imagePurpose) =>
                                updateNodeData(node.id, {
                                    generationOptions,
                                    imagePurpose
                                })
                            }
                        />
                    ) : null}
                </>
            }
        />
    )
}
