import { describe, expect, it, vi } from 'vitest'
import type { StudioCanvasNode } from '@/types/studio'
import { createStudioNode } from './studioGraph'
import {
  describeStudioGroupExecution,
  isStudioNodeBatchExecutable,
  listGroupAssetTransferTargets,
  listGroupDownloadableMedia,
  listGroupExecutableNodeIds,
  saveStudioGroupNodesToAssets
} from './studioGroupActions'

function image(id: string, data: Partial<StudioCanvasNode['data']> = {}): StudioCanvasNode {
  return {
    ...createStudioNode('image', { x: 0, y: 0 }, { title: id, ...data }),
    id
  }
}

const flowBinding: NonNullable<StudioCanvasNode['data']['flowBinding']> = {
  role: 'step',
  step: 'storyboard-script',
  entityType: 'storyboard',
  projectId: 1,
  episodeId: 0,
  bindingKey: 'binding'
}

describe('studio group action eligibility', () => {
  it('accepts prompt, media, reference image and composition image nodes', () => {
    expect(isStudioNodeBatchExecutable(image('prompt', { prompt: '一只猫' }))).toBe(true)
    expect(isStudioNodeBatchExecutable(image('upload', {
      mediaUrl: 'https://example.test/upload.png',
      canvasPrimaryResourceId: '101',
      composerHidden: true
    }))).toBe(true)
    expect(isStudioNodeBatchExecutable(image('ref', {
      composerRefs: [{ id: 'ref-1', kind: 'node', mediaKind: 'image', nodeId: 'n1', title: '参考图' }]
    }))).toBe(true)
    expect(isStudioNodeBatchExecutable(image('composition', {
      storyboardCompositionId: 'storyboard-character'
    }))).toBe(true)
  })

  it('rejects empty, non-image, flow, grid storyboard and one-way tool result nodes', () => {
    expect(isStudioNodeBatchExecutable(image('empty'))).toBe(false)
    expect(isStudioNodeBatchExecutable(createStudioNode('video', { x: 0, y: 0 }, { prompt: 'v' }))).toBe(false)
    expect(isStudioNodeBatchExecutable(image('flow', {
      prompt: 'x',
      flowBinding
    }))).toBe(false)
    expect(isStudioNodeBatchExecutable(image('grid', {
      prompt: 'x',
      imagePurpose: 'grid_storyboard',
      gridStoryboard: {
        rows: 2,
        columns: 2,
        aspectRatio: '1:1',
        showSerial: false,
        cells: []
      }
    }))).toBe(false)
    expect(isStudioNodeBatchExecutable(image('hd', {
      prompt: 'x',
      imagePurpose: 'hd',
      mediaUrl: 'https://example.test/hd.png'
    }))).toBe(false)
    expect(isStudioNodeBatchExecutable(image('crop', {
      prompt: 'x',
      imagePurpose: 'crop',
      mediaUrl: 'https://example.test/crop.png'
    }))).toBe(false)
  })

  it('reports specific disabled reasons instead of claiming there are no images', () => {
    const video = createStudioNode('video', { x: 0, y: 0 }, { prompt: 'v' })
    const promptImage = image('a', { prompt: 'a' })
    const mixed = describeStudioGroupExecution([promptImage, video], [promptImage.id, video.id])
    expect(mixed.executableNodes.map((node) => node.id)).toEqual(['a'])
    expect(mixed.reason).toBe('')

    expect(describeStudioGroupExecution([video], [video.id]).reason).toContain('仅支持图片节点')
    expect(describeStudioGroupExecution([image('empty')], ['empty']).reason).toContain('缺少提示词')
    expect(describeStudioGroupExecution([
      image('grid', { imagePurpose: 'grid_storyboard' })
    ], ['grid']).reason).toContain('分镜组或工具结果')
    expect(describeStudioGroupExecution([
      image('flow', { flowBinding })
    ], ['flow']).reason).toContain('流程实体')
  })

  it('lists executable ids and downloadable media with media kind metadata', () => {
    const promptImage = image('a', { prompt: 'a', mediaUrl: 'https://example.test/a.png', mediaKind: 'image' })
    const emptyImage = image('b')
    const video = {
      ...createStudioNode('video', { x: 0, y: 0 }, { title: 'v', mediaKind: 'video', mediaUrl: 'https://example.test/v.mp4' }),
      id: 'v'
    }
    const nodes = [promptImage, emptyImage, video]
    expect(listGroupExecutableNodeIds(nodes, ['a', 'b', 'v', 'a'])).toEqual(['a'])
    expect(listGroupDownloadableMedia(nodes, ['a', 'b', 'v'])).toEqual([
      { url: 'https://example.test/a.png', title: 'a', kind: 'image', mediaKind: 'image' },
      { url: 'https://example.test/v.mp4', title: 'v', kind: 'video', mediaKind: 'video' }
    ])
  })
})

