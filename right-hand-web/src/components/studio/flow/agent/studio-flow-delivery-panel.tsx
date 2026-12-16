'use client'

import {useTranslation} from '@/locales'
import {useCreationStore} from '@/stores/canvas/creation'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {filterFlowCanvasVisibleNodes as filterStudioFlowCanvasVisibleNodes} from '@/utils/studio/flow-canvas-projection'

export function StudioFlowDeliveryPanel() {
    const translate = useTranslation()
    const nodes = useStudioUiStore((state) => state.nodes)
    const tasks = useStudioUiStore((state) => state.tasks)
    const currentExportStatus = useCreationStore((state) => state.currentExportStatus)
    const currentFinalVideoUrl = useCreationStore((state) => state.currentFinalVideoUrl)
    const currentPendingVideoUrl = useCreationStore((state) => state.currentPendingVideoUrl)

    const visibleNodes = filterStudioFlowCanvasVisibleNodes(nodes)
    const units = visibleNodes.filter((node) => node.data.kind === 'image' && node.data.imagePurpose === 'storyboard')
    const success = visibleNodes.filter((node) => node.data.status === 'success')
    const failed = visibleNodes.filter((node) => node.data.status === 'failed')
    const exportStatusLabel =
        currentExportStatus === 2
            ? translate('components.studio.flow.agent.studio.flow.delivery.panel.984e958b')
            : currentPendingVideoUrl
              ? translate('components.studio.flow.agent.studio.flow.delivery.panel.c99656bb')
              : currentFinalVideoUrl
                ? translate('components.studio.flow.agent.studio.flow.delivery.panel.c5499b0a')
                : translate('components.studio.flow.agent.studio.flow.delivery.panel.32d1b80c')

    return (
        <div className="studio-flow-delivery-panel">
            <section className="studio-delivery-summary">
                <h3>{translate('components.studio.flow.agent.studio.flow.delivery.panel.58ad75ea')}</h3>
                <div>
                    <span>{translate('components.studio.flow.agent.studio.flow.delivery.panel.292e280c')}</span>
                    <strong>{units.length}</strong>
                </div>
                <div>
                    <span>{translate('components.studio.flow.agent.studio.flow.delivery.panel.c50f39ba')}</span>
                    <strong>{success.length}</strong>
                </div>
                <div>
                    <span>{translate('components.studio.flow.agent.studio.flow.delivery.panel.3cee030e')}</span>
                    <strong>{failed.length}</strong>
                </div>
                <div>
                    <span>{translate('components.studio.flow.agent.studio.flow.delivery.panel.7e27844a')}</span>
                    <strong>{tasks.length}</strong>
                </div>
                <div className="studio-delivery-summary__status">
                    <span>{translate('components.studio.flow.agent.studio.flow.delivery.panel.dd7880b7')}</span>
                    <strong>{exportStatusLabel}</strong>
                </div>
            </section>
        </div>
    )
}
