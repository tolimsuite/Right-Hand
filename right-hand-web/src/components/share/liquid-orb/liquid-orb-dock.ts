export const LIQUID_ORB_DOCK_GAP = 6
export const LIQUID_ORB_DOCK_SIZE = 72
export const LIQUID_ORB_DRAG_THRESHOLD = 8
export const LIQUID_ORB_EMPTY_GUIDE_GAP = 18
export const LIQUID_ORB_DOCK_STORAGE_KEY = 'right_hand:liquid_orb_dock:v4'

export type LiquidOrbDockPoint = {x: number; y: number}
export type LiquidOrbDockViewport = {width: number; height: number}
export type LiquidOrbDockAnchor = {left: number; top: number; width: number; height: number}

function clampAxis(value: number, size: number, span: number, gap: number) {
    const max = span - size - gap
    if (max <= gap) return Math.max(0, (span - size) / 2)
    return Math.min(Math.max(value, gap), max)
}

export function clampLiquidOrbDock(
    point: LiquidOrbDockPoint,
    size: number,
    viewport: LiquidOrbDockViewport,
    gap = LIQUID_ORB_DOCK_GAP
): LiquidOrbDockPoint {
    return {
        x: clampAxis(point.x, size, viewport.width, gap),
        y: clampAxis(point.y, size, viewport.height, gap)
    }
}

export function defaultLiquidOrbDock(
    size: number,
    viewport: LiquidOrbDockViewport,
    gap = LIQUID_ORB_DOCK_GAP,
    emptyGuideAnchor?: LiquidOrbDockAnchor | null
): LiquidOrbDockPoint {
    const centerX = emptyGuideAnchor ? emptyGuideAnchor.left + emptyGuideAnchor.width / 2 : viewport.width / 2
    return clampLiquidOrbDock(
        {
            x: centerX - size / 2,
            y: emptyGuideAnchor
                ? emptyGuideAnchor.top - size - LIQUID_ORB_EMPTY_GUIDE_GAP
                : (viewport.height - size) / 2
        },
        size,
        viewport,
        gap
    )
}

export function rightLiquidOrbDock(
    size: number,
    viewport: LiquidOrbDockViewport,
    gap = LIQUID_ORB_DOCK_GAP
): LiquidOrbDockPoint {
    return clampLiquidOrbDock(
        {
            x: viewport.width - size - gap,
            y: (viewport.height - size) / 2
        },
        size,
        viewport,
        gap
    )
}

export function snapLiquidOrbDock(
    point: LiquidOrbDockPoint,
    size: number,
    viewport: LiquidOrbDockViewport,
    gap = LIQUID_ORB_DOCK_GAP
): LiquidOrbDockPoint {
    const clamped = clampLiquidOrbDock(point, size, viewport, gap)
    const left = clampAxis(gap, size, viewport.width, gap)
    const right = clampAxis(viewport.width - size - gap, size, viewport.width, gap)
    const top = clampAxis(gap, size, viewport.height, gap)
    const bottom = clampAxis(viewport.height - size - gap, size, viewport.height, gap)
    const nearest = [
        {distance: Math.abs(clamped.x - left), point: {x: left, y: clamped.y}},
        {distance: Math.abs(clamped.x - right), point: {x: right, y: clamped.y}},
        {distance: Math.abs(clamped.y - top), point: {x: clamped.x, y: top}},
        {distance: Math.abs(clamped.y - bottom), point: {x: clamped.x, y: bottom}}
    ].reduce((best, candidate) => (candidate.distance < best.distance ? candidate : best))
    return nearest.point
}

export function isLiquidOrbDrag(dx: number, dy: number, threshold = LIQUID_ORB_DRAG_THRESHOLD) {
    return dx * dx + dy * dy >= threshold * threshold
}

function browserStorage(): Storage | null {
    if (typeof window === 'undefined') return null
    try {
        return window.localStorage
    } catch {
        return null
    }
}

export function liquidOrbDockStorageKey(scopeKey: string): string {
    return `${LIQUID_ORB_DOCK_STORAGE_KEY}:${encodeURIComponent(scopeKey.trim() || 'default')}`
}

export function readLiquidOrbDock(
    scopeKey: string,
    storage: Pick<Storage, 'getItem'> | null = browserStorage()
): LiquidOrbDockPoint | null {
    try {
        const raw = storage?.getItem(liquidOrbDockStorageKey(scopeKey))
        if (!raw) return null
        const parsed = JSON.parse(raw) as Partial<LiquidOrbDockPoint>
        if (!Number.isFinite(parsed.x) || !Number.isFinite(parsed.y)) return null
        return {x: parsed.x as number, y: parsed.y as number}
    } catch {
        return null
    }
}

export function writeLiquidOrbDock(
    scopeKey: string,
    point: LiquidOrbDockPoint,
    storage: Pick<Storage, 'setItem'> | null = browserStorage()
) {
    try {
        storage?.setItem(liquidOrbDockStorageKey(scopeKey), JSON.stringify(point))
    } catch {}
}
