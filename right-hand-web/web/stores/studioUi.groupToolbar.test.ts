import { beforeEach, describe, expect, it } from 'vitest'
import type { StudioCanvasNode, StudioWorkspaceData } from '@/types/studio'
import { DEFAULT_STUDIO_CONVERSATION } from '@/utils/studio/studioConversation'
import { createStudioNode } from '@/utils/studio/studioGraph'
import { requiredStudioGroupFrame } from '@/utils/studio/studioGroup'
import { studioNodeDimensions } from '@/utils/studio/studioNodeLod'
import { useStudioUiStore } from './studioUi'

function image(id: string, x: number, y: number, data: Partial<StudioCanvasNode['data']> = {}): StudioCanvasNode {
  return {
    ...createStudioNode('image', { x, y }, { title: id, ...data }),
    id
  }
}

function workspace(nodes: StudioCanvasNode[]): StudioWorkspaceData {
  return {
    version: 3,
    scopeKey: 'test:group-toolbar',
    studioMode: 'free',
    title: '分组工具测试',
    nodes,
    edges: [],
    zones: [],
    groups: [],
    viewport: { x: 0, y: 0, zoom: 1 },
    tasks: [],
    messages: [],
    conversation: structuredClone(DEFAULT_STUDIO_CONVERSATION),
    savedAssets: [],
    directorScenes: {},
    personalTemplates: [],
    personalSkills: [],
    reducedMotion: false,
    savedAt: new Date(0).toISOString()
  }
}

