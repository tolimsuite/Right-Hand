import type {CanvasNode, Mode} from '@/types'

export type NodeBirthState = {
    scopeKey: string
    canvasMode: Mode
    hydrated: boolean
    dirtyRevision: number
    nodes: readonly CanvasNode[]
}

export const NODE_BIRTH_DURATION_MS = 1400
export const NODE_BIRTH_DELAY_MS = 90
export const NODE_BIRTH_ATTACK_MS = 260
export const NODE_BIRTH_DECAY_FROM_MS = 420
export const NODE_BIRTH_TRAVEL_MS = 900
export const NODE_BIRTH_RADIUS_START_SPAN = 0.5
export const NODE_BIRTH_RADIUS_PEAK_SPAN = 2.2
export const NODE_BIRTH_MAX_RADIUS = 740
export const NODE_BIRTH_GAUSS = 2.2
export const NODE_BIRTH_PAINT_GAIN = 1.8
export const NODE_BIRTH_PEAK_ALPHA = 0.5

export type NodeBirthField = {
    maskSize: number
    radius: number
    fade: number
}

type Rgb = readonly [number, number, number]

export function locallyCreatedNodes(previous: NodeBirthState, current: NodeBirthState): CanvasNode[] {
    if (!previous.hydrated || !current.hydrated || previous.scopeKey !== current.scopeKey) return []
    if (current.canvasMode !== 'free' || previous.canvasMode !== 'free') return []
    if (current.dirtyRevision <= previous.dirtyRevision) return []
    const existingIds = new Set(previous.nodes.map((node) => node.id))
    return current.nodes.filter((node) => !existingIds.has(node.id))
}

export const DOT_GRID_UNIT = 18
export const DOT_GRID_MIN_PX = 8

export const DOT_GRID_AMBIENT = {
    'soft-mist': {
        primary: [117, 124, 255] as Rgb,
        secondary: [56, 66, 255] as Rgb,
        accent: [255, 241, 145] as Rgb,
        alpha: 0.17
    },
    opal: {
        primary: [96, 104, 238] as Rgb,
        secondary: [44, 54, 228] as Rgb,
        accent: [218, 188, 52] as Rgb,
        alpha: 0.19
    }
} as const

export function dotGridAxisPositions(length: number, translation: number, zoom: number): number[] {
    const unit = DOT_GRID_UNIT * Math.max(zoom, 0.01)
    const skip = Math.max(1, Math.ceil(DOT_GRID_MIN_PX / unit))
    const step = unit * skip
    const phase = ((translation + unit / 2) % step + step) % step
    const positions: number[] = []
    for (let point = phase; point < length; point += step) positions.push(point)
    return positions
}

function easeOutCubic(t: number): number {
    return 1 - (1 - t) ** 3
}

function smoothstep(edge0: number, edge1: number, value: number): number {
    const t = Math.min(1, Math.max(0, (value - edge0) / (edge1 - edge0)))
    return t * t * (3 - 2 * t)
}

export function nodeBirthFade(elapsedMs: number): number {
    const rise = smoothstep(NODE_BIRTH_DELAY_MS, NODE_BIRTH_DELAY_MS + NODE_BIRTH_ATTACK_MS, elapsedMs)
    const settle = 1 - smoothstep(NODE_BIRTH_DECAY_FROM_MS, NODE_BIRTH_DURATION_MS, elapsedMs)
    return rise * settle
}

export function nodeBirthField(
    elapsedMs: number,
    nodeWidth: number,
    nodeHeight: number,
    zoom: number
): NodeBirthField | null {
    if (elapsedMs >= NODE_BIRTH_DURATION_MS) return null
    const travel = Math.min(1, Math.max(0, elapsedMs - NODE_BIRTH_DELAY_MS) / NODE_BIRTH_TRAVEL_MS)
    const ease = easeOutCubic(travel)
    const span = Math.max(nodeWidth, nodeHeight, 1) * Math.max(zoom, 0.01)
    const peakRadius = Math.min(NODE_BIRTH_MAX_RADIUS, span * NODE_BIRTH_RADIUS_PEAK_SPAN)
    const startRadius = peakRadius * (NODE_BIRTH_RADIUS_START_SPAN / NODE_BIRTH_RADIUS_PEAK_SPAN)
    const radius = startRadius + (peakRadius - startRadius) * ease
    return {
        maskSize: radius * 2,
        radius,
        fade: nodeBirthFade(elapsedMs)
    }
}

export function nodeBirthLight(
    offsetX: number,
    offsetY: number,
    field: NodeBirthField,
    markAlpha: number
): number {
    if (field.fade <= 0 || field.radius <= 0) return 0
    const shape = smoothstep(0.15, 0.5, markAlpha)
    if (!shape) return 0
    const distance = Math.hypot(offsetX, offsetY)
    const falloff = distance / field.radius
    const blob = Math.exp(-(falloff * falloff) * NODE_BIRTH_GAUSS)
    const envelope = shape * blob * field.fade
    if (envelope < 0.004) return 0
    const lift = (1 - Math.exp(-envelope * NODE_BIRTH_PAINT_GAIN)) / (1 - Math.exp(-NODE_BIRTH_PAINT_GAIN))
    return NODE_BIRTH_PEAK_ALPHA * lift
}
