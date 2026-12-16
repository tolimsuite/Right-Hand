'use client'

import {useTranslation} from '@/locales'
import {forwardRef, memo, useCallback, useImperativeHandle, useRef, useState} from 'react'
import {useUiStore} from '@/stores/canvas/ui'
import {placeImageEditToolbar} from '@/utils/studio/image-edit-toolbar-layout'
import {maskLayoutsEqual, type MaskSurfaceLayout, toMaskSurfaceLayout} from '@/utils/studio/image-mask-overlay-layout'
import {placeImageMaskTopToolbar} from '@/utils/studio/image-mask-toolbar-layout'
import type {AgentDockRect} from '@/utils/studio/node-agent-dock-layout'
import {LayerComposeDock} from './layer-compose-dock'
import {LayerComposeOverlay} from './layer-compose-overlay'
import {LayerComposeTopToolbar} from './layer-compose-top-toolbar'
import '@/components/studio/composer/studio-image-ai-tools-styles'

export interface LayerComposeChromeHandle {
    reposition: (selectionRect: AgentDockRect, viewportRect: AgentDockRect, previewRect?: AgentDockRect | null) => void
}

export const LayerComposeChrome = memo(
    forwardRef<LayerComposeChromeHandle>(function LayerComposeChrome(_, ref) {
        const translate = useTranslation()
        const bottomRef = useRef<HTMLDivElement>(null)
        const topRef = useRef<HTMLDivElement>(null)
        const surfaceRef = useRef<HTMLDivElement>(null)
        const [maskLayout, setMaskLayout] = useState<MaskSurfaceLayout | null>(null)
        const selectedId = useUiStore((state) => state.activeNodeId)
        const node = useUiStore((state) =>
            selectedId ? state.nodes.find((item) => item.id === selectedId) : undefined
        )
        const sourceNode = useUiStore((state) => {
            const sourceId = node?.data.layerSeparation?.sourceNodeId
            return sourceId ? state.nodes.find((item) => item.id === sourceId) : undefined
        })
        const layerSplitSession = useUiStore((state) => state.layerSplitSession)

        const applyPosition = useCallback(
            (selectionRect: AgentDockRect, viewportRect: AgentDockRect, previewRect: AgentDockRect | null = null) => {
                const anchorRect = previewRect ?? selectionRect
                const bottom = bottomRef.current
                if (bottom) {
                    const measured = bottom.getBoundingClientRect()
                    const position = placeImageEditToolbar(anchorRect, viewportRect, {
                        width: Math.max(measured.width, 320),
                        height: Math.max(measured.height, 52)
                    })
                    bottom.style.left = `${position.left}px`
                    bottom.style.top = `${position.top}px`
                }
                const top = topRef.current
                if (top) {
                    const measured = top.getBoundingClientRect()
                    const position = placeImageMaskTopToolbar(anchorRect, viewportRect, {
                        width: Math.max(measured.width, 220),
                        height: Math.max(measured.height, 44)
                    })
                    top.style.left = `${position.left}px`
                    top.style.top = `${position.top}px`
                }
                const surface = surfaceRef.current
                if (surface && previewRect) {
                    surface.style.left = `${previewRect.left}px`
                    surface.style.top = `${previewRect.top}px`
                    surface.style.width = `${previewRect.width}px`
                    surface.style.height = `${previewRect.height}px`
                    surface.style.visibility = 'visible'
                    const nextLayout = toMaskSurfaceLayout(previewRect)
                    setMaskLayout((current) => (maskLayoutsEqual(current, nextLayout) ? current : nextLayout))
                } else if (surface) {
                    surface.style.visibility = 'hidden'
                }
            },
            []
        )

        useImperativeHandle(
            ref,
            () => ({
                reposition(selectionRect, viewportRect, previewRect = null) {
                    applyPosition(selectionRect, viewportRect, previewRect)
                }
            }),
            [applyPosition]
        )

        if (
            layerSplitSession ||
            !node ||
            node.data.imagePurpose !== 'layer_separation' ||
            !node.data.layerSeparation ||
            !sourceNode
        ) {
            return null
        }

        return (
            <>
                <div
                    ref={surfaceRef}
                    className="image-mask-surface nodrag nopan nowheel"
                    style={{visibility: 'hidden', position: 'absolute', pointerEvents: 'auto'}}
                >
                    {maskLayout ? (
                        <LayerComposeOverlay node={node} sourceNode={sourceNode} layout={maskLayout} />
                    ) : null}
                </div>
                <div
                    ref={topRef}
                    className="image-edit-dock image-edit-dock--top nodrag nowheel"
                    role="toolbar"
                    aria-label={translate('components.canvas.node.image.layer.split.layer.compose.chrome.f55db0ee')}
                    style={{left: -9999, top: 0}}
                    onPointerDown={(event) => event.stopPropagation()}
                >
                    <LayerComposeTopToolbar node={node} />
                </div>
                <div
                    ref={bottomRef}
                    className="image-edit-dock image-edit-dock--bottom nodrag nowheel"
                    role="toolbar"
                    aria-label={translate('components.canvas.node.image.layer.split.layer.compose.chrome.b6d19a53')}
                    style={{left: -9999, top: 0}}
                    onPointerDown={(event) => event.stopPropagation()}
                >
                    <LayerComposeDock node={node} sourceNode={sourceNode} />
                </div>
            </>
        )
    })
)
