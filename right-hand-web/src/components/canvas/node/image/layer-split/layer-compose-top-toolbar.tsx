'use client'

import {useTranslation} from '@/locales'
import {
    ColumnHeightOutlined,
    ColumnWidthOutlined,
    DownloadOutlined,
    ExpandOutlined,
    HighlightOutlined,
    RotateRightOutlined
} from '@ant-design/icons'
import {useUiStore} from '@/stores/canvas/ui'
import type {CanvasNode} from '@/types'
import {
    flipLayerTransform,
    maximizeLayerTransform,
    patchLayerInSeparation,
    rotateLayerTransform
} from '@/utils/studio/layer-separation'
import {fullCropRect, MASK_BRUSH_DEFAULT} from '@/utils/studio/image-ai-tools'
import '@/components/studio/composer/studio-image-ai-tools-styles'

export function LayerComposeTopToolbar({node}: {node: CanvasNode}) {
    const translate = useTranslation()
    const updateNodeData = useUiStore((state) => state.updateNodeData)
    const openImageEditSession = useUiStore((state) => state.openImageEditSession)
    const state = node.data.layerSeparation
    if (!state) return null
    const active = state.layers.find((item) => item.id === state.activeLayerId) ?? state.layers[0]
    if (!active) return null

    const patchActive = (transform = active.transform) => {
        updateNodeData(node.id, {
            layerSeparation: patchLayerInSeparation(state, active.id, {transform})
        })
    }

    return (
        <div
            className="layer-split-top"
            role="toolbar"
            aria-label={translate('components.canvas.node.image.layer.split.layer.compose.top.toolbar.c0102b43')}
        >
            <button
                type="button"
                aria-label={translate('components.canvas.node.image.layer.split.layer.compose.top.toolbar.ba13a608')}
                onClick={() => {
                    openImageEditSession({
                        mode: 'repaint',
                        nodeId: node.id,
                        aspectRatio: node.data.generationOptions?.aspectRatio || '1:1',
                        rect: fullCropRect(),
                        maskTool: 'brush',
                        brushSize: MASK_BRUSH_DEFAULT,
                        repaintPrompt: ''
                    })
                }}
            >
                <HighlightOutlined />
                <span>{translate('components.canvas.node.image.layer.split.layer.compose.top.toolbar.ba13a608')}</span>
            </button>
            <span className="layer-split-top__divider" aria-hidden />
            <button
                type="button"
                aria-label={translate('components.canvas.node.image.layer.split.layer.compose.top.toolbar.574513bc')}
                onClick={() => patchActive(rotateLayerTransform(active.transform))}
            >
                <RotateRightOutlined />
            </button>
            <button
                type="button"
                aria-label={translate('components.canvas.node.image.layer.split.layer.compose.top.toolbar.efaec403')}
                onClick={() => patchActive(flipLayerTransform(active.transform, 'x'))}
            >
                <ColumnWidthOutlined />
            </button>
            <button
                type="button"
                aria-label={translate('components.canvas.node.image.layer.split.layer.compose.top.toolbar.d028661c')}
                onClick={() => patchActive(flipLayerTransform(active.transform, 'y'))}
            >
                <ColumnHeightOutlined />
            </button>
            <a
                aria-label={translate('components.canvas.node.image.layer.split.layer.compose.top.toolbar.8bc55578')}
                href={active.mediaUrl}
                download
                target="_blank"
                rel="noreferrer"
            >
                <DownloadOutlined />
            </a>
            <button
                type="button"
                aria-label={translate('components.canvas.node.image.layer.split.layer.compose.top.toolbar.0d297e24')}
                onClick={() => patchActive(maximizeLayerTransform(active.transform))}
            >
                <ExpandOutlined />
            </button>
        </div>
    )
}
