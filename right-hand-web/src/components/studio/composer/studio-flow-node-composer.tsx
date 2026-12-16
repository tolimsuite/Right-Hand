'use client'

import {useTranslation} from '@/locales'
import {Button, message, Tag} from 'antd'
import {EditOutlined} from '@ant-design/icons'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import {useCreationStore} from '@/stores/canvas/creation'
import {openFlowBoundEntity as openStudioFlowBoundEntity} from '@/utils/studio/flow-entity-editor'

const STEP_ACTION_KEYS: Record<NonNullable<StudioCanvasNode['data']['flowBinding']>['step'], string> = {
    'global-setting': 'components.studio.composer.studio.flow.node.composer.6448af8d',
    'story-script': 'components.studio.composer.studio.flow.node.composer.564a0082',
    'scene-character': 'components.studio.composer.studio.flow.node.composer.07dcd81a',
    'storyboard-script': 'components.studio.composer.studio.flow.node.composer.f097655e',
    'storyboard-video': 'components.studio.composer.studio.flow.node.composer.dd117f63',
    dubbing: 'components.studio.composer.studio.flow.node.composer.fd139939',
    preview: 'components.studio.composer.studio.flow.node.composer.b8ef4217'
}

export function StudioFlowNodeComposer({node}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    const globalSetting = useCreationStore((state) => state.formData.globalSetting)
    const storyboardPanels = useCreationStore((state) => state.formData.storyboardScript.panels)
    const projectId = useCreationStore((state) => state.currentProjectId)
    const binding = node.data.flowBinding
    if (!binding) return null
    const parameters =
        binding.step === 'global-setting' || binding.role === 'step'
            ? [
                  globalSetting.creationMode
                      ? translate('components.studio.composer.studio.flow.node.composer.8b4343f8', {
                            p0: globalSetting.creationMode ?? ''
                        })
                      : '',
                  globalSetting.aspectRatio
                      ? translate('components.studio.composer.studio.flow.node.composer.69844545', {
                            p0: globalSetting.aspectRatio ?? ''
                        })
                      : '',
                  globalSetting.modelStrategy
                      ? translate('components.studio.composer.studio.flow.node.composer.bcc9f34d', {
                            p0: globalSetting.modelStrategy ?? ''
                        })
                      : '',
                  globalSetting.scriptType
                      ? translate('components.studio.composer.studio.flow.node.composer.8c7042f6', {
                            p0: globalSetting.scriptType ?? ''
                        })
                      : ''
              ].filter(Boolean)
            : []
    const openEditor = () => {
        if (!openStudioFlowBoundEntity(binding, storyboardPanels, projectId)) {
            message.warning(translate('components.studio.composer.studio.flow.node.composer.c0c00592'))
        }
    }
    return (
        <div className="studio-flow-composer nodrag nowheel">
            <div className="studio-flow-composer__heading">
                <span>
                    {binding.role === 'step'
                        ? translate('components.studio.composer.studio.flow.node.composer.50d4a4bc')
                        : translate('components.studio.composer.studio.flow.node.composer.6c8808d5')}
                </span>
                <Tag
                    color={
                        node.data.status === 'failed' ? 'error' : node.data.status === 'success' ? 'success' : 'default'
                    }
                >
                    {node.data.status === 'generating'
                        ? translate('components.studio.composer.studio.flow.node.composer.11f883ff')
                        : node.data.status === 'queued'
                          ? translate('components.studio.composer.studio.flow.node.composer.0eddabe7')
                          : node.data.status === 'success'
                            ? translate('components.studio.composer.studio.flow.node.composer.5e7b376a')
                            : node.data.status === 'failed'
                              ? translate('components.studio.composer.studio.flow.node.composer.eb208cd0')
                              : translate('components.studio.composer.studio.flow.node.composer.2ef3dca5')}
                </Tag>
            </div>
            {parameters.length ? (
                <div className="studio-flow-composer__parameters">
                    {parameters.map((parameter) => (
                        <span key={parameter}>{parameter}</span>
                    ))}
                </div>
            ) : null}
            <Button type="primary" icon={<EditOutlined />} onClick={openEditor}>
                {translate(STEP_ACTION_KEYS[binding.step])}
            </Button>
            <small>
                {binding.role === 'step'
                    ? translate('components.studio.composer.studio.flow.node.composer.a958b79c')
                    : translate('components.studio.composer.studio.flow.node.composer.3b8213a0')}
            </small>
        </div>
    )
}
