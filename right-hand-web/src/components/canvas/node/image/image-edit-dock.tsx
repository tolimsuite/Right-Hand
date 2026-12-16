'use client'

import {useTranslation} from '@/locales'
import {forwardRef, memo, useCallback, useImperativeHandle, useLayoutEffect, useRef, useState} from 'react'
import {useUiStore} from '@/stores/canvas/ui'
import {placeImageEditToolbar} from '@/utils/studio/image-edit-toolbar-layout'
import {maskLayoutsEqual, type MaskSurfaceLayout, toMaskSurfaceLayout} from '@/utils/studio/image-mask-overlay-layout'
import {placeImageMaskTopToolbar} from '@/utils/studio/image-mask-toolbar-layout'
import type {AgentDockRect} from '@/utils/studio/node-agent-dock-layout'
import {ImageCropToolbar} from './image-crop-overlay'
import {ImageExpandToolbar} from './image-expand-overlay'
import {ImageGridBottomToolbar} from './image-grid-chrome'
import {ImageGridOverlay} from './image-grid-overlay'
import {ImageMaskBottomToolbar, ImageMaskTopToolbar} from './image-mask-chrome'
import {ImageMaskOverlay} from './image-mask-overlay'
import '@/components/studio/composer/studio-image-ai-tools-styles'

export interface ImageEditDockHandle {
    reposition: (selectionRect: AgentDockRect, viewportRect: AgentDockRect, previewRect?: AgentDockRect | null) => void
}

