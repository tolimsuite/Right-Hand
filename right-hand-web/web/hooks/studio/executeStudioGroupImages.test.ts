// @vitest-environment jsdom
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { UserModelListItem } from '@/types/business-api'
import type { StudioCanvasNode, StudioWorkspaceData } from '@/types/studio'
import { DEFAULT_STUDIO_CONVERSATION } from '@/utils/studio/studioConversation'
import { createStudioNode } from '@/utils/studio/studioGraph'
import { useStudioUiStore } from '@/stores/studioUi'
import type { StudioGroupImageExecution } from './executeStudioGroupImages'

const { canvasUserModelListMock } = vi.hoisted(() => ({
  canvasUserModelListMock: vi.fn()
}))

vi.mock('@/utils/business/model', () => ({
  canvasUserModelList: canvasUserModelListMock
}))

vi.mock('@/hooks/studio/studioImageNodeSubmit', () => ({
  loadStudioImageSubmitPools: vi.fn(),
  submitStudioImageNode: vi.fn()
}))

import { executeStudioGroupImages } from './executeStudioGroupImages'

function image(id: string, data: Partial<StudioCanvasNode['data']> = {}): StudioCanvasNode {
  return {
    ...createStudioNode('image', { x: 0, y: 0 }, { title: id, ...data }),
    id
  }
}

function imageModel(code: string, generateMode: 'text_to_image' | 'image_to_image', promptOptional = false): UserModelListItem {
  return {
    id: 1,
    modelCode: code,
    modelName: code,
    modelType: 'image',
    generateMode,
    capabilityCode: generateMode,
    supportsTextInput: true,
    parameterSchema: [],
    parameterRules: [],
    availableCapabilities: [{
      code: generateMode,
      generateMode,
      label: generateMode,
      parameterSchema: [],
      parameterRules: [],
      presentation: { promptOptional }
    }]
  }
}

