export interface AlignmentRect {
    id: string
    x: number
    y: number
    width: number
    height: number
}

export interface AlignmentResult {
    dx: number
    dy: number
    verticalGuide?: number
    horizontalGuide?: number
    verticalGuides: number[]
    horizontalGuides: number[]
    verticalAnchor?: 'left' | 'center' | 'right'
    horizontalAnchor?: 'top' | 'center' | 'bottom'
}

const X_ANCHORS = [
    ['left', (rect: AlignmentRect) => rect.x],
    ['center', (rect: AlignmentRect) => rect.x + rect.width / 2],
    ['right', (rect: AlignmentRect) => rect.x + rect.width]
] as const

const Y_ANCHORS = [
    ['top', (rect: AlignmentRect) => rect.y],
    ['center', (rect: AlignmentRect) => rect.y + rect.height / 2],
    ['bottom', (rect: AlignmentRect) => rect.y + rect.height]
] as const

export function findAlignment(moving: AlignmentRect, candidates: AlignmentRect[], threshold: number): AlignmentResult {
    let bestX: {delta: number; guide: number; anchor: AlignmentResult['verticalAnchor']} | null = null
    let bestY: {delta: number; guide: number; anchor: AlignmentResult['horizontalAnchor']} | null = null

    for (const candidate of candidates) {
        for (const [anchor, read] of X_ANCHORS) {
            const delta = read(candidate) - read(moving)
            if (Math.abs(delta) <= threshold && (!bestX || Math.abs(delta) < Math.abs(bestX.delta))) {
                bestX = {delta, guide: read(candidate), anchor}
            }
        }
        for (const [anchor, read] of Y_ANCHORS) {
            const delta = read(candidate) - read(moving)
            if (Math.abs(delta) <= threshold && (!bestY || Math.abs(delta) < Math.abs(bestY.delta))) {
                bestY = {delta, guide: read(candidate), anchor}
            }
        }
    }

    const verticalGuides = bestX
        ? uniqueGuides(
              candidates.flatMap((candidate) =>
                  X_ANCHORS.flatMap(([, read]) => {
                      const delta = read(candidate) - read(moving)
                      return Math.abs(delta - bestX.delta) < 0.01 ? [read(candidate)] : []
                  })
              )
          )
        : []
    const horizontalGuides = bestY
        ? uniqueGuides(
              candidates.flatMap((candidate) =>
                  Y_ANCHORS.flatMap(([, read]) => {
                      const delta = read(candidate) - read(moving)
                      return Math.abs(delta - bestY.delta) < 0.01 ? [read(candidate)] : []
                  })
              )
          )
        : []

    return {
        dx: bestX?.delta ?? 0,
        dy: bestY?.delta ?? 0,
        verticalGuide: bestX?.guide,
        horizontalGuide: bestY?.guide,
        verticalGuides,
        horizontalGuides,
        verticalAnchor: bestX?.anchor,
        horizontalAnchor: bestY?.anchor
    }
}

function uniqueGuides(guides: number[]): number[] {
    return [...new Set(guides.map((guide) => Number(guide.toFixed(4))))].sort((a, b) => a - b)
}

export function boundsOfRects(rects: AlignmentRect[]): AlignmentRect | null {
    if (!rects.length) return null
    const left = Math.min(...rects.map((rect) => rect.x))
    const top = Math.min(...rects.map((rect) => rect.y))
    const right = Math.max(...rects.map((rect) => rect.x + rect.width))
    const bottom = Math.max(...rects.map((rect) => rect.y + rect.height))
    return {id: 'selection', x: left, y: top, width: right - left, height: bottom - top}
}
