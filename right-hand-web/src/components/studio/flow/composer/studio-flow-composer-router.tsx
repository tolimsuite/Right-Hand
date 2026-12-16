'use client'

import type {CanvasNode as StudioCanvasNode} from '@/types'
import {StudioFlowDubbingComposer} from './studio-flow-dubbing-composer'
import {StudioFlowGlobalSettingComposer} from './studio-flow-global-setting-composer'
import {StudioFlowPreviewComposer} from './studio-flow-preview-composer'
import {StudioFlowRpsAssetComposer} from './studio-flow-rps-asset-composer'
import {StudioFlowStepComposer} from './studio-flow-step-composer'
import {StudioFlowStoryScriptComposer} from './studio-flow-story-script-composer'
import {StudioFlowStoryboardComposer} from './studio-flow-storyboard-composer'
import {StudioFlowStoryboardVideoComposer} from './studio-flow-storyboard-video-composer'

export function StudioFlowComposerRouter({node}: {node: StudioCanvasNode}) {
    const binding = node.data.flowBinding
    if (!binding) return null

    if (binding.role === 'step') {
        if (binding.step === 'global-setting') return <StudioFlowGlobalSettingComposer node={node} />
        if (binding.step === 'story-script') return <StudioFlowStoryScriptComposer node={node} />
        if (binding.step === 'preview') return <StudioFlowPreviewComposer node={node} />
        return <StudioFlowStepComposer node={node} step={binding.step} />
    }

    switch (binding.entityType) {
        case 'story_script':
            return <StudioFlowStoryScriptComposer node={node} />
        case 'rps_asset':
            return <StudioFlowRpsAssetComposer node={node} />
        case 'storyboard':
            return <StudioFlowStoryboardComposer node={node} />
        case 'storyboard_video':
            return <StudioFlowStoryboardVideoComposer node={node} />
        case 'dubbing':
            return <StudioFlowDubbingComposer node={node} />
        case 'preview':
            return <StudioFlowPreviewComposer node={node} />
        default:
            return <StudioFlowStepComposer node={node} step={binding.step} />
    }
}
