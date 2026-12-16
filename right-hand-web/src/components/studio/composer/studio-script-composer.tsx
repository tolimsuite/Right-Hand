'use client'

import {useTranslation} from '@/locales'
import {CanvasPopover as StudioCanvasPopover} from '@/components/canvas/chrome/canvas-popover'
import {RobotOutlined} from '@ant-design/icons'
import {StudioChromeIcon} from '../theme/studio-chrome-icon'
import {useAgents as useStudioAgents, useModels as useStudioModels} from '@/hooks/studio/use-catalog'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import {StudioComposerChip} from './studio-composer-chip'
import {StudioComposerFrame} from './studio-composer-frame'
import {StudioModelPicker} from './studio-model-picker'
import {StudioStoryboardScriptEntrances} from './studio-storyboard-script-entrances'
import {
    resolveComposerGenSceneCode as resolveStudioComposerGenSceneCode,
    resolveComposerModelFromNode as resolveStudioComposerModelFromNode
} from '@/utils/studio/composer-default-model'
import {getComposerPopupContainer as getStudioComposerPopupContainer} from '@/utils/studio/composer-popup-container'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'

export function StudioScriptComposer({node}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    const canvasRuntime = useCanvasProjectRuntime()
    const updateNodeData = useStudioUiStore((state) => state.updateNodeData)
    const {data: agents, loading: agentsLoading, error: agentsError} = useStudioAgents()
    const textModels = useStudioModels('text', {
        enabled: Boolean(canvasRuntime),
        canvas: Boolean(canvasRuntime)
    })
    const activeAgent = agents.find((agent) => agent.agentCode === node.data.composerAgentCode)
    return (
        <StudioComposerFrame
            node={node}
            pricingModel={canvasRuntime ? resolveStudioComposerModelFromNode(textModels.data, node) : undefined}
            topLeft={<StudioStoryboardScriptEntrances node={node} />}
            bottomLeft={
                <>
                    <StudioModelPicker
                        value={node.data.model}
                        mediaKind="text"
                        sceneCode={resolveStudioComposerGenSceneCode(node.data)}
                        options={canvasRuntime ? textModels.data : undefined}
                        onChange={(model, item) =>
                            updateNodeData(node.id, {
                                model,
                                modelName: item.modelName,
                                modelCostCredits: item.costCredits,
                                modelIsFree: item.isFree
                            })
                        }
                    />
                    <StudioCanvasPopover
                        trigger="click"
                        nodePlacement
                        arrow={false}
                        getPopupContainer={getStudioComposerPopupContainer}
                        classNames={{root: 'studio-composer-popover studio-composer-popover--canvas'}}
                        content={
                            <div className="studio-composer-menu">
                                {agentsLoading ? (
                                    <span>
                                        {translate('components.studio.composer.studio.script.composer.947b8859')}
                                    </span>
                                ) : null}
                                {!agentsLoading && agentsError ? <span>{agentsError}</span> : null}
                                {!agentsLoading && !agentsError && !agents.length ? (
                                    <span>
                                        {translate('components.studio.composer.studio.script.composer.849fca95')}
                                    </span>
                                ) : null}
                                {agents.map((agent) => (
                                    <button
                                        key={agent.agentCode}
                                        type="button"
                                        onClick={() =>
                                            updateNodeData(node.id, {
                                                composerAgentCode: agent.agentCode,
                                                composerAgentName: agent.name
                                            })
                                        }
                                    >
                                        {agent.name}
                                    </button>
                                ))}
                            </div>
                        }
                    >
                        <StudioComposerChip
                            icon={<StudioChromeIcon name="agentChat" fallback={<RobotOutlined />} />}
                            label={
                                activeAgent?.name ??
                                node.data.composerAgentName ??
                                translate('components.studio.composer.studio.script.composer.45f4b94d')
                            }
                        />
                    </StudioCanvasPopover>
                </>
            }
        />
    )
}
