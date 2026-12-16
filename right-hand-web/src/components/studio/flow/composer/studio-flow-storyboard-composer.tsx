'use client'

import {useTranslation} from '@/locales'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import {useStudioFlowStoryboardImageActions} from '@/hooks/studio/use-flow-storyboard-image-actions'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {useCreationStore} from '@/stores/canvas/creation'
import {App} from 'antd'
import {StudioComposerFrame} from '@/components/studio/composer/studio-composer-frame'
import {StudioModelPicker} from '@/components/studio/composer/studio-model-picker'
import {StudioParamsPopover} from '@/components/studio/composer/studio-params-popover'
import {skipsStoryboardImageGeneration} from '@/utils/creation-mode-ui-rules'
import {userStoryboardUpdate} from '@/utils/business-api'
import {isFlowStoryboardStillNode as isStudioFlowStoryboardStillNode} from '@/utils/studio/flow-storyboard-media'
import {resolveComposerGenSceneCode as resolveStudioComposerGenSceneCode} from '@/utils/studio/composer-default-model'
import {useStudioFlowRuntime} from '../studio-flow-runtime-provider'
import {StudioComposerChip} from '@/components/studio/composer/studio-composer-chip'
import {StudioFlowComposerHeader} from './studio-flow-composer-shared'
import {runRequestSingleFlight as runStudioRequestSingleFlight} from '@/utils/studio/request-single-flight'
import {isLocalStudioFlowBinding, replaceLocalStoryboardScript} from '@/utils/studio/flow-local-draft'

export function StudioFlowStoryboardComposer({node}: {node: StudioCanvasNode}) {
    if (isStudioFlowStoryboardStillNode(node.data)) {
        return <StudioFlowStoryboardImageComposer node={node} />
    }
    return <StudioFlowStoryboardScriptComposer node={node} />
}

function StudioFlowStoryboardScriptComposer({node}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    const {message} = App.useApp()
    const updateNodeData = useStudioUiStore((state) => state.updateNodeData)
    const runtime = useStudioFlowRuntime()
    const creationMode = useCreationStore((state) => state.formData.globalSetting.creationMode)
    const skipImage = skipsStoryboardImageGeneration(creationMode)
    const localOnly = isLocalStudioFlowBinding(node.data.flowBinding)

    const saveScript = async (prompt: string) => {
        if (localOnly) {
            updateNodeData(
                node.id,
                {
                    prompt,
                    resultSummary: prompt,
                    status: 'success'
                },
                true
            )
            const store = useCreationStore.getState()
            const panels = replaceLocalStoryboardScript(
                store.formData.storyboardScript.panels,
                node.data.storyboardId,
                prompt
            )
            store.updateFormData({
                storyboardScript: {...store.formData.storyboardScript, panels}
            })
            message.success(translate('components.studio.flow.composer.studio.flow.storyboard.composer.eff655b9'))
            return true
        }
        const storyboardId = Number(node.data.flowBinding?.serverId ?? node.data.storyboardId)
        if (!Number.isFinite(storyboardId) || storyboardId <= 0) {
            message.warning(translate('components.studio.flow.composer.studio.flow.storyboard.composer.418d2c0d'))
            return false
        }
        const scopeKey = useStudioUiStore.getState().scopeKey
        return runStudioRequestSingleFlight(`${scopeKey}:${node.id}:save-storyboard-script`, async () => {
            try {
                await userStoryboardUpdate({id: storyboardId, storyScript: prompt})
                updateNodeData(
                    node.id,
                    {
                        prompt,
                        resultSummary: prompt,
                        status: 'success'
                    },
                    true
                )
                const store = useCreationStore.getState()
                const panels = store.formData.storyboardScript.panels.map((panel) =>
                    Number(panel.id) === storyboardId ? {...panel, scriptContent: prompt} : panel
                )
                store.updateFormData({
                    storyboardScript: {...store.formData.storyboardScript, panels}
                })
                await runtime?.refresh({taskIntent: 'read'})
                message.success(translate('components.studio.flow.composer.studio.flow.storyboard.composer.3841a861'))
                return true
            } catch (error) {
                message.error(
                    error instanceof Error
                        ? error.message
                        : translate('components.studio.flow.composer.studio.flow.storyboard.composer.25c50612')
                )
                return false
            }
        })
    }

    return (
        <div className="studio-flow-composer nodrag nowheel">
            <StudioFlowComposerHeader
                node={node}
                subtitle={
                    localOnly
                        ? translate('components.studio.flow.composer.studio.flow.storyboard.composer.c7e7e0b0')
                        : skipImage
                          ? translate('components.studio.flow.composer.studio.flow.storyboard.composer.bf07f051')
                          : translate('components.studio.flow.composer.studio.flow.storyboard.composer.d764ae01')
                }
            />
            <StudioComposerFrame
                node={node}
                placeholder={translate('components.studio.flow.composer.studio.flow.storyboard.composer.465bdf87')}
                submitDisabledReason={null}
                onSubmit={saveScript}
            />
        </div>
    )
}

function StudioFlowStoryboardImageComposer({node}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    const updateNodeData = useStudioUiStore((state) => state.updateNodeData)
    const actions = useStudioFlowStoryboardImageActions(node)
    const sceneCode = resolveStudioComposerGenSceneCode(node.data)

    return (
        <div className="studio-flow-composer nodrag nowheel">
            <StudioFlowComposerHeader
                node={node}
                subtitle={translate('components.studio.flow.composer.studio.flow.storyboard.composer.d292d4b2')}
            />
            <StudioComposerFrame
                node={node}
                placeholder={translate('components.studio.flow.composer.studio.flow.storyboard.composer.935a99f3')}
                submitDisabledReason={actions.submitDisabledReason}
                resolveBillingRequest={actions.resolveBillingRequest}
                onSubmit={actions.regenerate}
                bottomLeft={
                    <>
                        <StudioModelPicker
                            value={node.data.model}
                            mediaKind="image"
                            sceneCode={sceneCode}
                            options={actions.storyboardModels}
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
                            modelOptions={actions.storyboardModels}
                            onChange={(generationOptions) => updateNodeData(node.id, {generationOptions})}
                        />
                        <StudioComposerChip
                            label={
                                node.data.mediaUrl
                                    ? translate(
                                          'components.studio.flow.composer.studio.flow.storyboard.composer.eb89340d'
                                      )
                                    : translate(
                                          'components.studio.flow.composer.studio.flow.storyboard.composer.d445acb5'
                                      )
                            }
                            arrow={false}
                            disabled={Boolean(actions.submitDisabledReason)}
                            title={actions.submitDisabledReason ?? undefined}
                            onClick={() => void actions.regenerate(node.data.prompt)}
                        />
                    </>
                }
            />
        </div>
    )
}
