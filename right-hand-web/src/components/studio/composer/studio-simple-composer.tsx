'use client'

import {useTranslation} from '@/locales'
import {StudioPromptAssistant} from './studio-prompt-assistant'
import {StudioAudioComposer} from './studio-audio-composer'
import {useCanvasComposerModel} from '@/hooks/studio/use-canvas-composer-model'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {StudioComposerFrame} from './studio-composer-frame'
import {StudioModelPicker} from './studio-model-picker'
import {resolveComposerGenSceneCode as resolveStudioComposerGenSceneCode} from '@/utils/studio/composer-default-model'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {
    useCanvasModelsByFunc as useStudioCanvasModelsByFunc,
    useModels as useStudioModels
} from '@/hooks/studio/use-catalog'
import {StudioTextTools} from './studio-text-tools'
import {StudioComposerChip} from './studio-composer-chip'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {AspectRatioShape} from '@/components/share/picker/aspect-ratio-picker-popover'
import {
    isEmptyAspectNode as isStudioEmptyAspectNode,
    mediaNodeDimensions as studioMediaNodeDimensions
} from '@/utils/studio/node-lod'
import {parseGenerationAspectRatio} from '@/utils/studio/image-node'

const textLayoutRatios = ['1:1', '16:9', '9:16', '4:3', '3:4'].map((label) => ({
    key: label,
    label,
    icon: <AspectRatioShape value={label} />,
    ...studioMediaNodeDimensions(parseGenerationAspectRatio(label)!)
}))

export function StudioSimpleComposer({node}: {node: StudioCanvasNode}) {
    return node.data.kind === 'voice' ? <StudioAudioComposer node={node} /> : <StudioSimpleTextComposer node={node} />
}

