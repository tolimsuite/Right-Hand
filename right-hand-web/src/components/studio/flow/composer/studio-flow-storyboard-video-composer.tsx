'use client'

import {useTranslation} from '@/locales'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import {useStudioFlowStoryboardVideoActions} from '@/hooks/studio/use-flow-storyboard-video-actions'
import {useCreationStore} from '@/stores/canvas/creation'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {StudioComposerFrame} from '@/components/studio/composer/studio-composer-frame'
import {StudioModelPicker} from '@/components/studio/composer/studio-model-picker'
import {StudioParamsPopover} from '@/components/studio/composer/studio-params-popover'
import {resolveComposerGenSceneCode as resolveStudioComposerGenSceneCode} from '@/utils/studio/composer-default-model'
import {useStudioStoryboardRecommendedDuration} from '@/hooks/studio/use-storyboard-recommended-duration'
import {StudioFlowComposerHeader} from './studio-flow-composer-shared'

export function StudioFlowStoryboardVideoComposer({node}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    const updateNodeData = useStudioUiStore((state) => state.updateNodeData)
    const creationMode = useCreationStore((state) => state.formData.globalSetting.creationMode)
    const actions = useStudioFlowStoryboardVideoActions(node)
    const sceneCode = resolveStudioComposerGenSceneCode(node.data, creationMode)
    const recommendedDurationSeconds = useStudioStoryboardRecommendedDuration(node)

    return (
        <div className="studio-flow-composer nodrag nowheel">
            <StudioFlowComposerHeader
                node={node}
                subtitle={translate('components.studio.flow.composer.studio.flow.storyboard.video.composer.080f8754')}
            />
            <StudioComposerFrame
                node={node}
                placeholder={translate(
                    'components.studio.flow.composer.studio.flow.storyboard.video.composer.c864b117'
                )}
                submitDisabledReason={actions.submitDisabledReason}
                resolveBillingRequest={actions.resolveBillingRequest}
                onSubmit={actions.generate}
                bottomLeft={
                    <>
                        <StudioModelPicker
                            value={node.data.model}
                            mediaKind="video"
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
                            mode="video"
                            value={node.data.generationOptions ?? {}}
                            modelCode={node.data.model}
                            mediaKind="video"
                            sceneCode={sceneCode}
                            modelOptions={actions.models}
                            recommendedDurationSeconds={recommendedDurationSeconds}
                            onChange={(generationOptions) => updateNodeData(node.id, {generationOptions})}
                        />
                    </>
                }
            />
        </div>
    )
}