describe('studio group asset saving', () => {
  it('selects transferable image/video resources and explains skipped nodes', () => {
    const imageNode = image('img', {
      title: '主图',
      mediaUrl: 'https://example.test/a.png',
      canvasPrimaryResourceId: '101'
    })
    const videoNode = {
      ...createStudioNode('video', { x: 0, y: 0 }, {
        title: '视频',
        mediaUrl: 'https://example.test/v.mp4',
        canvasResourceIds: ['202']
      }),
      id: 'video'
    }
    const unregistered = image('local', {
      title: '本地图',
      mediaUrl: 'blob:local'
    })
    const empty = image('empty', { title: '空图' })
    const flow = image('flow', {
      title: '流程实体',
      mediaUrl: 'https://example.test/flow.png',
      canvasPrimaryResourceId: '303',
      flowBinding
    })
    const { targets, skipped } = listGroupAssetTransferTargets(
      [imageNode, videoNode, unregistered, empty, flow],
      ['img', 'video', 'local', 'empty', 'flow']
    )
    expect(targets.map((item) => [item.nodeId, item.resourceId, item.kind])).toEqual([
      ['img', '101', 'image'],
      ['video', '202', 'video']
    ])
    expect(skipped.map((item) => item.nodeId)).toEqual(['local', 'empty', 'flow'])
    expect(skipped.find((item) => item.nodeId === 'local')?.reason).toContain('尚未登记为画布素材')
  })

  it('uses workspace savedAssets in legacy mode and real resource transfer in canvas mode', async () => {
    const saveLocal = vi.fn(() => 2)
    const legacy = await saveStudioGroupNodesToAssets({
      nodes: [],
      childIds: ['a', 'b', 'a'],
      runtime: null,
      saveLocal
    })
    expect(saveLocal).toHaveBeenCalledWith(['a', 'b'])
    expect(legacy).toMatchObject({ saved: 2, local: true, aborted: false })

    const nodes = [
      image('a', { title: 'A', mediaUrl: 'https://example.test/a.png', canvasPrimaryResourceId: '101' }),
      image('b', { title: 'B', mediaUrl: 'https://example.test/b.png', canvasResourceIds: ['102'] })
    ]
    const transferResource = vi.fn(async (resourceId: string) => {
      if (resourceId === '102') throw new Error('当前项目未开启成员转存权限')
    })
    const canvas = await saveStudioGroupNodesToAssets({
      nodes,
      childIds: ['a', 'b'],
      runtime: { transferResource }
    })
    expect(transferResource).toHaveBeenCalledTimes(2)
    expect(transferResource).toHaveBeenNthCalledWith(1, '101', 'A')
    expect(canvas).toMatchObject({ saved: 1, local: false, aborted: false })
    expect(canvas.failed).toEqual([{
      nodeId: 'b',
      title: 'B',
      reason: '当前项目未开启成员转存权限'
    }])

    let scope = 'scope-a'
    const changedTransfer = vi.fn(async () => {
      scope = 'scope-b'
    })
    const aborted = await saveStudioGroupNodesToAssets({
      scopeKey: 'scope-a',
      getScopeKey: () => scope,
      nodes,
      childIds: ['a', 'b'],
      runtime: { transferResource: changedTransfer }
    })
    expect(changedTransfer).toHaveBeenCalledTimes(1)
    expect(aborted).toMatchObject({ saved: 1, aborted: true })
  })
})
