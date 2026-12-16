'use client'

import {forwardRef, type MutableRefObject, useEffect, useImperativeHandle, useRef} from 'react'
import {useReactFlowStoreApi, type Viewport} from '@xyflow/react'
import markSvg from '@/assets/brand/right-hand-mark.svg'
import {useUiStore} from '@/stores/canvas/ui'
import type {CanvasNode} from '@/types'
import {assetUrl} from '@/utils/asset-url'
import {nodeDimensions} from '@/utils/studio/node-lod'
import {
    DOT_GRID_MIN_PX,
    DOT_GRID_UNIT,
    dotGridAxisPositions,
    locallyCreatedNodes,
    NODE_BIRTH_DURATION_MS,
    nodeBirthField,
    nodeBirthLight
} from '@/utils/studio/node-birth-dots'

const MIN_VISIBLE_ZOOM = 0.5
const MASK_SIZE = 280
const NODE_BIRTH_DOT_GROWTH = 0.3
const MASK_BLUR_PX = 7

export type FreeDotBirth = {node: CanvasNode; started: number}
type Rgb = readonly [number, number, number]
type MaskSample = {alpha: number; color: Rgb}

export type FreeDotFrame = {
    animate: boolean
    x: number
    y: number
    zoom: number
    previewZoom?: number
    births: FreeDotBirth[]
}

function rgba(color: Rgb, alpha: number): string {
    return `rgba(${color[0]}, ${color[1]}, ${color[2]}, ${alpha})`
}

function ambientBackground(): string {
    return [
        'radial-gradient(58% 66% at 18% 22%, color-mix(in srgb, var(--ant-color-primary) 17%, transparent) 0%, transparent 72%)',
        'radial-gradient(64% 72% at 82% 72%, color-mix(in srgb, var(--ant-color-info) 15%, transparent) 0%, transparent 74%)',
        'radial-gradient(52% 58% at 56% 96%, color-mix(in srgb, var(--ant-color-warning) 12%, transparent) 0%, transparent 68%)',
        'linear-gradient(135deg, color-mix(in srgb, var(--ant-color-primary) 3%, transparent), transparent 58%)'
    ].join(', ')
}

function sampleMaskPixel(pixels: ImageData, x: number, y: number): MaskSample {
    const fx = Math.min(MASK_SIZE - 1, Math.max(0, x - 0.5))
    const fy = Math.min(MASK_SIZE - 1, Math.max(0, y - 0.5))
    const x0 = Math.floor(fx)
    const y0 = Math.floor(fy)
    const x1 = Math.min(MASK_SIZE - 1, x0 + 1)
    const y1 = Math.min(MASK_SIZE - 1, y0 + 1)
    const tx = fx - x0
    const ty = fy - y0
    const channelAt = (px: number, py: number, offset: number) => pixels.data[(py * MASK_SIZE + px) * 4 + offset]
    const sampleChannel = (offset: number) => {
        const top = channelAt(x0, y0, offset) + (channelAt(x1, y0, offset) - channelAt(x0, y0, offset)) * tx
        const bottom = channelAt(x0, y1, offset) + (channelAt(x1, y1, offset) - channelAt(x0, y1, offset)) * tx
        return top + (bottom - top) * ty
    }
    return {
        alpha: sampleChannel(3) / 255,
        color: [sampleChannel(0), sampleChannel(1), sampleChannel(2)] as const
    }
}

