import type { StudioCanvasNode } from '@/types/studio'
import { studioNodeDimensions } from './studioNodeLod'

export type StudioArrangement = 'grid' | 'horizontal' | 'vertical'

export type StudioNodeAlignment =
  | 'left'
  | 'center-x'
  | 'right'
  | 'top'
  | 'center-y'
  | 'bottom'
  | 'distribute-x'
  | 'distribute-y'

export interface SelectionScreenRect {
  left: number
  top: number
  right: number
  bottom: number
  width: number
  height: number
}

export interface SelectionToolbarPosition {
  left: number
  top: number
  width: number
  height: number
  placement: 'top' | 'bottom'
}

const VIEWPORT_MARGIN = 16
const TOOLBAR_GAP = 8
const NODE_GAP = 24

export function placeStudioSelectionToolbar(
  selection: SelectionScreenRect,
  viewport: SelectionScreenRect,
  size: { width: number; height: number }
): SelectionToolbarPosition {
  const centeredLeft = selection.left + (selection.width - size.width) / 2
  const topCandidate = selection.top - TOOLBAR_GAP - size.height
  const placement = topCandidate >= viewport.top + VIEWPORT_MARGIN ? 'top' : 'bottom'
  const top = placement === 'top' ? topCandidate : selection.bottom + TOOLBAR_GAP
  return {
    left: clamp(centeredLeft, viewport.left + VIEWPORT_MARGIN, viewport.right - size.width - VIEWPORT_MARGIN),
    top: clamp(top, viewport.top + VIEWPORT_MARGIN, viewport.bottom - size.height - VIEWPORT_MARGIN),
    width: size.width,
    height: size.height,
    placement
  }
}

export function arrangeStudioNodes(
  nodes: StudioCanvasNode[],
  selectedIds: string[],
  arrangement: StudioArrangement
): StudioCanvasNode[] {
  const selected = new Set(selectedIds)
  const items = nodes
    .filter((node) => selected.has(node.id))
    .sort((a, b) => a.position.y - b.position.y || a.position.x - b.position.x || a.id.localeCompare(b.id))
  if (items.length < 2) return nodes

  const bounds = selectionBounds(items)
  const maxWidth = Math.max(...items.map((node) => studioNodeDimensions(node).width))
  const maxHeight = Math.max(...items.map((node) => studioNodeDimensions(node).height))
  const positions = new Map<string, { x: number; y: number }>()

  if (arrangement === 'grid') {
    const columns = Math.ceil(Math.sqrt(items.length))
    items.forEach((node, index) => {
      positions.set(node.id, {
        x: bounds.left + (index % columns) * (maxWidth + NODE_GAP),
        y: bounds.top + Math.floor(index / columns) * (maxHeight + NODE_GAP)
      })
    })
  } else if (arrangement === 'horizontal') {
    const centerY = (bounds.top + bounds.bottom) / 2
    let cursorX = bounds.left
    for (const node of items) {
      const size = studioNodeDimensions(node)
      positions.set(node.id, { x: cursorX, y: centerY - size.height / 2 })
      cursorX += size.width + NODE_GAP
    }
  } else {
    const centerX = (bounds.left + bounds.right) / 2
    let cursorY = bounds.top
    for (const node of items) {
      const size = studioNodeDimensions(node)
      positions.set(node.id, { x: centerX - size.width / 2, y: cursorY })
      cursorY += size.height + NODE_GAP
    }
  }

  return nodes.map((node) => {
    const position = positions.get(node.id)
    return position ? { ...node, position } : node
  })
}

export function alignStudioNodes(
  nodes: StudioCanvasNode[],
  selectedIds: string[],
  alignment: StudioNodeAlignment
): StudioCanvasNode[] {
  const selected = new Set(selectedIds)
  const items = nodes.filter((node) => selected.has(node.id))
  const minimum = alignment === 'distribute-x' || alignment === 'distribute-y' ? 3 : 2
  if (items.length < minimum) return nodes

  const positions = new Map<string, { x: number; y: number }>()
  if (alignment === 'distribute-x' || alignment === 'distribute-y') {
    const horizontal = alignment === 'distribute-x'
    const sorted = [...items].sort((a, b) => {
      const primary = horizontal ? a.position.x - b.position.x : a.position.y - b.position.y
      if (primary) return primary
      const secondary = horizontal ? a.position.y - b.position.y : a.position.x - b.position.x
      return secondary || a.id.localeCompare(b.id)
    })
    const first = sorted[0]!
    const last = sorted[sorted.length - 1]!
    const firstSize = studioNodeDimensions(first)
    const lastSize = studioNodeDimensions(last)
    const span = horizontal
      ? last.position.x + lastSize.width - first.position.x
      : last.position.y + lastSize.height - first.position.y
    const totalSize = sorted.reduce((sum, node) => {
      const size = studioNodeDimensions(node)
      return sum + (horizontal ? size.width : size.height)
    }, 0)
    const gap = (span - totalSize) / (sorted.length - 1)
    let cursor = horizontal ? first.position.x : first.position.y
    for (const node of sorted) {
      const size = studioNodeDimensions(node)
      positions.set(node.id, horizontal
        ? { x: cursor, y: node.position.y }
        : { x: node.position.x, y: cursor })
      cursor += (horizontal ? size.width : size.height) + gap
    }
  } else {
    const bounds = selectionBounds(items)
    for (const node of items) {
      const size = studioNodeDimensions(node)
      if (alignment === 'left') positions.set(node.id, { x: bounds.left, y: node.position.y })
      else if (alignment === 'center-x') {
        positions.set(node.id, { x: (bounds.left + bounds.right) / 2 - size.width / 2, y: node.position.y })
      } else if (alignment === 'right') positions.set(node.id, { x: bounds.right - size.width, y: node.position.y })
      else if (alignment === 'top') positions.set(node.id, { x: node.position.x, y: bounds.top })
      else if (alignment === 'center-y') {
        positions.set(node.id, { x: node.position.x, y: (bounds.top + bounds.bottom) / 2 - size.height / 2 })
      } else positions.set(node.id, { x: node.position.x, y: bounds.bottom - size.height })
    }
  }

  let changed = false
  const next = nodes.map((node) => {
    const position = positions.get(node.id)
    if (!position || (position.x === node.position.x && position.y === node.position.y)) return node
    changed = true
    return { ...node, position }
  })
  return changed ? next : nodes
}

function selectionBounds(nodes: StudioCanvasNode[]) {
  const left = Math.min(...nodes.map((node) => node.position.x))
  const top = Math.min(...nodes.map((node) => node.position.y))
  const right = Math.max(...nodes.map((node) => node.position.x + studioNodeDimensions(node).width))
  const bottom = Math.max(...nodes.map((node) => node.position.y + studioNodeDimensions(node).height))
  return { left, top, right, bottom }
}

function clamp(value: number, min: number, max: number): number {
  return Math.max(min, Math.min(value, Math.max(min, max)))
}
