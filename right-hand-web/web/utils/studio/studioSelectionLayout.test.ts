import { describe, expect, it } from 'vitest'
import type { StudioCanvasNode } from '@/types/studio'
import { createStudioNode } from './studioGraph'
import { studioNodeDimensions } from './studioNodeLod'
import { alignStudioNodes, arrangeStudioNodes, placeStudioSelectionToolbar } from './studioSelectionLayout'

function image(id: string, x: number, y: number): StudioCanvasNode {
  return {
    ...createStudioNode('image', { x, y }, { title: id }),
    id
  }
}

describe('studio node arrangement', () => {
  const nodes = [
    image('c', 120, 300),
    image('a', 0, 0),
    image('b', 420, 120)
  ]

  it('returns the same array when fewer than two nodes are selected', () => {
    expect(arrangeStudioNodes(nodes, ['a'], 'grid')).toBe(nodes)
    expect(arrangeStudioNodes(nodes, [], 'horizontal')).toBe(nodes)
  })

  it('lays out a grid from the original top-left bounds with max node size cells', () => {
    const size = studioNodeDimensions(nodes[0]!)
    const result = arrangeStudioNodes(nodes, ['a', 'b', 'c'], 'grid')
    const byId = new Map(result.map((node) => [node.id, node.position]))
    expect(byId.get('a')).toEqual({ x: 0, y: 0 })
    expect(byId.get('b')).toEqual({ x: size.width + 24, y: 0 })
    expect(byId.get('c')).toEqual({ x: 0, y: size.height + 24 })
  })

  it('lays out horizontal rows centered on the original vertical middle', () => {
    const size = studioNodeDimensions(nodes[0]!)
    const result = arrangeStudioNodes(nodes, ['a', 'b', 'c'], 'horizontal')
    const byId = new Map(result.map((node) => [node.id, node.position]))
    const centerY = (0 + 300 + size.height) / 2
    expect(byId.get('a')).toEqual({ x: 0, y: centerY - size.height / 2 })
    expect(byId.get('b')).toEqual({ x: size.width + 24, y: centerY - size.height / 2 })
    expect(byId.get('c')).toEqual({ x: (size.width + 24) * 2, y: centerY - size.height / 2 })
  })

  it('lays out vertical columns centered on the original horizontal middle', () => {
    const size = studioNodeDimensions(nodes[0]!)
    const result = arrangeStudioNodes(nodes, ['a', 'b', 'c'], 'vertical')
    const byId = new Map(result.map((node) => [node.id, node.position]))
    const centerX = (0 + 420 + size.width) / 2
    expect(byId.get('a')).toEqual({ x: centerX - size.width / 2, y: 0 })
    expect(byId.get('b')).toEqual({ x: centerX - size.width / 2, y: size.height + 24 })
    expect(byId.get('c')).toEqual({ x: centerX - size.width / 2, y: (size.height + 24) * 2 })
  })
})

describe('studio node alignment and distribution', () => {
  function node(kind: 'image' | 'note' | 'director' | 'voice', id: string, x: number, y: number): StudioCanvasNode {
    return {
      ...createStudioNode(kind, { x, y }, { title: id }),
      id
    }
  }

  const nodes = [
    node('note', 'a', 0, 0),
    node('director', 'b', 300, 200),
    node('voice', 'c', 600, 500)
  ]
  const positionsOf = (items: StudioCanvasNode[]) =>
    new Map(items.map((item) => [item.id, item.position]))

  it('returns the same array when the selection is too small or already aligned', () => {
    expect(alignStudioNodes(nodes, ['a'], 'left')).toBe(nodes)
    expect(alignStudioNodes(nodes, ['a', 'b'], 'distribute-x')).toBe(nodes)
    const aligned = alignStudioNodes(nodes, ['a', 'b', 'c'], 'left')
    expect(alignStudioNodes(aligned, ['a', 'b', 'c'], 'left')).toBe(aligned)
  })

  it('aligns selected nodes to the selection bounds on each axis', () => {
    const left = positionsOf(alignStudioNodes(nodes, ['a', 'b', 'c'], 'left'))
    expect(left.get('a')).toEqual({ x: 0, y: 0 })
    expect(left.get('b')).toEqual({ x: 0, y: 200 })
    expect(left.get('c')).toEqual({ x: 0, y: 500 })

    const centerX = positionsOf(alignStudioNodes(nodes, ['a', 'b', 'c'], 'center-x'))
    expect(centerX.get('a')).toEqual({ x: 334, y: 0 })
    expect(centerX.get('b')).toEqual({ x: 314, y: 200 })
    expect(centerX.get('c')).toEqual({ x: 300, y: 500 })

    const right = positionsOf(alignStudioNodes(nodes, ['a', 'b', 'c'], 'right'))
    expect(right.get('a')).toEqual({ x: 668, y: 0 })
    expect(right.get('b')).toEqual({ x: 628, y: 200 })
    expect(right.get('c')).toEqual({ x: 600, y: 500 })

    const top = positionsOf(alignStudioNodes(nodes, ['a', 'b', 'c'], 'top'))
    expect(top.get('a')).toEqual({ x: 0, y: 0 })
    expect(top.get('b')).toEqual({ x: 300, y: 0 })
    expect(top.get('c')).toEqual({ x: 600, y: 0 })

    const centerY = positionsOf(alignStudioNodes(nodes, ['a', 'b', 'c'], 'center-y'))
    expect(centerY.get('a')).toEqual({ x: 0, y: 230 })
    expect(centerY.get('b')).toEqual({ x: 300, y: 222 })
    expect(centerY.get('c')).toEqual({ x: 600, y: 250 })

    const bottom = positionsOf(alignStudioNodes(nodes, ['a', 'b', 'c'], 'bottom'))
    expect(bottom.get('a')).toEqual({ x: 0, y: 460 })
    expect(bottom.get('b')).toEqual({ x: 300, y: 444 })
    expect(bottom.get('c')).toEqual({ x: 600, y: 500 })
  })

  it('distributes selected nodes with equal gaps while keeping the outer bounds', () => {
    const horizontal = positionsOf(alignStudioNodes(nodes, ['a', 'b', 'c'], 'distribute-x'))
    expect(horizontal.get('a')).toEqual({ x: 0, y: 0 })
    expect(horizontal.get('b')).toEqual({ x: 280, y: 200 })
    expect(horizontal.get('c')).toEqual({ x: 600, y: 500 })

    const vertical = positionsOf(alignStudioNodes(nodes, ['a', 'b', 'c'], 'distribute-y'))
    expect(vertical.get('a')).toEqual({ x: 0, y: 0 })
    expect(vertical.get('b')).toEqual({ x: 300, y: 242 })
    expect(vertical.get('c')).toEqual({ x: 600, y: 500 })
  })
})

describe('selection toolbar placement', () => {
  const viewport = { left: 0, top: 0, right: 1200, bottom: 800, width: 1200, height: 800 }

  it('places the toolbar above the selection when there is room and clamps horizontally', () => {
    const position = placeStudioSelectionToolbar(
      { left: 2, top: 100, right: 202, bottom: 220, width: 200, height: 120 },
      viewport,
      { width: 280, height: 40 }
    )
    expect(position.placement).toBe('top')
    expect(position.left).toBe(16)
    expect(position.top).toBe(52)
  })

  it('flips below for selections touching the top edge', () => {
    const position = placeStudioSelectionToolbar(
      { left: 300, top: 10, right: 500, bottom: 130, width: 200, height: 120 },
      viewport,
      { width: 200, height: 40 }
    )
    expect(position.placement).toBe('bottom')
    expect(position.top).toBe(138)
  })
})