function mountFreeDotLattice(
    grid: HTMLDivElement,
    canvas: HTMLCanvasElement,
    ambient: HTMLDivElement,
    minZoom: number,
    read: () => FreeDotFrame,
    assignRedraw: (redraw: () => void) => void
) {
    const context = canvas.getContext('2d')
    if (!context) return () => {}
    ambient.style.backgroundImage = ambientBackground()

    let width = 0
    let height = 0
    let frame = 0
    let needsResize = true
    let hidden = false
    let markPixels: ImageData | null = null
    let markRequested = false
    let lastStep = 0
    let lastRadius = 0
    let hasHighlight = false
    const motion = window.matchMedia('(prefers-reduced-motion: reduce)')
    const markImage = new Image()
    markImage.onload = () => {
        const buffer = document.createElement('canvas')
        buffer.width = MASK_SIZE
        buffer.height = MASK_SIZE
        const bufferContext = buffer.getContext('2d', {willReadFrequently: true})
        if (!bufferContext) return
        bufferContext.filter = `blur(${MASK_BLUR_PX}px)`
        bufferContext.drawImage(markImage, 0, 0, MASK_SIZE, MASK_SIZE)
        bufferContext.filter = 'none'
        try {
            markPixels = bufferContext.getImageData(0, 0, MASK_SIZE, MASK_SIZE)
        } catch {
            markPixels = null
        }
        const pending = read()
        if (pending.births.length) {
            const started = performance.now()
            pending.births = pending.births.map((birth) => ({...birth, started}))
        }
        requestDraw()
    }
    const stopHighlights = (current: FreeDotFrame) => {
        if (frame) cancelAnimationFrame(frame)
        frame = 0
        if (current.births.length) current.births = []
        if (hasHighlight) context.clearRect(0, 0, width, height)
        hasHighlight = false
    }

    const requestDraw = () => {
        const current = read()
        const nextHidden = (current.previewZoom ?? current.zoom) < minZoom
        if (hidden !== nextHidden) {
            hidden = nextHidden
            grid.toggleAttribute('data-grid-hidden', hidden)
        }
        if (hidden || document.hidden) {
            stopHighlights(current)
            return
        }
        if (current.previewZoom !== undefined) {
            stopHighlights(current)
            if (!needsResize && lastStep > 0) return
        }
        if (!frame) frame = requestAnimationFrame(draw)
    }
    const ensureMark = (animate: boolean) => {
        if (!animate || markRequested) return
        markRequested = true
        markImage.src = assetUrl(markSvg)
    }

    const draw = (now: number) => {
        frame = 0
        const current = read()
        if (needsResize) {
            needsResize = false
            const rect = canvas.getBoundingClientRect()
            width = rect.width
            height = rect.height
            const ratio = Math.min(window.devicePixelRatio || 1, 1.5)
            canvas.width = Math.max(1, Math.round(width * ratio))
            canvas.height = Math.max(1, Math.round(height * ratio))
            context.setTransform(ratio, 0, 0, ratio, 0, 0)
        }
        ensureMark(current.animate)
        const {x, y, zoom} = current
        const radius = Math.max(0.85, zoom)
        current.births = current.births.filter((birth) => now - birth.started < NODE_BIRTH_DURATION_MS)
        const active = !document.hidden && !motion.matches && current.animate && markPixels ? current.births : []

        const highlights = active.flatMap(({node, started}) => {
            const dimensions = nodeDimensions(node)
            const field = nodeBirthField(now - started, dimensions.width, dimensions.height, zoom)
            if (!field) return []
            return [
                {
                    centerX: x + (node.position.x + dimensions.width / 2) * zoom,
                    centerY: y + (node.position.y + dimensions.height / 2) * zoom,
                    field
                }
            ]
        })

        const unit = DOT_GRID_UNIT * Math.max(zoom, 0.01)
        const step = unit * Math.max(1, Math.ceil(DOT_GRID_MIN_PX / unit))
        const phase = (translation: number) => ((((translation + unit / 2) % step) + step) % step) - step / 2
        if (lastStep !== step) {
            lastStep = step
            ambient.style.maskSize = `${step}px ${step}px`
        }
        if (lastRadius !== radius) {
            lastRadius = radius
            ambient.style.setProperty('--grid-dot-radius', `${radius}px`)
        }
        ambient.style.maskPosition = `${phase(x)}px ${phase(y)}px`

        if (hasHighlight || highlights.length) context.clearRect(0, 0, width, height)
        hasHighlight = highlights.length > 0
        if (hasHighlight) {
            const columns = dotGridAxisPositions(width, x, zoom)
            const rows = dotGridAxisPositions(height, y, zoom)
            for (const highlight of highlights) {
                const half = highlight.field.maskSize / 2
                for (const dotY of rows) {
                    if (Math.abs(dotY - highlight.centerY) > half) continue
                    for (const dotX of columns) {
                        const offsetX = dotX - highlight.centerX
                        const offsetY = dotY - highlight.centerY
                        if (Math.abs(offsetX) > half || Math.abs(offsetY) > half) continue
                        const dx = offsetX / highlight.field.maskSize
                        const dy = offsetY / highlight.field.maskSize
                        const sample = sampleMaskPixel(markPixels!, (dx + 0.5) * MASK_SIZE, (dy + 0.5) * MASK_SIZE)
                        const intensity = nodeBirthLight(offsetX, offsetY, highlight.field, sample.alpha)
                        if (!intensity) continue
                        context.globalAlpha = intensity
                        context.fillStyle = rgba(sample.color, 1)
                        context.beginPath()
                        context.arc(dotX, dotY, radius + intensity * NODE_BIRTH_DOT_GROWTH, 0, Math.PI * 2)
                        context.fill()
                    }
                }
            }
        }
        context.globalAlpha = 1
        if (current.births.length) requestDraw()
    }

    const resize = () => {
        needsResize = true
        requestDraw()
    }

    const onMotionChange = () => {
        if (motion.matches) stopHighlights(read())
        requestDraw()
    }
    const resizeObserver = new ResizeObserver(resize)
    resizeObserver.observe(canvas)
    document.addEventListener('visibilitychange', requestDraw)
    motion.addEventListener('change', onMotionChange)
    assignRedraw(requestDraw)
    resize()
    return () => {
        assignRedraw(() => {})
        cancelAnimationFrame(frame)
        resizeObserver.disconnect()
        document.removeEventListener('visibilitychange', requestDraw)
        motion.removeEventListener('change', onMotionChange)
        markImage.onload = null
    }
}

