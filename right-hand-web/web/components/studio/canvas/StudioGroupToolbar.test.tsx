// @vitest-environment jsdom
import { act, createElement } from 'react'
import { createRoot } from 'react-dom/client'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { CanvasProjectWorkspaceRuntime } from '@/hooks/studio/useCanvasProjectWorkspace'
import type { StudioCanvasNode, StudioWorkspaceData } from '@/types/studio'
import { DEFAULT_STUDIO_CONVERSATION } from '@/utils/studio/studioConversation'
import { createStudioNode } from '@/utils/studio/studioGraph'
import { useStudioUiStore } from '@/stores/studioUi'
import { CanvasProjectRuntimeProvider } from '@/components/studio/free/CanvasProjectRuntimeContext'
import { StudioGroupToolbar } from './StudioGroupToolbar'

function image(id: string, title: string, resourceId: string): StudioCanvasNode {
  return {
    ...createStudioNode('image', { x: 0, y: 0 }, {
      title,
      status: 'success',
      prompt: `${title} 提示词`,
      mediaUrl: `https://example.test/${resourceId}.png`,
      canvasResourceIds: [resourceId],
      canvasPrimaryResourceId: resourceId
    }),
    id
  }
}

function workspace(nodes: StudioCanvasNode[]): StudioWorkspaceData {
  return {
    version: 3,
    scopeKey: 'test:group-toolbar-component',
    studioMode: 'free',
    title: '分组工具栏组件测试',
    nodes,
    edges: [],
    zones: [],
    groups: [{
      id: 'group-1',
      title: '分组 2 个节点',
      position: { x: -28, y: -56 },
      width: 700,
      height: 400,
      childIds: ['a', 'b']
    }],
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

describe('StudioGroupToolbar', () => {
  let container: HTMLDivElement
  let root: ReturnType<typeof createRoot>

  beforeEach(() => {
    ;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true
    Object.defineProperty(window, 'matchMedia', {
      writable: true,
      value: vi.fn().mockImplementation((query: string) => ({
        matches: false,
        media: query,
        onchange: null,
        addListener: vi.fn(),
        removeListener: vi.fn(),
        addEventListener: vi.fn(),
        removeEventListener: vi.fn(),
        dispatchEvent: vi.fn()
      }))
    })
    useStudioUiStore.getState().hydrate(workspace([
      image('a', '上传图一', '101'),
      image('b', '上传图二', '102')
    ]), { readOnly: false })
    useStudioUiStore.getState().selectNodes(['a', 'b'])
    container = document.createElement('div')
    document.body.appendChild(container)
    root = createRoot(container)
  })

  afterEach(async () => {
    await act(async () => { root.unmount() })
    container.remove()
  })

  it('enables execution in canvas mode and transfers media nodes to the asset library', async () => {
    const transferResource = vi.fn(async () => undefined)
    const runtime = {
      canEdit: true,
      canMutate: true,
      canUseFeature: () => true,
      transferResource
    } as unknown as CanvasProjectWorkspaceRuntime
    await act(async () => {
      root.render(createElement(
        CanvasProjectRuntimeProvider,
        { value: runtime },
        createElement(StudioGroupToolbar, { visible: true })
      ))
    })

    expect(container.querySelector<HTMLButtonElement>('button[aria-label="对齐"]')).not.toBeNull()
    const execute = container.querySelector<HTMLButtonElement>('button[aria-label="整组执行"]')
    expect(execute).not.toBeNull()
    expect(execute!.disabled).toBe(false)
    expect(container.querySelector<HTMLButtonElement>('button[aria-label="转分镜组"]')?.disabled).toBe(false)

    const save = container.querySelector<HTMLButtonElement>('button[aria-label="添加到工具箱"]')
    await act(async () => { save!.click() })
    await vi.waitFor(() => expect(transferResource).toHaveBeenCalledTimes(2))
    expect(transferResource).toHaveBeenNthCalledWith(1, '101', '上传图一')
    expect(transferResource).toHaveBeenNthCalledWith(2, '102', '上传图二')
  })
})