function hydrate(nodes: StudioCanvasNode[], childIds: string[]): StudioWorkspaceData {
  const workspace: StudioWorkspaceData = {
    version: 3,
    scopeKey: 'scope-test',
    studioMode: 'free',
    title: '整组执行测试',
    nodes,
    edges: [],
    zones: [],
    groups: childIds.length >= 2
      ? [{ id: 'group-1', title: '分组', position: { x: 0, y: 0 }, width: 500, height: 300, childIds }]
      : [],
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
  useStudioUiStore.getState().hydrate(workspace, { readOnly: false })
  return workspace
}

function runtime(overrides: {
  generateNodeResult?: ReturnType<typeof vi.fn>
  isNodeBusy?: ReturnType<typeof vi.fn>
} = {}) {
  return {
    canEdit: true,
    canMutate: true,
    canUseFeature: vi.fn(() => true),
    isNodeBusy: overrides.isNodeBusy ?? vi.fn(() => false),
    generateNodeResult: overrides.generateNodeResult ?? vi.fn(async () => ({ status: 'completed' as const }))
  }
}

function rows(ids: string[]): StudioGroupImageExecution[] {
  return ids.map((id) => ({ id, title: id, status: 'pending' as const }))
}

describe('executeStudioGroupImages', () => {
  beforeEach(() => {
    canvasUserModelListMock.mockReset()
  })

  it('auto-selects a compatible model and executes a prompt image node', async () => {
    hydrate([image('a', { prompt: '一只猫' })], ['a', 'b'])
    canvasUserModelListMock.mockResolvedValue([imageModel('text-model', 'text_to_image')])
    const testRuntime = runtime()
    const updates: StudioGroupImageExecution[] = []

    await executeStudioGroupImages({
      scopeKey: 'scope-test',
      groupId: 'group-1',
      nodes: rows(['a']),
      runtime: testRuntime,
      onUpdate: (row) => updates.push(row)
    })

    expect(canvasUserModelListMock).toHaveBeenCalledWith({ modelType: 'image', generateMode: 'text_to_image' })
    expect(useStudioUiStore.getState().nodes.find((node) => node.id === 'a')?.data.model).toBe('text-model')
    expect(testRuntime.generateNodeResult).toHaveBeenCalledWith('image', 'a', '一只猫')
    expect(updates.map((row) => row.status)).toEqual(['running', 'completed'])
  })

  it('allows media-only nodes when the image-to-image model makes the prompt optional', async () => {
    hydrate([image('a', {
      mediaUrl: 'https://example.test/a.png',
      canvasPrimaryResourceId: '101',
      composerHidden: true,
      model: 'edit-model'
    })], ['a', 'b'])
    canvasUserModelListMock.mockResolvedValue([imageModel('edit-model', 'image_to_image', true)])
    const testRuntime = runtime({
      generateNodeResult: vi.fn(async () => ({ status: 'accepted' as const, reason: '后台生成中' }))
    })
    const updates: StudioGroupImageExecution[] = []

    await executeStudioGroupImages({
      scopeKey: 'scope-test',
      groupId: 'group-1',
      nodes: rows(['a']),
      runtime: testRuntime,
      onUpdate: (row) => updates.push(row)
    })

    expect(canvasUserModelListMock).toHaveBeenCalledWith({ modelType: 'image', generateMode: 'image_to_image' })
    expect(testRuntime.generateNodeResult).toHaveBeenCalledWith('image', 'a', '')
    expect(updates.at(-1)).toMatchObject({ id: 'a', status: 'accepted', reason: '后台生成中' })
  })

  it('fails clearly when an image-to-image model requires a prompt', async () => {
    hydrate([image('a', {
      mediaUrl: 'https://example.test/a.png',
      canvasPrimaryResourceId: '101',
      composerHidden: true,
      model: 'strict-edit'
    })], ['a', 'b'])
    canvasUserModelListMock.mockResolvedValue([imageModel('strict-edit', 'image_to_image', false)])
    const testRuntime = runtime()
    const updates: StudioGroupImageExecution[] = []

    await executeStudioGroupImages({
      scopeKey: 'scope-test',
      groupId: 'group-1',
      nodes: rows(['a']),
      runtime: testRuntime,
      onUpdate: (row) => updates.push(row)
    })

    expect(testRuntime.generateNodeResult).not.toHaveBeenCalled()
    expect(updates.at(-1)).toMatchObject({ status: 'failed', reason: '请输入生成提示词' })
  })

  it('reports blocked results, thrown errors, missing models and removed group membership', async () => {
    hydrate([
      image('a', { prompt: '猫' }),
      image('b', { prompt: '狗' }),
      image('c', { prompt: '鸟' })
    ], ['a', 'b', 'd'])
    canvasUserModelListMock.mockResolvedValue([imageModel('text-model', 'text_to_image')])
    const testRuntime = runtime({
      generateNodeResult: vi.fn(async (_kind: string, nodeId: string) => {
        if (nodeId === 'a') return { status: 'blocked' as const, reason: '当前账号没有画布生成权限' }
        throw new Error('网络错误')
      })
    })
    const updates: StudioGroupImageExecution[] = []

    await executeStudioGroupImages({
      scopeKey: 'scope-test',
      groupId: 'group-1',
      nodes: rows(['a', 'b', 'c', 'd']),
      runtime: testRuntime,
      onUpdate: (row) => updates.push(row)
    })

    expect(updates.filter((row) => row.id === 'a').at(-1)).toMatchObject({
      status: 'failed',
      reason: '当前账号没有画布生成权限'
    })
    expect(updates.filter((row) => row.id === 'b').at(-1)).toMatchObject({
      status: 'failed',
      reason: '网络错误'
    })
    expect(updates.filter((row) => row.id === 'c').at(-1)).toMatchObject({
      status: 'failed',
      reason: '节点已移出此分组'
    })
    expect(updates.filter((row) => row.id === 'd').at(-1)).toMatchObject({
      status: 'failed',
      reason: '节点已删除'
    })

    canvasUserModelListMock.mockResolvedValue([])
    hydrate([image('e', { prompt: '空模型' })], ['e', 'f'])
    const noModelUpdates: StudioGroupImageExecution[] = []
    await executeStudioGroupImages({
      scopeKey: 'scope-test',
      groupId: 'group-1',
      nodes: rows(['e']),
      runtime: runtime(),
      onUpdate: (row) => noModelUpdates.push(row)
    })
    expect(noModelUpdates.at(-1)).toMatchObject({ status: 'failed', reason: '暂无可用的文生图模型' })
  })
})
