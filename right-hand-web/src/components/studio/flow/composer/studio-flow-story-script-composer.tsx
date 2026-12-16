'use client'

import {useTranslation} from '@/locales'
import {useCallback, useEffect} from 'react'
import {App} from 'antd'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import {useCreationStore} from '@/stores/canvas/creation'
import {useStudioFlowRuntime} from '@/components/studio/flow/studio-flow-runtime-provider'
import {StudioComposerFrame} from '@/components/studio/composer/studio-composer-frame'
import {getRouteLikeSnapshot} from '@/hooks/use-route-like'
import {
    flushStoryScriptAutoSave,
    queueStoryScriptAutoSave,
    type StoryScriptFlushResult
} from '@/utils/story-script-persistence'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {StudioFlowComposerHeader} from './studio-flow-composer-shared'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {isLocalStudioFlowBinding} from '@/utils/studio/flow-local-draft'

export function StudioFlowStoryScriptComposer({node}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    const {message} = App.useApp()
    const runtime = useStudioFlowRuntime()
    const updateNodeData = useStudioUiStore((state) => state.updateNodeData)
    const localOnly = isLocalStudioFlowBinding(node.data.flowBinding)

    const flushScript = useCallback(async (): Promise<StoryScriptFlushResult> => {
        if (localOnly) return 'clean'
        const ctx = await resolveStoryScriptSaveContext(useCreationStore.getState(), getRouteLikeSnapshot())
        if (!ctx) return 'error'
        const content =
            useStudioUiStore.getState().nodes.find((item) => item.id === node.id)?.data.prompt ?? node.data.prompt
        queueStoryScriptAutoSave(ctx, content)
        return flushStoryScriptAutoSave(ctx)
    }, [localOnly, node.data.prompt, node.id])

    useEffect(() => {
        if (localOnly) return
        runtime?.registerStoryScriptFlush(flushScript)
        return () => runtime?.registerStoryScriptFlush(null)
    }, [flushScript, localOnly, runtime])

    const saveScript = async (prompt: string) => {
        updateNodeData(node.id, {prompt, resultSummary: prompt.slice(0, 180)})
        useCreationStore.getState().updateFormData({
            storyScript: {...useCreationStore.getState().formData.storyScript, content: prompt}
        })
        if (localOnly) {
            message.success(translate('components.studio.flow.composer.studio.flow.story.script.composer.8e2fb779'))
            return
        }
        const result = await flushScript()
        if (result === 'saved')
            message.success(translate('components.studio.flow.composer.studio.flow.story.script.composer.1dd6f9f2'))
        else if (result === 'clean')
            message.success(translate('components.studio.flow.composer.studio.flow.story.script.composer.a0f03da1'))
        else if (result === 'conflict')
            message.error(translate('components.studio.flow.composer.studio.flow.story.script.composer.1f694305'))
        else message.error(translate('components.studio.flow.composer.studio.flow.story.script.composer.f953e12c'))
    }

    return (
        <div className="studio-flow-composer nodrag nowheel">
            <StudioFlowComposerHeader
                node={node}
                subtitle={
                    localOnly
                        ? translate('components.studio.flow.composer.studio.flow.story.script.composer.edf87eec')
                        : translate('components.studio.flow.composer.studio.flow.story.script.composer.3e77b8a5')
                }
            />
            <StudioComposerFrame
                node={node}
                placeholder={
                    localOnly
                        ? translate('components.studio.flow.composer.studio.flow.story.script.composer.bca050e8')
                        : translate('components.studio.flow.composer.studio.flow.story.script.composer.0a783506')
                }
                onSubmit={saveScript}
            />
        </div>
    )
}
