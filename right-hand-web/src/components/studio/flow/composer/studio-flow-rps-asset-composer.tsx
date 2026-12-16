'use client'

import {useTranslation} from '@/locales'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import {useStudioFlowRpsAssetActions} from '@/hooks/studio/use-flow-rps-asset-actions'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {StudioComposerFrame} from '@/components/studio/composer/studio-composer-frame'
import {StudioModelPicker} from '@/components/studio/composer/studio-model-picker'
import {StudioParamsPopover} from '@/components/studio/composer/studio-params-popover'
import {resolveComposerGenSceneCode as resolveStudioComposerGenSceneCode} from '@/utils/studio/composer-default-model'
import {StudioFlowComposerHeader} from './studio-flow-composer-shared'

export function StudioFlowRpsAssetComposer({node}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    const updateNodeData = useStudioUiStore((state) => state.updateNodeData)
    const actions = useStudioFlowRpsAssetActions(node)
    const assetType = node.data.flowBinding?.assetType
    const sceneCode = resolveStudioComposerGenSceneCode(node.data)

    return (
        <div className="studio-flow-composer nodrag nowheel">
            <StudioFlowComposerHeader
                node={node}
                subtitle={
                    assetType
                        ? translate('components.studio.flow.composer.studio.flow.rps.asset.composer.4f18573e', {
                              p0: assetType ?? ''
                          })
                        : translate('components.studio.flow.composer.studio.flow.rps.asset.composer.87108ca8')
                }
            />
            <StudioComposerFrame
                node={node}
                placeholder={translate('components.studio.flow.composer.studio.flow.rps.asset.composer.829bd9b3')}
                submitDisabledReason={actions.submitDisabledReason}
                resolveBillingRequest={actions.resolveBillingRequest}
                onSubmit={actions.generate}
                bottomLeft={
                    <>
                        <StudioModelPicker
                            value={node.data.model}
                            mediaKind="image"
                            sceneCode={sceneCode}
                            options={actions.models}
                            onChange={(model, item) =>
                                updateNodeData(node.id, {
                                    model,
                                    modelName: item.modelName,
                                    modelCostCredits: item.costCredits,
                                    modelIsFree: item.isFree
                                })
                            }
                        />
                        <StudioParamsPopover
                            mode="image"
                            value={node.data.generationOptions ?? {}}
                            modelCode={node.data.model}
                            mediaKind="image"
                            sceneCode={sceneCode}
                            modelOptions={actions.models}
                            onChange={(generationOptions) => updateNodeData(node.id, {generationOptions})}
                        />
                    </>
                }
            />
        </div>
    )
}
