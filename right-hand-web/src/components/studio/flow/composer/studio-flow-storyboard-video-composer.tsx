'use client'

import type { StudioCanvasNode } from '@/types/studio'
import { useStudioFlowStoryboardVideoActions } from '@/hooks/studio/use-studio-flow-storyboard-video-actions'
import { useCreationStore } from '@/stores/creation'
import { useStudioUiStore } from '@/stores/studio-ui'
import { StudioComposerFrame } from '@/components/studio/composer/studio-composer-frame'
import { StudioModelPicker } from '@/components/studio/composer/studio-model-picker'
import { StudioParamsPopover } from '@/components/studio/composer/studio-params-popover'
import { resolveStudioComposerGenSceneCode } from '@/utils/studio/studio-composer-default-model'
import { useStudioStoryboardRecommendedDuration } from '@/hooks/studio/use-studio-storyboard-recommended-duration'
import { StudioFlowComposerHeader } from './studio-flow-composer-shared'

export function StudioFlowStoryboardVideoComposer({ node }: { node: StudioCanvasNode }) {
  const updateNodeData = useStudioUiStore((state) => state.updateNodeData)
  const creationMode = useCreationStore((state) => state.formData.globalSetting.creationMode)
  const actions = useStudioFlowStoryboardVideoActions(node)
  const sceneCode = resolveStudioComposerGenSceneCode(node.data, creationMode)
  const recommendedDurationSeconds = useStudioStoryboardRecommendedDuration(node)

  return (
    <div className="studio-flow-composer nodrag nowheel">
      <StudioFlowComposerHeader node={node} subtitle="分镜视频 · 选中后直接生成，不经 AI 编辑" />
      <StudioComposerFrame
        node={node}
        placeholder="描述镜头运动、节奏与画面变化，Enter 生成视频"
        submitDisabledReason={actions.submitDisabledReason}
        resolveBillingRequest={actions.resolveBillingRequest}
        onSubmit={actions.generate}
        bottomLeft={(
          <>
            <StudioModelPicker
              value={node.data.model}
              mediaKind="video"
              sceneCode={sceneCode}
              options={actions.models}
              onChange={(model, item) => updateNodeData(node.id, {
                model,
                modelName: item.modelName,
                modelCostCredits: item.costCredits,
                modelIsFree: item.isFree
              })}
            />
            <StudioParamsPopover
              mode="video"
              value={node.data.generationOptions ?? {}}
              modelCode={node.data.model}
              mediaKind="video"
              sceneCode={sceneCode}
              modelOptions={actions.models}
              recommendedDurationSeconds={recommendedDurationSeconds}
              onChange={(generationOptions) => updateNodeData(node.id, { generationOptions })}
            />
          </>
        )}
      />
    </div>
  )
}
