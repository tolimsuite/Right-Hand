import { describe, expect, it } from 'vitest'
import type { UserModelListItem } from '@/types/business-api'
import type { StudioCanvasNode } from '@/types/studio'
import { parseStudioPromptToSpans, serializeStudioPromptSpans } from './studioComposerPromptDoc'
import { buildCanvasGenerationRequest } from './canvasGeneration'
import { studioGenerationCompleteNotice } from './studioDesktopNotification'
import { resolveStudioScriptNodeText } from './studioScriptNode'
import { canvasPublicationNodePresentation } from '@/utils/canvasPublicationNodePresentation'
import {
  formatStudioPromptForDisplay,
  listStudioCameraMarks,
  studioCameraMarkToken,
  studioPromptForModel
} from './studioCameraMark'

function model(modelType: 'image' | 'video'): UserModelListItem {
  return {
    id: 1,
    modelCode: `${modelType}-test-model`,
    modelName: `${modelType} test model`,
    modelType,
    capabilityCode: modelType === 'image' ? 'text_to_image' : 'text_to_video',
    generateMode: modelType === 'image' ? 'text_to_image' : 'text_to_video',
    parameterSchema: [],
    parameterRules: [],
    capability: {
      sizeOptions: ['1K'],
      aspectRatioOptions: ['16:9'],
      defaultSize: '1K',
      defaultAspectRatio: '16:9',
      maxOutputCount: 1,
      defaultOutputCount: 1
    },
    defaultSizeCode: '1K',
    defaultAspectRatio: '16:9',
    defaultOutputCount: 1,
    maxOutputCount: 1
  } as unknown as UserModelListItem
}

function canvasNode(kind: 'image' | 'video', prompt: string, options: Record<string, unknown> = {}): StudioCanvasNode {
  return {
    id: `${kind}-node`,
    position: { x: 0, y: 0 },
    data: {
      kind,
      title: `${kind}节点`,
      prompt,
      model: `${kind}-test-model`,
      generationOptions: { count: 1, ...options }
    }
  } as unknown as StudioCanvasNode
}

describe('camera mark display projection', () => {
  it('renders every valid mark with description priority, decoded labels and mixed text', () => {
    const description = '相机整体水平向右平移，机位不旋转，主体相对画面向左偏移。'
    const repeated = studioCameraMarkToken({ id: 'camera-a', kind: 'motion', optionKey: '62', label: '右移', description })
    const labelOnly = studioCameraMarkToken({ id: 'camera-b', kind: 'shot_size', optionKey: '10', label: '全景' })
    const prompt = `中文开头 ${repeated}，接着 ${labelOnly}。重复：${repeated} 结束`

    const displayed = formatStudioPromptForDisplay(prompt)

    expect(displayed).toBe(`中文开头 ${description}，接着 全景。重复：${description} 结束`)
    expect(displayed).not.toContain('{{camera')
    expect(displayed).not.toContain('%E')
    expect(displayed.split(description)).toHaveLength(3)
    expect(listStudioCameraMarks(prompt)).toHaveLength(3)
    expect(prompt).toContain('{{camera:')
  })

  it('falls back to the decoded label when the description is empty or its encoding is invalid', () => {
    const emptyDescription = studioCameraMarkToken({ id: 'camera-a', kind: 'technique', optionKey: '68', label: '延时摄影', description: '   ' })
    const invalidDescription = '{{camera:camera-b|motion|1|%E5%8F%B3%E7%A7%BB|bad%ZZ}}'

    expect(formatStudioPromptForDisplay(emptyDescription)).toBe('延时摄影')
    expect(formatStudioPromptForDisplay(invalidDescription)).toBe('右移')
  })

  it('safely degrades damaged tokens without throwing or leaking encoded text', () => {
    const brokenEncoding = '{{camera:camera-c|motion|1|bad%ZZ|bad%ZZ}}'
    const unknownKind = '{{camera:camera-d|unknown_kind|1|%E5%85%A8%E6%99%AF|%E5%85%A8%E6%99%AF}}'
    const unclosed = '前{{camera:missing|motion'
    const truncated = '{{camera:truncated}}'

    expect(() => formatStudioPromptForDisplay(brokenEncoding)).not.toThrow()
    const degraded = formatStudioPromptForDisplay(brokenEncoding)
    expect(degraded).toBe('镜头')
    expect(degraded).not.toContain('{{camera')
    expect(degraded).not.toContain('%E')
    expect(formatStudioPromptForDisplay(unknownKind)).toBe('全景')
    expect(formatStudioPromptForDisplay(unclosed)).toBe('前镜头')
    expect(formatStudioPromptForDisplay(truncated)).toBe('镜头')
  })

  it('leaves normal text untouched and keeps tokens parseable for the rich editor', () => {
    const token = studioCameraMarkToken({ id: 'camera-a', kind: 'camera_angle', optionKey: '77', label: '低角度', description: '低角度仰拍。' })
    const prompt = `正常文本 50% 完成 ${token} 尾巴`

    expect(formatStudioPromptForDisplay('正常文本 50% 完成')).toBe('正常文本 50% 完成')
    expect(formatStudioPromptForDisplay('')).toBe('')
    const spans = parseStudioPromptToSpans(prompt, [])
    expect(spans.filter((span) => span.type === 'camera')).toHaveLength(1)
    expect(serializeStudioPromptSpans(spans)).toBe(prompt)
  })
})

