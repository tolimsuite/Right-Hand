import {nodeVisualRect} from './node-visual-bounds'

export const NODE_AGENT_DOCK_WIDTH_PX = 660
export const NODE_AGENT_DOCK_MAX_HEIGHT_PX = 400
export const NODE_LIGHTING_DOCK_WIDTH_PX = 550
export const NODE_LIGHTING_DOCK_HEIGHT_PX = 400
export const NODE_MULTI_ANGLE_DOCK_WIDTH_PX = 680
export const NODE_MULTI_ANGLE_DOCK_HEIGHT_PX = 420
export const NODE_HD_DOCK_WIDTH_PX = 520
export const NODE_HD_DOCK_HEIGHT_PX = 260
export const NODE_AGENT_DOCK_GAP_PX = 12
export const NODE_AGENT_DOCK_EXPAND_ONLY_THRESHOLD_PX = 160
export const NODE_AGENT_DOCK_RECOVERY_HEIGHT_PX = 64
export const NODE_AGENT_DOCK_RESTING_HEIGHT_PX = 14 + 16 + 32 + 11 + 88 + 11 + 36

export type AgentDockPlacement = 'bottom' | 'top' | 'center'
export type NodeAgentDockMode = 'composer' | 'emotion' | 'lighting' | 'multiAngle' | 'hd' | 'videoDepth' | 'audio'

export interface AgentDockRect {
    left: number
    top: number
    right: number
    bottom: number
    width: number
    height: number
}

export interface AgentDockPosition {
    left: number
    top: number
    width: number
    height: number
    placement: AgentDockPlacement
}

const VIEWPORT_MARGIN = 16

export function placeCenteredNodeComposer(
    viewport: AgentDockRect,
    size: {width: number; height: number} = {width: 920, height: 760}
): AgentDockPosition {
    const maxWidth = Math.max(1, viewport.width - VIEWPORT_MARGIN * 2)
    const maxHeight = Math.max(1, viewport.height - VIEWPORT_MARGIN * 2)
    const width = clamp(size.width, Math.min(440, maxWidth), maxWidth)
    const height = clamp(size.height, Math.min(270, maxHeight), maxHeight)
    return {
        left: viewport.left + (viewport.width - width) / 2,
        top: viewport.top + (viewport.height - height) / 2,
        width,
        height,
        placement: 'center'
    }
}

export function resolveNodeAgentDockSize(
    measured: Pick<AgentDockRect, 'width' | 'height'>,
    mode: NodeAgentDockMode = 'composer'
): {width: number; height: number} {
    if (mode === 'emotion') return {width: 600, height: Math.max(measured.height, 410)}
    if (mode === 'videoDepth') return {width: 350, height: Math.max(measured.height, 176)}
    if (mode === 'audio') return {width: 440, height: Math.max(measured.height, 56)}
    if (mode === 'lighting') {
        return {
            width: NODE_LIGHTING_DOCK_WIDTH_PX,
            height: NODE_LIGHTING_DOCK_HEIGHT_PX
        }
    }
    if (mode === 'multiAngle') {
        return {
            width: NODE_MULTI_ANGLE_DOCK_WIDTH_PX,
            height: NODE_MULTI_ANGLE_DOCK_HEIGHT_PX
        }
    }
    if (mode === 'hd') {
        return {
            width: NODE_HD_DOCK_WIDTH_PX,
            height: NODE_HD_DOCK_HEIGHT_PX
        }
    }
    return {
        width: NODE_AGENT_DOCK_WIDTH_PX,
        height: Math.min(NODE_AGENT_DOCK_MAX_HEIGHT_PX, Math.max(measured.height, NODE_AGENT_DOCK_RESTING_HEIGHT_PX))
    }
}

export function placeNodeAgentDock(
    selection: AgentDockRect,
    viewport: AgentDockRect,
    size: {width: number; height: number}
): AgentDockPosition {
    const width = Math.min(size.width, Math.max(1, viewport.width - VIEWPORT_MARGIN * 2))
    const height = size.height
    const centeredLeft = selection.left + selection.width / 2 - width / 2
    const left = clamp(centeredLeft, viewport.left + VIEWPORT_MARGIN, viewport.right - width - VIEWPORT_MARGIN)
    const top = selection.bottom + NODE_AGENT_DOCK_GAP_PX

    return {left, top, width, height, placement: 'bottom'}
}

export function placeNodeCreationDock(
    selection: AgentDockRect,
    viewport: AgentDockRect,
    size: {width: number; height: number},
    options: {expanded?: boolean; constrainAvailableHeight?: boolean} = {}
): NodeAgentExpandedPosition {
    const height = options.expanded ? Math.max(size.height, 430) : Math.max(1, size.height)
    const position = placeNodeAgentDock(selection, viewport, {...size, height})
    const below = viewport.bottom - VIEWPORT_MARGIN - position.top
    return {
        ...position,
        availableHeight: options.constrainAvailableHeight ? Math.max(1, below) : Math.max(height, below)
    }
}

export function nodeDockRevealOffset(selection: AgentDockRect, viewport: AgentDockRect): number {
    if (selection.top >= viewport.bottom || selection.bottom <= viewport.top) return 0
    const height = Math.min(NODE_AGENT_DOCK_RESTING_HEIGHT_PX, viewport.height * 0.45)
    return Math.max(0, selection.bottom + NODE_AGENT_DOCK_GAP_PX + height + VIEWPORT_MARGIN - viewport.bottom)
}

