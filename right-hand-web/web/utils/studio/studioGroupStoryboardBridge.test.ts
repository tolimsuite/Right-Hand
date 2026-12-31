import { describe, expect, it } from 'vitest'
import type { StudioCanvasNode } from '@/types/studio'
import { createStudioNode } from './studioGraph'
import {
  STUDIO_GRID_STORYBOARD_MERGE_TOOLTIP,
  buildMergedGridStoryboardFromNodes,
  canMergeNodesToGridStoryboard,
  resolveMergeGridDimensions,
  sortNodesForGridFill
} from './studioGroupStoryboardBridge'

const flowBinding: NonNullable<StudioCanvasNode['data']['flowBinding']> = {
  role: 'step',
  step: 'storyboard-script',
  entityType: 'storyboard',
  projectId: 1,
  episodeId: 0,
  bindingKey: 'binding'
}

function image(id: string, x: number, y: number, data: Partial<StudioCanvasNode['data']> = {}): StudioCanvasNode {
  return {
    ...createStudioNode('image', { x, y }, { title: id, ...data }),
    id
  }
}

describe('grid storyboard merge eligibility', () => {
  it('accepts 2 to 25 image nodes', () => {
    expect(canMergeNodesToGridStoryboard([image('a', 0, 0), image('b', 1, 0)])).toEqual({ ok: true })
    expect(resolveMergeGridDimensions(4)).toEqual({ rows: 2, columns: 2 })
    expect(resolveMergeGridDimensions(5)).toEqual({ rows: 3, columns: 3 })
    expect(resolveMergeGridDimensions(17)).toEqual({ rows: 5, columns: 5 })
  })

  it('rejects count, non-image, flow binding and grid storyboard nodes', () => {
    expect(canMergeNodesToGridStoryboard([image('a', 0, 0)])).toEqual({
      ok: false,
      reason: STUDIO_GRID_STORYBOARD_MERGE_TOOLTIP
    })
    expect(canMergeNodesToGridStoryboard(Array.from({ length: 26 }, (_, index) => image(`n${index}`, index, 0)))).toEqual({
      ok: false,
      reason: STUDIO_GRID_STORYBOARD_MERGE_TOOLTIP
    })
    const video = createStudioNode('video', { x: 0, y: 0 })
    expect(canMergeNodesToGridStoryboard([image('a', 0, 0), video]).ok).toBe(false)
    expect(canMergeNodesToGridStoryboard([
      image('a', 0, 0, { flowBinding }),
      image('b', 1, 0)
    ])).toEqual({ ok: false, reason: '流程实体节点不能在画布中合并为分镜组' })
    const grid = image('grid', 0, 0, { imagePurpose: 'grid_storyboard' })
    expect(canMergeNodesToGridStoryboard([grid, image('b', 1, 0)])).toEqual({
      ok: false,
      reason: '分镜组节点不能再次合并为分镜组'
    })
  })
})

describe('building merged grid storyboard payload', () => {
  it('sorts rows by y then x and preserves cell positions and resource ids', () => {
    const nodes = [
      image('bottom', 0, 400, { mediaUrl: 'https://example.test/c.png', canvasPrimaryResourceId: '103' }),
      image('top-right', 420, 0, { mediaUrl: 'https://example.test/b.png', canvasResourceIds: ['102'] }),
      image('top-left', 0, 0, { mediaUrl: 'https://example.test/a.png', canvasPrimaryResourceId: '101' }),
      image('empty', 420, 400)
    ]
    expect(sortNodesForGridFill(nodes).map((node) => node.id)).toEqual(['top-left', 'top-right', 'bottom', 'empty'])
    const built = buildMergedGridStoryboardFromNodes(nodes)
    expect(built).not.toBeNull()
    expect(built!.rows).toBe(2)
    expect(built!.columns).toBe(2)
    expect(built!.position).toEqual({ x: 0, y: 0 })
    expect(built!.title).toBe('分镜组 4 个节点')
    expect(built!.removeNodeIds).toEqual(['top-left', 'top-right', 'bottom', 'empty'])
    const cells = built!.gridStoryboard.cells
    expect(cells.map((cell) => [cell.row, cell.col, cell.status])).toEqual([
      [0, 0, 'success'],
      [0, 1, 'success'],
      [1, 0, 'success'],
      [1, 1, 'empty']
    ])
    expect(cells.slice(0, 3).map((cell) => [cell.mediaUrl, cell.resourceId, cell.title])).toEqual([
      ['https://example.test/a.png', '101', 'top-left'],
      ['https://example.test/b.png', '102', 'top-right'],
      ['https://example.test/c.png', '103', 'bottom']
    ])
    expect(cells[3]?.mediaUrl).toBeUndefined()
  })

  it('returns null when nodes cannot be merged', () => {
    expect(buildMergedGridStoryboardFromNodes([image('a', 0, 0)])).toBeNull()
    expect(buildMergedGridStoryboardFromNodes([
      image('a', 0, 0, { flowBinding }),
      image('b', 1, 0)
    ])).toBeNull()
  })
})