describe('studio group toolbar store actions', () => {
  beforeEach(() => {
    useStudioUiStore.getState().hydrate(workspace([]), { readOnly: false })
  })

  it('arranges group nodes, recalculates the group frame, and supports undo/redo', () => {
    const nodes = [image('a', 0, 0), image('b', 400, 200), image('c', 100, 500)]
    useStudioUiStore.getState().hydrate(workspace(nodes), { readOnly: false })
    const store = useStudioUiStore.getState()
    store.groupNodes(['a', 'b', 'c'])
    const grouped = useStudioUiStore.getState()
    const groupId = grouped.groups[0]!.id
    const initialPositions = new Map(grouped.nodes.map((node) => [node.id, node.position]))
    const historyBeforeArrange = grouped.historyPast.length

    useStudioUiStore.getState().arrangeNodes(['a', 'b', 'c'], 'horizontal')
    const arranged = useStudioUiStore.getState()
    const size = studioNodeDimensions(arranged.nodes[0]!)
    const byId = new Map(arranged.nodes.map((node) => [node.id, node.position]))
    expect(byId.get('a')).toEqual({ x: 0, y: 250 })
    expect(byId.get('b')).toEqual({ x: size.width + 24, y: 250 })
    expect(byId.get('c')).toEqual({ x: (size.width + 24) * 2, y: 250 })
    expect(arranged.selectedNodeIds).toEqual(['a', 'b', 'c'])
    expect(arranged.historyPast.length).toBe(historyBeforeArrange + 1)
    const resolvedGroup = arranged.groups.find((group) => group.id === groupId)!
    const requiredFrame = requiredStudioGroupFrame(arranged.nodes, resolvedGroup)
    expect(requiredFrame).not.toBeNull()
    expect(resolvedGroup.position).toEqual(requiredFrame!.position)
    expect(resolvedGroup.width).toBe(requiredFrame!.width)
    expect(resolvedGroup.height).toBe(requiredFrame!.height)

    useStudioUiStore.getState().undo()
    const undone = useStudioUiStore.getState()
    expect(new Map(undone.nodes.map((node) => [node.id, node.position]))).toEqual(initialPositions)
    expect(undone.groups.map((group) => group.id)).toEqual([groupId])

    useStudioUiStore.getState().redo()
    const redone = useStudioUiStore.getState()
    expect(redone.nodes.find((node) => node.id === 'a')?.position).toEqual({ x: 0, y: 250 })
  })

  it('aligns group nodes, recalculates the group frame, and supports undo/redo', () => {
    const nodes = [image('a', 0, 0), image('b', 400, 200), image('c', 100, 500)]
    useStudioUiStore.getState().hydrate(workspace(nodes), { readOnly: false })
    useStudioUiStore.getState().groupNodes(['a', 'b', 'c'])
    const grouped = useStudioUiStore.getState()
    const groupId = grouped.groups[0]!.id
    const initialPositions = new Map(grouped.nodes.map((node) => [node.id, node.position]))
    const historyBeforeAlign = grouped.historyPast.length

    useStudioUiStore.getState().alignNodes(['a', 'b', 'c'], 'left')
    const aligned = useStudioUiStore.getState()
    const byId = new Map(aligned.nodes.map((node) => [node.id, node.position]))
    expect(byId.get('a')).toEqual({ x: 0, y: 0 })
    expect(byId.get('b')).toEqual({ x: 0, y: 200 })
    expect(byId.get('c')).toEqual({ x: 0, y: 500 })
    expect(aligned.selectedNodeIds).toEqual(['a', 'b', 'c'])
    expect(aligned.historyPast.length).toBe(historyBeforeAlign + 1)
    const resolvedGroup = aligned.groups.find((group) => group.id === groupId)!
    const requiredFrame = requiredStudioGroupFrame(aligned.nodes, resolvedGroup)
    expect(requiredFrame).not.toBeNull()
    expect(resolvedGroup.position).toEqual(requiredFrame!.position)
    expect(resolvedGroup.width).toBe(requiredFrame!.width)
    expect(resolvedGroup.height).toBe(requiredFrame!.height)

    useStudioUiStore.getState().undo()
    expect(new Map(useStudioUiStore.getState().nodes.map((node) => [node.id, node.position])))
      .toEqual(initialPositions)
    useStudioUiStore.getState().redo()
    expect(useStudioUiStore.getState().nodes.find((node) => node.id === 'b')?.position).toEqual({ x: 0, y: 200 })
  })

  it('ungsroups without deleting nodes and re-groups on undo', () => {
    useStudioUiStore.getState().hydrate(workspace([
      image('a', 0, 0),
      image('b', 400, 0)
    ]), { readOnly: false })
    useStudioUiStore.getState().groupNodes(['a', 'b'])
    const group = useStudioUiStore.getState().groups[0]!
    useStudioUiStore.getState().ungroupNodes(group.childIds)
    const ungrouped = useStudioUiStore.getState()
    expect(ungrouped.groups).toEqual([])
    expect(ungrouped.nodes.map((node) => node.id)).toEqual(['a', 'b'])
    expect(ungrouped.nodes.every((node) => node.data.groupId === undefined)).toBe(true)
    expect(ungrouped.selectedNodeIds).toEqual(['a', 'b'])

    useStudioUiStore.getState().undo()
    const restored = useStudioUiStore.getState()
    expect(restored.groups.map((item) => item.id)).toEqual([group.id])
    expect(restored.nodes.every((node) => node.data.groupId === group.id)).toBe(true)
  })

  it('converts an image group into a grid storyboard and keeps resource ids for reload/ungroup', () => {
    useStudioUiStore.getState().hydrate(workspace([
      image('a', 0, 0, { mediaUrl: 'https://example.test/a.png', canvasPrimaryResourceId: '101', prompt: 'a' }),
      image('b', 400, 0, { mediaUrl: 'https://example.test/b.png', canvasResourceIds: ['102'], prompt: 'b' })
    ]), { readOnly: false })
    useStudioUiStore.getState().groupNodes(['a', 'b'])
    const group = useStudioUiStore.getState().groups[0]!
    const gridId = useStudioUiStore.getState().convertGroupToGridStoryboard(group.id)
    expect(gridId).toBeTruthy()
    const converted = useStudioUiStore.getState()
    expect(converted.nodes.map((node) => node.id)).toEqual([gridId])
    expect(converted.groups).toEqual([])
    expect(converted.selectedNodeIds).toEqual([gridId])
    const grid = converted.nodes[0]!
    expect(grid.data.imagePurpose).toBe('grid_storyboard')
    expect(grid.data.gridStoryboard?.rows).toBe(2)
    expect(grid.data.gridStoryboard?.columns).toBe(2)
    expect(grid.data.gridStoryboard?.cells.filter((cell) => cell.mediaUrl).map((cell) => cell.resourceId)).toEqual([
      '101',
      '102'
    ])
    expect(grid.data.canvasResourceIds).toEqual(['101', '102'])

    useStudioUiStore.getState().undo()
    const restored = useStudioUiStore.getState()
    expect(restored.nodes.map((node) => node.id)).toEqual(['a', 'b'])
    expect(restored.groups.map((item) => item.id)).toEqual([group.id])
  })

  it('refuses to merge a grid storyboard node again and preserves the source nodes', () => {
    const grid = image('grid', 0, 0, {
      imagePurpose: 'grid_storyboard',
      gridStoryboard: {
        rows: 2,
        columns: 2,
        aspectRatio: '1:1',
        showSerial: false,
        cells: []
      }
    })
    useStudioUiStore.getState().hydrate(workspace([grid, image('b', 400, 0, { mediaUrl: 'https://example.test/b.png' })]), {
      readOnly: false
    })
    expect(useStudioUiStore.getState().mergeNodesToGridStoryboard(['grid', 'b'])).toBeNull()
    expect(useStudioUiStore.getState().nodes.map((node) => node.id)).toEqual(['grid', 'b'])
  })
})