export const ImageEditDock = memo(
    forwardRef<ImageEditDockHandle>(function ImageEditDock(_, ref) {
        const translate = useTranslation()
        const bottomRef = useRef<HTMLDivElement>(null)
        const topRef = useRef<HTMLDivElement>(null)
        const maskSurfaceRef = useRef<HTMLDivElement>(null)
        const gridSurfaceRef = useRef<HTMLDivElement>(null)
        const lastRectsRef = useRef<{
            selection: AgentDockRect
            viewport: AgentDockRect
            preview: AgentDockRect | null
        } | null>(null)
        const [maskLayout, setMaskLayout] = useState<MaskSurfaceLayout | null>(null)
        const [gridLayout, setGridLayout] = useState<MaskSurfaceLayout | null>(null)
        const session = useUiStore((state) => state.imageEditSession)
        const node = useUiStore((state) =>
            state.imageEditSession ? state.nodes.find((item) => item.id === state.imageEditSession?.nodeId) : undefined
        )
        const isMaskMode = session?.mode === 'erase' || session?.mode === 'repaint'
        const isGridMode = session?.mode === 'grid'

        const applyPosition = useCallback(
            (selectionRect: AgentDockRect, viewportRect: AgentDockRect, previewRect: AgentDockRect | null = null) => {
                lastRectsRef.current = {selection: selectionRect, viewport: viewportRect, preview: previewRect}
                const bottom = bottomRef.current
                if (bottom) {
                    const measured = bottom.getBoundingClientRect()
                    const position = placeImageEditToolbar(selectionRect, viewportRect, {
                        width: Math.max(measured.width, 160),
                        height: Math.max(measured.height, 40)
                    })
                    bottom.style.left = `${position.left}px`
                    bottom.style.top = `${position.top}px`
                }
                const top = topRef.current
                if (top && isMaskMode) {
                    const measured = top.getBoundingClientRect()
                    const position = placeImageMaskTopToolbar(selectionRect, viewportRect, {
                        width: Math.max(measured.width, 160),
                        height: Math.max(measured.height, 40)
                    })
                    top.style.left = `${position.left}px`
                    top.style.top = `${position.top}px`
                }
                const maskSurface = maskSurfaceRef.current
                if (maskSurface && isMaskMode && previewRect) {
                    maskSurface.style.left = `${previewRect.left}px`
                    maskSurface.style.top = `${previewRect.top}px`
                    maskSurface.style.width = `${previewRect.width}px`
                    maskSurface.style.height = `${previewRect.height}px`
                    maskSurface.style.visibility = 'visible'
                    const nextLayout = toMaskSurfaceLayout(previewRect)
                    setMaskLayout((current) => (maskLayoutsEqual(current, nextLayout) ? current : nextLayout))
                } else if (maskSurface && isMaskMode) {
                    maskSurface.style.visibility = 'hidden'
                }
                const gridSurface = gridSurfaceRef.current
                if (gridSurface && isGridMode && previewRect) {
                    gridSurface.style.left = `${previewRect.left}px`
                    gridSurface.style.top = `${previewRect.top}px`
                    gridSurface.style.width = `${previewRect.width}px`
                    gridSurface.style.height = `${previewRect.height}px`
                    gridSurface.style.visibility = 'visible'
                    const nextLayout = toMaskSurfaceLayout(previewRect)
                    setGridLayout((current) => (maskLayoutsEqual(current, nextLayout) ? current : nextLayout))
                } else if (gridSurface && isGridMode) {
                    gridSurface.style.visibility = 'hidden'
                }
            },
            [isGridMode, isMaskMode]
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

        useLayoutEffect(() => {
            if (typeof ResizeObserver === 'undefined') return
            const observer = new ResizeObserver(() => {
                const last = lastRectsRef.current
                if (last) applyPosition(last.selection, last.viewport, last.preview)
            })
            if (bottomRef.current) observer.observe(bottomRef.current)
            if (topRef.current) observer.observe(topRef.current)
            return () => observer.disconnect()
        }, [applyPosition, node?.id, session?.mode])

        if (!session || !node) return null

        const ariaLabel =
            session.mode === 'crop'
                ? translate('components.canvas.node.image.image.edit.dock.22c11129')
                : session.mode === 'expand'
                  ? translate('components.canvas.node.image.image.edit.dock.25c90a02')
                  : session.mode === 'grid'
                    ? translate('components.canvas.node.image.image.edit.dock.44da893b')
                    : session.mode === 'erase'
                      ? translate('components.canvas.node.image.image.edit.dock.ee9b3cd1')
                      : translate('components.canvas.node.image.image.edit.dock.37260d9a')

        return (
            <>
                {isGridMode ? (
                    <div
                        ref={gridSurfaceRef}
                        className="image-grid-surface nodrag nopan nowheel"
                        style={{visibility: 'hidden', position: 'absolute', pointerEvents: 'auto'}}
                    >
                        <ImageGridOverlay layout={gridLayout} />
                    </div>
                ) : null}
                {isMaskMode ? (
                    <div
                        ref={maskSurfaceRef}
                        className={`image-mask-surface nodrag nopan nowheel image-mask-surface--${session.mode}`}
                        style={{visibility: 'hidden'}}
                    >
                        <ImageMaskOverlay nodeId={node.id} layout={maskLayout} />
                    </div>
                ) : null}
                {isMaskMode ? (
                    <div
                        ref={topRef}
                        className={`image-edit-dock image-edit-dock--top image-edit-dock--${session.mode} nodrag nowheel`}
                        role="toolbar"
                        aria-label={translate('components.canvas.node.image.image.edit.dock.8449c9db', {
                            p0: ariaLabel ?? ''
                        })}
                        style={{left: -9999, top: 0}}
                        onPointerDown={(event) => event.stopPropagation()}
                        onWheel={(event) => event.stopPropagation()}
                    >
                        <ImageMaskTopToolbar nodeId={node.id} />
                    </div>
                ) : null}
                <div
                    ref={bottomRef}
                    className={`image-edit-dock image-edit-dock--bottom image-edit-dock--${session.mode} nodrag nowheel`}
                    role="toolbar"
                    aria-label={ariaLabel}
                    style={{left: -9999, top: 0}}
                    onPointerDown={(event) => event.stopPropagation()}
                    onWheel={(event) => event.stopPropagation()}
                >
                    {session.mode === 'crop' ? (
                        <ImageCropToolbar nodeId={node.id} />
                    ) : session.mode === 'expand' ? (
                        <ImageExpandToolbar nodeId={node.id} />
                    ) : session.mode === 'grid' ? (
                        <ImageGridBottomToolbar nodeId={node.id} />
                    ) : (
                        <ImageMaskBottomToolbar nodeId={node.id} />
                    )}
                </div>
            </>
        )
    })
)