describe('camera mark prompt conversion for model requests', () => {
  it('sends only the Chinese description once and keeps surrounding text', () => {
    const description = '全景，主体全身刚好填满画框。'
    const token = studioCameraMarkToken({ id: 'camera-a', kind: 'shot_size', optionKey: '10', label: '全景', description })
    const prompt = `画面：${token}，尾部`

    const converted = studioPromptForModel(prompt)

    expect(converted).toBe(`画面：${description}，尾部`)
    expect(converted.split(description)).toHaveLength(2)
    expect(converted).not.toContain('{{camera')
    expect(converted).not.toContain('%E')
  })

  it('throws instead of sending encoded or missing-description tokens', () => {
    const missingDescription = studioCameraMarkToken({ id: 'camera-a', kind: 'motion', optionKey: '62', label: '右移' })
    expect(() => studioPromptForModel(`前${missingDescription}`)).toThrow('请重新选择')
    expect(() => studioPromptForModel('{{camera:camera-a|motion|1|bad%ZZ|bad%ZZ}}')).toThrow('镜头标记已损坏')
    expect(() => studioPromptForModel('{{camera:camera-a|motion|1|%E5%8F%B3%E7%A7%BB}}')).toThrow('请重新选择')
  })
})

describe('camera mark display in previews and requests', () => {
  it('projects prompts in read-only text and publication presentations', () => {
    const description = '相机整体水平向右平移。'
    const prompt = `前 ${studioCameraMarkToken({ id: 'camera-a', kind: 'motion', optionKey: '62', label: '右移', description })} 后`
    const data = canvasNode('video', prompt)

    expect(resolveStudioScriptNodeText(data.data)).toBe(`前 ${description} 后`)
    expect(canvasPublicationNodePresentation({ prompt }, null, undefined).text).toBe(`前 ${description} 后`)
    expect(studioGenerationCompleteNotice({ kind: 'video', prompt, nodeTitle: '视频' }).body).toContain(description)
    expect(studioGenerationCompleteNotice({ kind: 'video', prompt, nodeTitle: '视频' }).body).not.toContain('{{camera')
  })

  it('builds image requests with the description and an unpolluted style selection', () => {
    const description = '主体全身刚好填满画框。'
    const prompt = `镜头：${studioCameraMarkToken({ id: 'camera-a', kind: 'shot_size', optionKey: '10', label: '全景', description })}`
    const node = canvasNode('image', prompt, { styleId: 'style-1', styleName: '电影写实', stylePrompt: '胶片质感' })

    const request = buildCanvasGenerationRequest({
      kind: 'image', projectId: '1', workspaceId: '2', clientRequestId: 'camera-image',
      prompt, node, model: model('image'), references: []
    })

    expect(request.prompt).toBe(`镜头：${description}\n风格：胶片质感`)
    expect(request.prompt.split(description)).toHaveLength(2)
    expect(request.prompt).not.toContain('{{camera')
    expect(request.prompt).not.toContain('%E')
    expect(getImageStyle(node)).toEqual({ styleId: 'style-1', styleName: '电影写实', stylePrompt: '胶片质感' })
    expect(getImageStyle(node).stylePrompt).not.toContain('{{camera')
  })

  it('builds video requests with all mark descriptions and no encoded tokens', () => {
    const descriptionA = '相机整体水平向右平移。'
    const descriptionB = '镜头缓慢向前推进。'
    const prompt = `A${studioCameraMarkToken({ id: 'camera-a', kind: 'motion', optionKey: '62', label: '右移', description: descriptionA })}B${studioCameraMarkToken({ id: 'camera-b', kind: 'motion', optionKey: '53', label: '推镜', description: descriptionB })}C`
    const request = buildCanvasGenerationRequest({
      kind: 'video', projectId: '1', workspaceId: '2', clientRequestId: 'camera-video',
      prompt, node: canvasNode('video', prompt), model: model('video'), references: []
    })

    expect(request.prompt).toBe(`A${descriptionA}B${descriptionB}C`)
    expect(request.prompt).not.toContain('{{camera')
    expect(request.prompt).not.toContain('%E')
  })
})

function getImageStyle(node: StudioCanvasNode) {
  const options = node.data.generationOptions ?? {}
  return { styleId: options.styleId, styleName: options.styleName, stylePrompt: options.stylePrompt }
}
