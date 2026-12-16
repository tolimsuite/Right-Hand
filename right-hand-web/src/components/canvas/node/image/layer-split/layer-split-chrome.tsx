'use client'

import {useTranslation} from '@/locales'
import {forwardRef, memo, useCallback, useImperativeHandle, useRef, useState} from 'react'
import {useUiStore} from '@/stores/canvas/ui'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {placeImageEditToolbar} from '@/utils/studio/image-edit-toolbar-layout'
import {maskLayoutsEqual, type MaskSurfaceLayout, toMaskSurfaceLayout} from '@/utils/studio/image-mask-overlay-layout'
import {placeImageMaskTopToolbar} from '@/utils/studio/image-mask-toolbar-layout'
import type {AgentDockRect} from '@/utils/studio/node-agent-dock-layout'
import {LayerSplitDock} from './layer-split-dock'
import {CanvasLayerSplitDock} from './canvas-layer-split-dock'
import {LayerSplitOverlay} from './layer-split-overlay'
import {LayerSplitTopToolbar} from './layer-split-top-toolbar'
import '@/components/studio/composer/studio-image-ai-tools-styles'

export interface LayerSplitChromeHandle {
    reposition: (selectionRect: AgentDockRect, viewportRect: AgentDockRect, previewRect?: AgentDockRect | null) => void
}

export const LayerSplitChrome = memo(
    forwardRef<LayerSplitChromeHandle>(function LayerSplitChrome(_, ref) {
        const translate = useTranslation()
        const bottomRef = useRef<HTMLDivElement>(null)
        const topRef = useRef<HTMLDivElement>(null)
        const surfaceRef = useRef<HTMLDivElement>(null)
        const [maskLayout, setMaskLayout] = useState<MaskSurfaceLayout | null>(null)
        const canvasRuntime = useCanvasProjectRuntime()
        const session = useUiStore((state) => state.layerSplitSession)
        const node = useUiStore((state) =>
            state.layerSplitSession
                ? state.nodes.find((item) => item.id === state.layerSplitSession?.nodeId)
                : undefined
        )

        const applyPosition = useCallback(
            (selectionRect: AgentDockRect, viewportRect: AgentDockRect, previewRect: AgentDockRect | null = null) => {
                const anchorRect = previewRect ?? selectionRect
                const bottom = bottomRef.current
                if (bottom) {
                    const measured = bottom.getBoundingClientRect()
                    const position = placeImageEditToolbar(anchorRect, viewportRect, {
                        width: Math.max(measured.width, 320),
                        height: Math.max(measured.height, 120)
                    })
                    bottom.style.left = `${position.left}px`
                    bottom.style.top = `${position.top}px`
                }
                const top = topRef.current
                if (top) {
                    const measured = top.getBoundingClientRect()
                    const position = placeImageMaskTopToolbar(anchorRect, viewportRect, {
                        width: Math.max(measured.width, 160),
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

        if (!session || !node) return null

        return (
            <>
                <div
                    ref={surfaceRef}
                    className="image-mask-surface nodrag nopan nowheel"
                    style={{visibility: 'hidden', position: 'absolute', pointerEvents: 'auto'}}
                >
                    {maskLayout ? <LayerSplitOverlay layout={maskLayout} /> : null}
                </div>
                <div
                    ref={topRef}
                    className="image-edit-dock image-edit-dock--top nodrag nowheel"
                    role="toolbar"
                    aria-label={translate('components.canvas.node.image.layer.split.layer.split.chrome.658e955f')}
                    style={{left: -9999, top: 0}}
                    onPointerDown={(event) => event.stopPropagation()}
                    onWheel={(event) => event.stopPropagation()}
                >
                    <LayerSplitTopToolbar projectMode={Boolean(canvasRuntime)} />
                </div>
                <div
                    ref={bottomRef}
                    className="image-edit-dock image-edit-dock--bottom nodrag nowheel"
                    role="dialog"
                    aria-label={translate('components.canvas.node.image.layer.split.layer.split.chrome.6af7a375')}
                    style={{left: -9999, top: 0}}
                    onPointerDown={(event) => event.stopPropagation()}
                    onWheel={(event) => event.stopPropagation()}
                >
                    {canvasRuntime ? <CanvasLayerSplitDock node={node} /> : <LayerSplitDock node={node} />}
                </div>
            </>
        )
    })
)