export function FreeDotLattice({
    read,
    redrawRef,
    minZoom = 0
}: {
    read: MutableRefObject<() => FreeDotFrame>
    redrawRef?: MutableRefObject<() => void>
    minZoom?: number
}) {
    const gridRef = useRef<HTMLDivElement>(null)
    const canvasRef = useRef<HTMLCanvasElement>(null)
    const ambientRef = useRef<HTMLDivElement>(null)

    useEffect(() => {
        const grid = gridRef.current
        const canvas = canvasRef.current
        const ambient = ambientRef.current
        if (!grid || !canvas || !ambient) return
        return mountFreeDotLattice(
            grid,
            canvas,
            ambient,
            minZoom,
            () => read.current(),
            (redraw) => {
                if (redrawRef) redrawRef.current = redraw
            }
        )
    }, [minZoom, read, redrawRef])

    return (
        <div ref={gridRef} className="free-dot-grid" aria-hidden="true">
            <div ref={ambientRef} className="free-dot-grid__ambient" />
            <canvas ref={canvasRef} />
        </div>
    )
}

export interface FreeDotGridHandle {
    previewViewport: (viewport: Viewport | null) => void
}

export const FreeDotGrid = forwardRef<FreeDotGridHandle, {animate: boolean}>(function FreeDotGrid({animate}, ref) {
    const {viewportStore: flow} = useReactFlowStoreApi()
    const source = useRef<FreeDotFrame>({animate, x: 0, y: 0, zoom: 1, births: []})
    const read = useRef<() => FreeDotFrame>(() => source.current)
    const redrawRef = useRef<() => void>(() => {})
    useImperativeHandle(
        ref,
        () => ({
            previewViewport(viewport) {
                const previous = source.current.previewZoom
                const next = viewport?.zoom
                source.current.previewZoom = next
                if (
                    previous === undefined ||
                    next === undefined ||
                    previous < MIN_VISIBLE_ZOOM !== next < MIN_VISIBLE_ZOOM
                ) {
                    redrawRef.current()
                }
            }
        }),
        []
    )
    source.current.animate = animate
    read.current = () => {
        const [x, y, zoom] = flow.getState().transform
        source.current.animate = animate
        source.current.x = x
        source.current.y = y
        source.current.zoom = zoom
        return source.current
    }

    useEffect(() => {
        const motion = window.matchMedia('(prefers-reduced-motion: reduce)')
        const unsubscribeViewport = flow.subscribe((current, previous) => {
            if (current.transform !== previous.transform) redrawRef.current()
        })
        const unsubscribe = useUiStore.subscribe((current, previous) => {
            if (current.scopeKey !== previous.scopeKey) source.current.births = []
            if (
                !source.current.animate ||
                source.current.previewZoom !== undefined ||
                motion.matches ||
                document.hidden ||
                flow.getState().transform[2] < MIN_VISIBLE_ZOOM
            )
                return
            const created = locallyCreatedNodes(previous, current)
            if (!created.length) return
            const started = performance.now()
            source.current.births = [
                ...source.current.births,
                ...created.slice(-3).map((node) => ({
                    node,
                    started
                }))
            ].slice(-3)
            redrawRef.current()
        })
        return () => {
            source.current.births = []
            unsubscribeViewport()
            unsubscribe()
        }
    }, [animate, flow])

    return <FreeDotLattice read={read} redrawRef={redrawRef} minZoom={MIN_VISIBLE_ZOOM} />
})
