import type {CanvasNode} from '@/types'
import {nodeDimensions} from '@/utils/studio/node-lod'

export interface NodeRect {
    x: number
    y: number
    width: number
    height: number
}

export const NODE_PLACEMENT_GAP = 80

export function nodeRectsOverlap(
    a: NodeRect,
    b: NodeRect,
    gap = NODE_PLACEMENT_GAP
): boolean {
    return !(
        a.x + a.width + gap <= b.x ||
        b.x + b.width + gap <= a.x ||
        a.y + a.height + gap <= b.y ||
        b.y + b.height + gap <= a.y
    )
}

export function centerNodeAtPoint(
    point: { x: number; y: number },
    size: { width: number; height: number },
    trailingHeight = 0
): { x: number; y: number } {
    return {
        x: point.x - size.width / 2,
        y: point.y - (size.height + trailingHeight) / 2
    }
}

export function placeNodeWithoutOverlap(
    desired: { x: number; y: number },
    size: { width: number; height: number },
    occupied: NodeRect[],
    gap = NODE_PLACEMENT_GAP
): { x: number; y: number } {
    const candidate = {x: desired.x, y: desired.y, width: size.width, height: size.height}
    if (!occupied.some((rect) => nodeRectsOverlap(candidate, rect, gap))) {
        return {x: desired.x, y: desired.y}
    }

    const stepY = Math.max(48, Math.round(size.height * 0.35))
    const stepX = Math.max(48, Math.round(size.width * 0.35))
    const maxRing = 24
    for (let ring = 1; ring <= maxRing; ring += 1) {
        for (let dy = 0; dy <= ring; dy += 1) {
            const offsets = [
                {x: 0, y: dy * stepY},
                {x: ring * stepX, y: dy * stepY},
                {x: -ring * stepX, y: dy * stepY},
                {x: dy * stepX, y: ring * stepY},
                {x: -dy * stepX, y: ring * stepY}
            ]
            for (const offset of offsets) {
                const next = {
                    x: desired.x + offset.x,
                    y: desired.y + offset.y,
                    width: size.width,
                    height: size.height
                }
                if (!occupied.some((rect) => nodeRectsOverlap(next, rect, gap))) {
                    return {x: next.x, y: next.y}
                }
            }
        }
    }
    return {
        x: desired.x,
        y: desired.y + occupied.length * (size.height + gap)
    }
}

export function placeNodeBeside(
    anchor: NodeRect,
    size: { width: number; height: number },
    occupied: NodeRect[],
    direction: 'left' | 'right' = 'right'
): { x: number; y: number } {
    const gap = NODE_PLACEMENT_GAP
    const next = {
        ...size,
        x: direction === 'right' ? anchor.x + anchor.width + gap : anchor.x - gap - size.width,
        y: anchor.y
    }
    const row = [...occupied].sort((a, b) => direction === 'right' ? a.x - b.x : b.x + b.width - a.x - a.width)
    for (const rect of row) {
        if (nodeRectsOverlap(next, rect, gap)) {
            next.x = direction === 'right' ? rect.x + rect.width + gap : rect.x - size.width - gap
        }
    }
    return {x: next.x, y: next.y}
}

export function toNodeRect(node: Pick<CanvasNode, 'position' | 'data'>): NodeRect {
    const size = nodeDimensions(node)
    return {
        x: node.position.x,
        y: node.position.y,
        width: size.width,
        height: size.height
    }
}

export function placeNewNodesWithoutOverlap(
    nodes: CanvasNode[],
    isNew: (node: CanvasNode) => boolean,
    gap = NODE_PLACEMENT_GAP
): CanvasNode[] {
    const occupied: NodeRect[] = nodes
        .filter((node) => !isNew(node))
        .map((node) => toNodeRect(node))
    return nodes.map((node) => {
        if (!isNew(node)) return node
        const size = nodeDimensions(node)
        const position = placeNodeWithoutOverlap(node.position, size, occupied, gap)
        occupied.push({...position, width: size.width, height: size.height})
        if (position.x === node.position.x && position.y === node.position.y) return node
        return {...node, position}
    })
}

export function packNodesWithoutOverlap(
    nodes: CanvasNode[],
    gap = NODE_PLACEMENT_GAP
): CanvasNode[] {
    const order = nodes
        .map((node, index) => ({index, x: node.position.x, y: node.position.y, id: node.id}))
        .sort((a, b) => a.x - b.x || a.y - b.y || a.id.localeCompare(b.id))
    const occupied: NodeRect[] = []
    const next = nodes.slice()
    for (const item of order) {
        const node = next[item.index]
        const size = nodeDimensions(node)
        const position = placeNodeWithoutOverlap(node.position, size, occupied, gap)
        occupied.push({...position, width: size.width, height: size.height})
        if (position.x !== node.position.x || position.y !== node.position.y) {
            next[item.index] = {...node, position}
        }
    }
    return next
}