function StudioSimpleTextComposer({node: original}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    const canvasRuntime = useCanvasProjectRuntime()
    const describingImage = original.data.kind === 'text' && Boolean(original.data.imageDescribe)
    const ordinaryModels = useStudioModels('text', {
        enabled: Boolean(canvasRuntime && original.data.kind === 'text' && !describingImage),
        canvas: Boolean(canvasRuntime)
    })
    const describeModels = useStudioCanvasModelsByFunc(
        'canvas.text.image_describe',
        String(canvasRuntime?.project?.projectId || ''),
        Boolean(canvasRuntime && describingImage)
    )
    const textModels = describingImage ? describeModels : ordinaryModels
    const {node, commit: commitModel} = useCanvasComposerModel(original, textModels.data, {
        enabled: Boolean(canvasRuntime && original.data.kind === 'text'),
        loading: textModels.loading,
        preferredModelCode: textModels.defaultModelCode
    })
    const updateNodeData = useStudioUiStore((state) => state.updateNodeData)
    const canGenerateText = original.data.kind === 'text' && Boolean(canvasRuntime)
    const studioMode = useStudioUiStore((state) => state.canvasMode)
    const showLayoutRatio =
        studioMode === 'free' &&
        original.data.kind === 'text' &&
        !describingImage &&
        isStudioEmptyAspectNode(original.data)
    const activeLayoutRatio = textLayoutRatios.find(
        ({width, height}) => width === original.data.displayWidth && height === original.data.displayHeight
    )
    const layoutRatioDisabled =
        Boolean(
            canvasRuntime &&
            (!canvasRuntime.canEdit ||
                !canvasRuntime.canMutate ||
                canvasRuntime.nodeEditLockOwner(node.id) ||
                canvasRuntime.isNodeBusy(node.id))
        ) ||
        original.data.status === 'queued' ||
        original.data.status === 'generating'
    return (
        <StudioComposerFrame
            node={node}
            pricingModel={
                canGenerateText ? textModels.data.find((model) => model.modelCode === node.data.model) : undefined
            }
            pricingLoading={canGenerateText && textModels.loading}
            topRight={
                canGenerateText ? (
                    <StudioPromptAssistant
                        nodeId={node.id}
                        mediaKind="text"
                        prompt={node.data.prompt}
                        onApply={(prompt) => updateNodeData(node.id, {prompt})}
                    />
                ) : undefined
            }
            showCredits={canGenerateText}
            topLeft={
                canGenerateText && canvasRuntime && !describingImage ? (
                    <>
                        <StudioTextTools nodeId={node.id} runtime={canvasRuntime} />
                    </>
                ) : undefined
            }
            placeholder={translate('components.studio.composer.studio.simple.composer.31de040a')}
            onSubmit={
                canGenerateText
                    ? (prompt) => {
                          commitModel()
                          return canvasRuntime!.generateNode('text', node.id, prompt)
                      }
                    : undefined
            }
            submitDisabledReason={
                canvasRuntime && !canvasRuntime.canEdit
                    ? translate('components.studio.composer.studio.simple.composer.1ec4b019')
                    : canvasRuntime && !canvasRuntime.canUseFeature('canvas.generate')
                      ? translate('components.studio.composer.studio.simple.composer.ee5e93f1')
                      : canvasRuntime && canvasRuntime.isNodeBusy(node.id)
                        ? translate('components.studio.composer.studio.simple.composer.0111368f')
                        : canGenerateText && textModels.loading
                          ? translate('components.studio.composer.studio.simple.composer.dbe68c82')
                          : canGenerateText && !textModels.data.length
                            ? translate('components.studio.composer.studio.simple.composer.14a7cadc')
                            : canGenerateText && !textModels.data.some((model) => model.modelCode === node.data.model)
                              ? translate('components.studio.composer.studio.simple.composer.59866ff0')
                              : null
            }
            bottomLeft={
                <>
                    <StudioModelPicker
                        value={node.data.model}
                        mediaKind={original.data.kind === 'text' ? 'text' : node.data.mediaKind}
                        sceneCode={resolveStudioComposerGenSceneCode(node.data)}
                        options={canGenerateText ? textModels.data : undefined}
                        optionsLoading={canGenerateText && textModels.loading}
                        optionsError={canGenerateText ? textModels.error : undefined}
                        optionsReload={canGenerateText && !describingImage ? ordinaryModels.reload : undefined}
                        syncDefaults={!canvasRuntime}
                        preserveInvalidSelection={Boolean(canvasRuntime)}
                        selectedModelMeta={{
                            modelName: node.data.modelName,
                            isFree: node.data.modelIsFree,
                            costCredits: node.data.modelCostCredits
                        }}
                        onChange={(model, item) =>
                            updateNodeData(node.id, {
                                model,
                                modelName: item.modelName,
                                modelCostCredits: item.costCredits,
                                modelIsFree: item.isFree
                            })
                        }
                    />
                    {showLayoutRatio && (
                        <StudioCanvasTooltip
                            title={
                                layoutRatioDisabled
                                    ? translate('components.studio.composer.studio.simple.composer.c487c343')
                                    : translate('components.studio.composer.studio.simple.composer.93cf6789')
                            }
                        >
                            <span>
                                <StudioCanvasDropdownPopover
                                    nodePlacement
                                    ariaLabel={translate('components.studio.composer.studio.simple.composer.12f4726f')}
                                    activeKey={activeLayoutRatio?.key}
                                    items={textLayoutRatios}
                                    trigger={
                                        <StudioComposerChip
                                            label={
                                                activeLayoutRatio?.label ??
                                                translate('components.studio.composer.studio.simple.composer.23b5cb54')
                                            }
                                            aria-label={translate(
                                                'components.studio.composer.studio.simple.composer.12f4726f'
                                            )}
                                            disabled={layoutRatioDisabled}
                                        />
                                    }
                                    onSelect={(key) => {
                                        const ratio = textLayoutRatios.find((item) => item.key === key)
                                        const latest = useStudioUiStore
                                            .getState()
                                            .nodes.find((item) => item.id === node.id)?.data
                                        if (
                                            !ratio ||
                                            !latest ||
                                            !isStudioEmptyAspectNode(latest) ||
                                            layoutRatioDisabled ||
                                            (latest.displayWidth === ratio.width &&
                                                latest.displayHeight === ratio.height)
                                        )
                                            return
                                        updateNodeData(node.id, {
                                            displayWidth: ratio.width,
                                            displayHeight: ratio.height
                                        })
                                    }}
                                />
                            </span>
                        </StudioCanvasTooltip>
                    )}
                </>
            }
        />
    )
}
