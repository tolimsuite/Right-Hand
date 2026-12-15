'use client'

import {useTranslation} from '@/locales'
import {CloseOutlined} from '@ant-design/icons'
import {useLayerSplitActions} from '@/hooks/studio/use-layer-split-actions'
import type {CanvasNode} from '@/types'
import '@/components/studio/composer/studio-image-ai-tools-styles'

export function LayerComposeDock({
                                     node,
                                     sourceNode
                                 }: {
    node: CanvasNode
    sourceNode: CanvasNode
}) {
    const translate = useTranslation()
    const {mergeLayers} = useLayerSplitActions(sourceNode)
    const layers = node.data.layerSeparation?.layers ?? []
    const canMerge = layers.length > 0

    return (
        <div className="layer-compose-panel" role="toolbar"
             aria-label={translate('components.canvas.node.image.layer.split.layer.compose.dock.b6d19a53')}>
            <CloseOutlined aria-hidden className="opacity-50"/>
            <p className="layer-compose-panel__copy m-0">
                {translate('components.canvas.node.image.layer.split.layer.compose.dock.b895d9b0')}</p>
            <button
                type="button"
                disabled={!canMerge}
                className="layer-split-panel__btn layer-split-panel__btn--primary"
                onClick={() => {
                    void mergeLayers(node)
                }}
            >
                {translate('components.canvas.node.image.layer.split.layer.compose.dock.a1a09172')}</button>
        </div>
    )
}