export function placeExpandedNodeAgentDock(
    selection: AgentDockRect,
    viewport: AgentDockRect,
    measured: {width: number; height: number}
): NodeAgentExpandedPosition {
    const base = placeNodeAgentDock(selection, viewport, measured)
    const below = viewport.bottom - base.top - VIEWPORT_MARGIN
    const above = selection.top - viewport.top - NODE_AGENT_DOCK_GAP_PX - VIEWPORT_MARGIN
    if (below >= 320 || below >= above) {
        return {...base, availableHeight: Math.max(140, below)}
    }
    const availableHeight = Math.max(140, above)
    const desiredHeight = Math.min(640, Math.max(measured.height, 430), viewport.height * 0.72, availableHeight)
    return {
        ...base,
        top: selection.top - NODE_AGENT_DOCK_GAP_PX - desiredHeight,
        placement: 'top',
        availableHeight
    }
}

export interface NodeAgentExpandedPosition extends AgentDockPosition {
    availableHeight: number
}

export type NodeAgentDockViewportLayout = 'full' | 'scroll' | 'expand-only'

export function resolveNodeAgentDockViewportLayout(
    availableHeight: number,
    desiredHeight: number,
    companionHeight = 0
): NodeAgentDockViewportLayout {
    const composerHeight = availableHeight - Math.max(0, companionHeight)
    if (composerHeight < NODE_AGENT_DOCK_EXPAND_ONLY_THRESHOLD_PX) return 'expand-only'
    return availableHeight < desiredHeight ? 'scroll' : 'full'
}

export function placeVisibleNodeAgentDock(
    selection: AgentDockRect,
    viewport: AgentDockRect,
    size: {width: number; height: number},
    reservedAbove?: AgentDockRect | null
): NodeAgentExpandedPosition {
    const marginX = Math.min(VIEWPORT_MARGIN, Math.max(0, (viewport.width - 1) / 2))
    const marginY = Math.min(VIEWPORT_MARGIN, Math.max(0, (viewport.height - 1) / 2))
    const viewportHeight = Math.max(1, viewport.height - marginY * 2)
    const width = Math.min(size.width, Math.max(1, viewport.width - marginX * 2))
    const height = Math.min(size.height, viewportHeight)
    const minTop = viewport.top + marginY
    const maxBottom = viewport.bottom - marginY
    const belowTop = selection.bottom + NODE_AGENT_DOCK_GAP_PX
    const aboveBottom = Math.min(
        selection.top - NODE_AGENT_DOCK_GAP_PX,
        reservedAbove ? reservedAbove.top - NODE_AGENT_DOCK_GAP_PX : Number.POSITIVE_INFINITY
    )
    const below = Math.max(0, maxBottom - belowTop)
    const above = Math.max(0, aboveBottom - minTop)
    const placement: AgentDockPlacement =
        below >= height ? 'bottom' : above >= height ? 'top' : below >= above ? 'bottom' : 'top'
    const available = placement === 'bottom' ? below : above
    const visibleHeight = available >= 140 ? Math.min(height, available) : height
    const top = clamp(
        placement === 'bottom' ? belowTop : aboveBottom - visibleHeight,
        minTop,
        maxBottom - visibleHeight
    )
    return {
        left: clamp(
            selection.left + selection.width / 2 - width / 2,
            viewport.left + marginX,
            viewport.right - width - marginX
        ),
        top,
        width,
        height: visibleHeight,
        placement,
        availableHeight: Math.min(
            viewportHeight,
            Math.max(visibleHeight, placement === 'top' && top + height <= aboveBottom ? above : maxBottom - top)
        )
    }
}

export function rectsOverlap(
    a: Pick<AgentDockRect, 'left' | 'top' | 'right' | 'bottom'>,
    b: Pick<AgentDockRect, 'left' | 'top' | 'right' | 'bottom'>,
    gap = 0
): boolean {
    return !(a.right + gap <= b.left || b.right + gap <= a.left || a.bottom + gap <= b.top || b.bottom + gap <= a.top)
}

export function measureNodesInCanvas(canvas: HTMLElement, nodeIds: string[]): AgentDockRect | null {
    if (!nodeIds.length) return null
    const canvasRect = canvas.getBoundingClientRect()
    let left = Number.POSITIVE_INFINITY
    let top = Number.POSITIVE_INFINITY
    let right = Number.NEGATIVE_INFINITY
    let bottom = Number.NEGATIVE_INFINITY
    let found = false
    for (const id of nodeIds) {
        const safeId =
            typeof CSS !== 'undefined' && typeof CSS.escape === 'function'
                ? CSS.escape(id)
                : id.replace(/\\/g, '\\\\').replace(/"/g, '\\"')
        const element = canvas.querySelector(`.react-flow__node[data-id="${safeId}"]`)
        if (!(element instanceof HTMLElement)) continue
        const rect = nodeVisualRect(element)
        found = true
        left = Math.min(left, rect.left - canvasRect.left)
        top = Math.min(top, rect.top - canvasRect.top)
        right = Math.max(right, rect.right - canvasRect.left)
        bottom = Math.max(bottom, rect.bottom - canvasRect.top)
    }
    if (!found) return null
    return {
        left,
        top,
        right,
        bottom,
        width: right - left,
        height: bottom - top
    }
}

function clamp(value: number, min: number, max: number): number {
    return Math.max(min, Math.min(value, Math.max(min, max)))
}
