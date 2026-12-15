'use client'

import { StudioCanvasPopover } from '@/components/studio/canvas/studio-canvas-popover'
import { RobotOutlined } from '@ant-design/icons'
import { StudioChromeIcon } from '../theme/studio-chrome-icon'
import { useStudioAgents, useStudioModels } from '@/hooks/studio/use-studio-catalog'
import { useStudioUiStore } from '@/stores/studio-ui'
import type { StudioCanvasNode } from '@/types/studio'
import { StudioComposerChip } from './studio-composer-chip'
import { StudioComposerFrame } from './studio-composer-frame'
import { StudioModelPicker } from './studio-model-picker'
import { StudioStoryboardScriptEntrances } from './studio-storyboard-script-entrances'
import { resolveStudioComposerGenSceneCode, resolveStudioComposerModelFromNode } from '@/utils/studio/studio-composer-default-model'
import { getStudioComposerPopupContainer } from '@/utils/studio/studio-composer-popup-container'
import { useCanvasProjectRuntime } from '@/components/studio/free/canvas-project-runtime-context'

export function StudioScriptComposer({ node }: { node: StudioCanvasNode }) {
  const canvasRuntime = useCanvasProjectRuntime()
  const updateNodeData = useStudioUiStore((state) => state.updateNodeData)
  const { data: agents, loading: agentsLoading, error: agentsError } = useStudioAgents()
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
            onChange={(model, item) => updateNodeData(node.id, { model, modelName: item.modelName, modelCostCredits: item.costCredits, modelIsFree: item.isFree })}
          />
          <StudioCanvasPopover
            trigger="click"
            nodePlacement
            arrow={false}
            getPopupContainer={getStudioComposerPopupContainer}
            classNames={{ root: 'studio-composer-popover studio-composer-popover--canvas' }}
            content={(
              <div className="studio-composer-menu">
                {agentsLoading ? <span>正在读取可用智能体…</span> : null}
                {!agentsLoading && agentsError ? <span>{agentsError}</span> : null}
                {!agentsLoading && !agentsError && !agents.length ? <span>暂无可用智能体</span> : null}
                {agents.map((agent) => (
                  <button
                    key={agent.agentCode}
                    type="button"
                    onClick={() => updateNodeData(node.id, {
                      composerAgentCode: agent.agentCode,
                      composerAgentName: agent.name
                    })}
                  >
                    {agent.name}
                  </button>
                ))}
              </div>
            )}
          >
            <StudioComposerChip icon={<StudioChromeIcon name="agentChat" fallback={<RobotOutlined />} />} label={activeAgent?.name ?? node.data.composerAgentName ?? '智能体'} />
          </StudioCanvasPopover>
        </>
      }
    />
  )
}
