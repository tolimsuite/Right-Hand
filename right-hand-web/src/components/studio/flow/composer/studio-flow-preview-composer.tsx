'use client'

import {useTranslation} from '@/locales'
import {Button} from 'antd'
import {PlayCircleOutlined} from '@ant-design/icons'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import {useCreationStore} from '@/stores/canvas/creation'
import {useStudioFlowRuntime} from '@/components/studio/flow/studio-flow-runtime-provider'
import {StudioComposerFrame} from '@/components/studio/composer/studio-composer-frame'
import {openVideoPreviewModal} from '@/utils/open-video-preview-modal'
import {StudioFlowComposerHeader} from './studio-flow-composer-shared'
import {StudioFlowDeliveryMenu} from '../studio-flow-delivery-menu'

export function StudioFlowPreviewComposer({node}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    const runtime = useStudioFlowRuntime()
    const projectType = useCreationStore((state) => state.currentProjectType)
    const previewReady = Boolean(node.data.mediaUrl)

    return (
        <div className="studio-flow-composer nodrag nowheel">
            <StudioFlowComposerHeader
                node={node}
                subtitle={
                    projectType === 'series'
                        ? translate('components.studio.flow.composer.studio.flow.preview.composer.babfe606')
                        : translate('components.studio.flow.composer.studio.flow.preview.composer.e59f2853')
                }
            />
            <StudioComposerFrame
                node={node}
                readOnly
                showSend={false}
                placeholder={
                    previewReady
                        ? translate('components.studio.flow.composer.studio.flow.preview.composer.cad7b531')
                        : translate('components.studio.flow.composer.studio.flow.preview.composer.f526ae8d')
                }
            />
            <div className="studio-flow-composer__actions-row">
                <Button
                    icon={<PlayCircleOutlined />}
                    disabled={!previewReady}
                    onClick={() => {
                        if (!node.data.mediaUrl) return
                        openVideoPreviewModal({url: node.data.mediaUrl, title: node.data.title})
                    }}
                >
                    {translate('components.studio.flow.composer.studio.flow.preview.composer.a7351d57')}
                </Button>
                <Button onClick={() => void runtime?.refresh({taskIntent: 'mutate'})}>
                    {translate('components.studio.flow.composer.studio.flow.preview.composer.676633f0')}
                </Button>
                <StudioFlowDeliveryMenu disabled={!previewReady} />
            </div>
        </div>
    )
}
