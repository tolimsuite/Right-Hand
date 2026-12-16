'use client'

import {useTranslation} from '@/locales'
import {useMemo} from 'react'
import {Tag} from 'antd'
import type {CanvasNode as StudioCanvasNode, FlowStep as StudioFlowStep} from '@/types'
import {useCreationStore} from '@/stores/canvas/creation'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {StudioComposerFrame} from '@/components/studio/composer/studio-composer-frame'
import {selectFlowStepNode as selectStudioFlowStepNode} from '@/utils/studio/flow-node-selection'
import {StudioFlowComposerHeader} from './studio-flow-composer-shared'

const STEP_HINT_KEYS: Record<StudioFlowStep, string> = {
    'global-setting': 'components.studio.flow.composer.studio.flow.step.composer.d04b5603',
    'story-script': 'components.studio.flow.composer.studio.flow.step.composer.62b5b296',
    'scene-character': 'components.studio.flow.composer.studio.flow.step.composer.88aa6af9',
    'storyboard-script': 'components.studio.flow.composer.studio.flow.step.composer.fe65f495',
    'storyboard-video': 'components.studio.flow.composer.studio.flow.step.composer.dd84ad78',
    dubbing: 'components.studio.flow.composer.studio.flow.step.composer.ca9e2ab1',
    preview: 'components.studio.flow.composer.studio.flow.step.composer.059c6329'
}

export function StudioFlowStepComposer({node, step}: {node: StudioCanvasNode; step: StudioFlowStep}) {
    const translate = useTranslation()
    const nodes = useStudioUiStore((state) => state.nodes)
    const panels = useCreationStore((state) => state.formData.storyboardScript.panels)
    const stats = useMemo(() => {
        const items = nodes.filter(
            (item) => item.data.flowBinding?.role === 'item' && item.data.flowBinding.step === step
        )
        const success = items.filter((item) => item.data.status === 'success').length
        return {total: items.length, success}
    }, [nodes, step])

    const extraTags =
        step === 'storyboard-script'
            ? [
                  translate('components.studio.flow.composer.studio.flow.step.composer.aba3a0fc', {
                      p0: panels.length ?? ''
                  })
              ]
            : step === 'scene-character'
              ? [
                    translate('components.studio.flow.composer.studio.flow.step.composer.53582874', {
                        p0: stats.success ?? '',
                        p1: (stats.total || stats.total) ?? ''
                    })
                ]
              : [
                    translate('components.studio.flow.composer.studio.flow.step.composer.cf78569c', {
                        p0: stats.success ?? '',
                        p1: (stats.total || 0) ?? ''
                    })
                ]

    return (
        <div className="studio-flow-composer nodrag nowheel">
            <StudioFlowComposerHeader node={node} subtitle={translate(STEP_HINT_KEYS[step])} />
            <div className="studio-flow-composer__parameters">
                {extraTags.map((item) => (
                    <Tag key={item}>{item}</Tag>
                ))}
            </div>
            <StudioComposerFrame
                node={node}
                readOnly
                showSend={false}
                placeholder={translate('components.studio.flow.composer.studio.flow.step.composer.33afe0ae', {
                    p0: node.data.title ?? ''
                })}
            />
            <button
                type="button"
                className="studio-flow-composer__secondary-action"
                onClick={() => selectStudioFlowStepNode(step)}
            >
                {translate('components.studio.flow.composer.studio.flow.step.composer.cb975b76')}
            </button>
        </div>
    )
}
