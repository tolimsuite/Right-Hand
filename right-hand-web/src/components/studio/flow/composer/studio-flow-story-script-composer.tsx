'use client'

import { useCallback, useEffect } from 'react'
import { App } from 'antd'
import type { CanvasNode as StudioCanvasNode } from "@/types"
import { useCreationStore } from "@/stores/canvas/creation"
import { useStudioFlowRuntime } from '@/components/studio/flow/studio-flow-runtime-provider'
import { StudioComposerFrame } from '@/components/studio/composer/studio-composer-frame'
import { getRouteLikeSnapshot } from '@/hooks/use-route-like'
import { flushStoryScriptAutoSave, queueStoryScriptAutoSave, type StoryScriptFlushResult } from "@/utils/story-script-persistence"
import { resolveStoryScriptSaveContext } from '@/utils/story-script-save-context'
import { StudioFlowComposerHeader } from './studio-flow-composer-shared'
import { useUiStore as useStudioUiStore } from "@/stores/canvas/ui"
import { isLocalStudioFlowBinding } from '@/utils/studio/flow-local-draft'

export function StudioFlowStoryScriptComposer({ node }: { node: StudioCanvasNode }) {
  const { message } = App.useApp()
  const runtime = useStudioFlowRuntime()
  const updateNodeData = useStudioUiStore((state) => state.updateNodeData)
  const localOnly = isLocalStudioFlowBinding(node.data.flowBinding)

  const flushScript = useCallback(async (): Promise<StoryScriptFlushResult> => {
    if (localOnly) return 'clean'
    const ctx = await resolveStoryScriptSaveContext(useCreationStore.getState(), getRouteLikeSnapshot())
    if (!ctx) return 'error'
    const content = useStudioUiStore.getState().nodes.find((item) => item.id === node.id)?.data.prompt ?? node.data.prompt
    queueStoryScriptAutoSave(ctx, content)
    return flushStoryScriptAutoSave(ctx)
  }, [localOnly, node.data.prompt, node.id])

  useEffect(() => {
    if (localOnly) return
    runtime?.registerStoryScriptFlush(flushScript)
    return () => runtime?.registerStoryScriptFlush(null)
  }, [flushScript, localOnly, runtime])

  const saveScript = async (prompt: string) => {
    updateNodeData(node.id, { prompt, resultSummary: prompt.slice(0, 180) })
    useCreationStore.getState().updateFormData({
      storyScript: { ...useCreationStore.getState().formData.storyScript, content: prompt }
    })
    if (localOnly) {
      message.success('剧本已保存到本地工作区')
      return
    }
    const result = await flushScript()
    if (result === 'saved') message.success('剧本已保存')
    else if (result === 'clean') message.success('剧本无变更')
    else if (result === 'conflict') message.error('剧本与服务端冲突，请点击节点查看并处理')
    else message.error('剧本保存失败')
  }

  return (
    <div className="studio-flow-composer nodrag nowheel">
      <StudioFlowComposerHeader
        node={node}
        subtitle={localOnly ? '故事剧本 · 本地工作区' : '故事剧本 · 服务端同步'}
      />
      <StudioComposerFrame
        node={node}
        placeholder={localOnly
          ? '在此编辑剧本正文，Enter 保存到本地工作区'
          : '在此编辑剧本正文，Enter 保存到服务端'}
        onSubmit={saveScript}
      />
    </div>
  )
}
