import { describe, expect, it } from 'vitest'
import { buildCanvasProjectDuplicateImport, duplicateCanvasProjectName } from './canvasProjectDuplicate'

describe('canvas project duplicate import', () => {
  it('names the copy as a new project and bounds the name to the server limit', () => {
    expect(duplicateCanvasProjectName('品牌短片')).toBe('品牌短片 副本')
    expect(duplicateCanvasProjectName('   ')).toBe('未命名画布 副本')
    const long = duplicateCanvasProjectName('长'.repeat(120))
    expect(long).toHaveLength(100)
    expect(long.endsWith(' 副本')).toBe(true)
  })

  it('keeps nodes, edges and groups while dropping runtime and workspace-scoped media references', () => {
    const source = {
      nodes: [
        { objectId: 'node-1', objectType: 'NODE' as const, content: {
          nodeType: 'TEXT', title: '开场文案', prompt: '保留这个提示词', textContent: '第一行',
          status: 'SUCCEEDED', progress: 100, resultUrl: 'https://cdn.example/result.png',
          resourceIds: ['9001'],
          metadata: { studioData: { kind: 'text', title: '开场文案', canvasResourceIds: ['9001'], canvasCurrentTaskId: 'task-1' } }
        } },
        { objectId: 'node-2', objectType: 'NODE' as const, content: {
          nodeType: 'IMAGE', title: '分镜图', prompt: '海边日落',
          parameters: { aspectRatio: '16:9', referenceImages: ['https://cdn.example/ref.png'], seed: 7 },
          resourceIds: [],
          metadata: { studioData: { kind: 'image', composerRefs: [{ nodeId: 'node-1' }], smartEdit: { timeline: {} } } }
        } }
      ],
      edges: [{ objectId: 'edge-1', objectType: 'EDGE' as const, content: { sourceObjectId: 'node-1', targetObjectId: 'node-2', label: '继续' } }],
      groups: [{ objectId: 'group-1', objectType: 'GROUP' as const, content: { title: '第一幕', childObjectIds: ['node-1', 'node-2'] } }]
    }
    const snapshot = JSON.stringify(source)
    const request = buildCanvasProjectDuplicateImport({
      sourceName: '品牌短片', coverUrl: 'https://cdn.example/cover.png', objects: source.nodes, operationId: 'copy-1'
    })
    expect(JSON.stringify(source)).toBe(snapshot)
    expect(request.projectName).toBe('品牌短片 副本')
    expect(request.projectDesc).toBe('复制自《品牌短片》')
    expect(request.coverUrl).toBe('https://cdn.example/cover.png')
    expect(request.operationId).toBe('copy-1')
    expect(request.omittedMediaCount).toBe(2)
    expect(request.objects.map((item) => item.localObjectId)).toEqual(['node-1', 'node-2'])
    expect(request.objects[0].payload).toMatchObject({ nodeType: 'TEXT', prompt: '保留这个提示词', textContent: '第一行' })
    expect(request.objects[0].payload).not.toHaveProperty('resourceIds')
    expect(request.objects[0].payload).not.toHaveProperty('status')
    expect(request.objects[0].payload).not.toHaveProperty('resultUrl')
    expect((request.objects[0].payload.metadata as Record<string, unknown>).studioData).toEqual({ kind: 'text', title: '开场文案' })
    expect(request.objects[1].payload).toMatchObject({ nodeType: 'IMAGE', prompt: '海边日落', parameters: { aspectRatio: '16:9', seed: 7 } })
    expect((request.objects[1].payload.parameters as Record<string, unknown>).referenceImages).toEqual([])
    expect(request.objects[1].payload.metadata).toEqual({ studioData: { kind: 'image' } })

    const topology = buildCanvasProjectDuplicateImport({
      sourceName: '品牌短片', objects: [...source.nodes, ...source.edges, ...source.groups], operationId: 'copy-2'
    })
    expect(topology.objects.map((item) => item.objectType)).toEqual(['NODE', 'NODE', 'EDGE', 'GROUP'])
    expect(topology.objects[2].payload).toEqual({ sourceObjectId: 'node-1', targetObjectId: 'node-2', label: '继续' })
    expect(topology.objects[3].payload).toEqual({ title: '第一幕', childObjectIds: ['node-1', 'node-2'] })
  })

  it('handles an empty canvas and ignores objects without persisted content', () => {
    const request = buildCanvasProjectDuplicateImport({
      sourceName: '空画布', coverUrl: 'x'.repeat(501), objects: [{ objectId: 'a', objectType: 'NODE', content: null }], operationId: 'copy-empty'
    })
    expect(request.objects).toEqual([])
    expect(request.omittedMediaCount).toBe(0)
    expect(request).not.toHaveProperty('coverUrl')
  })
})
