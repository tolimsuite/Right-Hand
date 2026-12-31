// @vitest-environment jsdom
import { act, createElement } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { renderToStaticMarkup } from 'react-dom/server'
import { afterEach, describe, expect, it } from 'vitest'
import type { UserModelListItem } from '@/types/business-api'
import type { ModelParameter } from '@/types/modelParameters'
import { canvasModelParameterFields, canvasSchemaVisualRole } from '@/utils/studio/modelParameterSchema'
import { StudioSchemaVideoFields } from './StudioSchemaVideoField'

(globalThis as typeof globalThis & { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true

function videoModel(parameterSchema: ModelParameter[], extra: Partial<UserModelListItem> = {}): UserModelListItem {
  return {
    id: 1, modelCode: 'visual-video-model', modelName: 'Visual Video', modelType: 'video',
    capabilityCode: 'text_to_video', generateMode: 'text_to_video', parameterSchema, parameterRules: [], ...extra,
  }
}

function imageModel(parameterSchema: ModelParameter[], extra: Partial<UserModelListItem> = {}): UserModelListItem {
  return {
    id: 2, modelCode: 'visual-image-model', modelName: 'Visual Image', modelType: 'image',
    parameterSchema, parameterRules: [], maxOutputCount: 4, defaultOutputCount: 1, ...extra,
  }
}

function options(host: ParentNode, name: string): string[] {
  return [...host.querySelectorAll<HTMLElement>(`[data-studio-model-param="${name}"] button[data-choice-value]`)]
    .map(button => button.getAttribute('data-choice-value') ?? '')
}

function mountStatic(model: UserModelListItem, values: Record<string, unknown> = {}) {
  const fields = canvasModelParameterFields(model, values)
  const html = renderToStaticMarkup(createElement(StudioSchemaVideoFields, {
    model, fields, values, errors: {}, onChange: () => undefined, mediaKind: model.modelType === 'video' ? 'video' : model.modelType === 'image' ? 'image' : 'text',
  }))
  const host = document.createElement('div')
  host.innerHTML = html
  return host
}

const roots: Root[] = []
afterEach(() => {
  for (const root of roots.splice(0)) act(() => root.unmount())
  document.body.innerHTML = ''
})

function mountInteractive(model: UserModelListItem, initial: Record<string, unknown> = {}) {
  const container = document.createElement('div')
  document.body.appendChild(container)
  const root = createRoot(container)
  roots.push(root)
  let latest: Record<string, unknown> = { ...initial }
  const change = (name: string, value: unknown) => { latest = { ...latest, [name]: value } }
  const render = () => act(() => {
    root.render(createElement(StudioSchemaVideoFields, {
      model, fields: canvasModelParameterFields(model, latest), values: latest, errors: {},
      onChange: change, mediaKind: model.modelType === 'video' ? 'video' : model.modelType === 'image' ? 'image' : 'text',
    }))
  })
  render()
  return { container, render, latest: () => latest }
}

const standardVideoSchema: ModelParameter[] = [
  { name: 'duration', label: 'Duration', type: 'integer', defaultValue: 5, minimum: 5, maximum: 10, step: 1, description: '模型专属的长解释文字，不应出现在面板。' },
  { name: 'resolution', label: 'Resolution', type: 'string', widget: 'choice-tiles', defaultValue: '720P', choices: ['720P', '1080P', '2K'], description: '模型专属的长解释文字，不应出现在面板。' },
  { name: 'ratio', label: 'Ratio', type: 'string', widget: 'aspect-ratio', defaultValue: '16:9', choices: ['16:9', '9:16', '1:1', 'adaptive'], description: '模型专属的长解释文字，不应出现在面板。' },
  { name: 'generate_audio', label: 'Audio', type: 'boolean', defaultValue: false, description: '模型专属的长解释文字，不应出现在面板。' },
  { name: 'seed', label: 'Seed', type: 'number' },
  { name: 'watermark', label: 'Watermark', type: 'boolean' },
  { name: 'prompt', label: 'Prompt', type: 'string', required: true },
]

describe('unified video parameter template', () => {
  it('orders ratio → duration → quality and drops unrelated schema fields and model descriptions', () => {
    const host = mountStatic(videoModel(standardVideoSchema))
    expect([...host.querySelectorAll('[data-studio-model-param]')].map(node => node.getAttribute('data-studio-model-param')))
      .toEqual(['ratio', 'duration', 'resolution'])
    expect(host.querySelector('.studio-schema-more-params')).toBeNull()
    expect(host.textContent).not.toContain('更多参数')
    expect(host.textContent).not.toContain('模型专属的长解释文字')
    expect(host.querySelector('[data-studio-model-param="seed"]')).toBeNull()
    expect(host.querySelector('[data-studio-model-param="watermark"]')).toBeNull()
    const descriptions = [...host.querySelectorAll('.studio-schema-param__description')].map(node => node.textContent)
    expect(descriptions).toEqual(['输出画面的宽高比例。', '生成内容的时长。', '生成结果的清晰度或分辨率。'])
  })

  it('keeps fixed duration and single-image count compact without explanatory sentences', () => {
    const video = mountStatic(videoModel([
      { name: 'duration', label: 'Duration', type: 'integer', choices: [5], defaultValue: 5 },
      { name: 'resolution', label: 'Resolution', type: 'string', choices: ['720P'], defaultValue: '720P' },
    ]))
    expect(video.querySelector('[data-studio-model-param="duration"]')?.textContent).toBe('视频时长生成内容的时长。5 秒')
    const image = mountStatic(imageModel([
      { name: 'n', label: 'N', type: 'integer', minimum: 1, maximum: 1, defaultValue: 1 },
      { name: 'size', label: 'Size', type: 'string', choices: ['2K'], defaultValue: '2K' },
    ], { maxOutputCount: 2 }))
    expect(image.querySelector('[data-studio-model-param="n"]')?.textContent).toBe('生成数量1 张')
    expect(image.textContent).not.toContain('当前模型仅支持')
  })

  it('renders free-form aspect_ratio with standard ratio tiles, automatic option and custom fallback', () => {
    const model = videoModel([
      { name: 'aspect_ratio', label: 'Aspect ratio', type: 'string', defaultValue: 'auto', description: 'Aspect ratio X:Y (X/Y is an integer from 1 to 300, with a ratio of 1:3 to 3:1; can only be transmitted when size is set to default or auto, with auto being the default)' },
      { name: 'duration', label: 'Duration', type: 'integer', defaultValue: 5, minimum: 4, maximum: 15, step: 1 },
      { name: 'resolution', label: 'Resolution', type: 'string', choices: ['768P', '1080P', '2K'], defaultValue: '768P' },
    ])
    const host = mountStatic(model)
    const ratio = host.querySelector('[data-studio-model-param="aspect_ratio"]')!
    expect(ratio.classList.contains('studio-params-panel__group--ratios')).toBe(true)
    expect(options(host, 'aspect_ratio')).toEqual(['auto', '1:1', '16:9', '9:16', '4:3', '3:4'])
    expect(ratio.querySelector('button[aria-pressed="true"]')?.textContent).toContain('自动')
    expect(ratio.textContent).not.toContain('Aspect ratio X:Y')
    expect(ratio.querySelector('button:not([data-choice-value])')?.textContent).toBe('自定义')
    const view = mountInteractive(model)
    const liveRatio = view.container.querySelector('[data-studio-model-param="aspect_ratio"]') as HTMLElement
    act(() => { ((liveRatio.querySelector('button:not([data-choice-value])') as HTMLButtonElement)).click() })
    view.render()
    expect(view.container.querySelector('[data-studio-model-param="aspect_ratio"] input.studio-schema-input')).not.toBeNull()
  })

  it('keeps required fields without defaults editable before the final count slot', () => {
    const host = mountStatic(imageModel([
      { name: 'orientation', label: 'Orientation', type: 'string', required: true },
      { name: 'n', label: 'N', type: 'integer', minimum: 1, maximum: 4, defaultValue: 1 },
    ]))
    const names = [...host.querySelectorAll('[data-studio-model-param]')].map(node => node.getAttribute('data-studio-model-param'))
    expect(names).toEqual(['orientation', 'n'])
  })
})

describe('image parameter template', () => {
  it('orders ratio → quality → count and never dumps remaining schema fields', () => {
    const host = mountStatic(imageModel([
      { name: 'images', label: 'Images', type: 'array', widget: 'image' },
      { name: 'negative_prompt', label: 'Negative prompt', type: 'string', description: '负向描述长文案' },
      { name: 'n', label: 'N', type: 'integer', minimum: 1, maximum: 4, defaultValue: 1 },
      { name: 'size', label: 'Size', type: 'string', choices: ['1K', '1.5K', '2K'], defaultValue: '2K', description: '图像尺寸：分辨率档位 1K / 1.5K / 2K，或宽 x 高像素值（两种方式不可混用）' },
      { name: 'aspect_ratio', label: 'Aspect ratio', type: 'string', choices: ['1:1', '16:9'], defaultValue: '1:1' },
      { name: 'background', label: 'Background', type: 'string', choices: ['auto', 'transparent'] },
    ]))
    expect([...host.querySelectorAll('[data-studio-model-param]')].map(node => node.getAttribute('data-studio-model-param')))
      .toEqual(['aspect_ratio', 'size', 'size', 'n'])
    expect(host.querySelector('.studio-schema-more-params')).toBeNull()
    expect(host.textContent).not.toContain('负向描述长文案')
    expect(host.textContent).not.toContain('图像尺寸：分辨率档位')
    expect(options(host, 'size')).toEqual(['1K', '1.5K', '2K'])
  })

  it('keeps free-form size models on the clean custom-size control without long descriptions', () => {
    const host = mountStatic(imageModel([
      { name: 'size', label: 'Size', type: 'string', description: 'Explicit output size as width x height (e.g. 1024x1536). Width and height are 256-8192.' },
      { name: 'aspect_ratio', label: 'Aspect ratio', type: 'string', defaultValue: 'auto', description: 'Aspect ratio X:Y ... with auto being the default' },
      { name: 'n', label: 'N', type: 'integer', minimum: 1, maximum: 4, defaultValue: 1 },
    ]))
    expect([...host.querySelectorAll('[data-studio-model-param]')].map(node => node.getAttribute('data-studio-model-param')))
      .toEqual(['aspect_ratio', 'size', 'n'])
    expect(host.querySelector('[data-studio-model-param="size"]')?.textContent).toBe('自定义尺寸自定义尺寸')
    expect(host.textContent).not.toContain('Explicit output size')
    expect(host.textContent).not.toContain('Aspect ratio X:Y')
    expect(options(host, 'aspect_ratio')).toEqual(['auto', '1:1', '16:9', '9:16', '4:3', '3:4'])
  })

  it('keeps hidden optional containers hidden instead of exposing their required children', () => {
    const host = mountStatic(imageModel([
      { name: 'aspect_ratio', label: 'Aspect ratio', type: 'string', choices: ['1:1', '16:9'], defaultValue: '1:1' },
      {
        name: 'implicit_label', label: 'Custom label', type: 'object', widget: 'hidden',
        properties: [
          { name: 'producer_id', label: 'Producer', type: 'string', required: true },
          { name: 'produce_id', label: 'Produce', type: 'string', required: true },
        ],
      },
    ]))
    expect(host.textContent).not.toContain('自定义 AIGC 标识')
    expect(host.textContent).not.toContain('服务提供者编号')
    expect(host.textContent).not.toContain('业务追踪标识')
    expect(host.querySelector('[data-studio-model-param="implicit_label"]')).toBeNull()
  })

  it('flattens nested provider settings into the media template order without an extra group title', () => {
    const model = imageModel([
      { name: 'aspect_ratio', label: 'Aspect ratio', type: 'string', choices: ['1:1', '16:9'], defaultValue: '1:1' },
      {
        name: 'settings', label: 'Settings', type: 'object',
        properties: [
          { name: 'resolution', label: 'Resolution', type: 'string', choices: ['1K', '2K'], defaultValue: '2K' },
          { name: 'n', label: 'N', type: 'integer', minimum: 1, maximum: 9, defaultValue: 1 },
          { name: 'result_type', label: 'Result type', type: 'string', choices: ['single', 'series'], defaultValue: 'single' },
          { name: 'scene', label: 'Scene', type: 'string', required: true },
        ],
      },
    ])
    const host = mountStatic(model)
    expect(host.textContent).not.toContain('输出设置')
    expect(host.textContent).not.toContain('更多参数')
    expect([...host.querySelectorAll('[data-studio-model-param]')].map(node => node.getAttribute('data-studio-model-param')))
      .toEqual(['aspect_ratio', 'settings', 'resolution', 'scene', 'n'])
    expect(host.querySelector('[data-studio-model-param="result_type"]')).toBeNull()
    expect(options(host, 'n')).toEqual(['1', '2', '3', '4', '5', '6', '7', '8', '9'])
  })

  it('does not render empty raw-JSON required objects as orphan groups', () => {
    const host = mountStatic(imageModel([
      { name: 'aspect_ratio', label: 'Aspect ratio', type: 'string', choices: ['1:1'], defaultValue: '1:1' },
      { name: 'watermark_info', label: 'Watermark info', type: 'object', required: true, description: 'Watermark Result Switch' },
      { name: 'n', label: 'N', type: 'integer', minimum: 1, maximum: 4, defaultValue: 1 },
    ]))
    expect(host.querySelector('[data-studio-model-param="watermark_info"]')).toBeNull()
    expect(host.textContent).not.toContain('水印')
  })

  it('drops top-level optional objects whose children are not template fields', () => {
    const host = mountStatic(imageModel([
      { name: 'aspect_ratio', label: 'Aspect ratio', type: 'string', choices: ['1:1'], defaultValue: '1:1' },
      { name: 'watermark_info', label: 'Watermark info', type: 'object', properties: [{ name: 'enabled', label: 'Enabled', type: 'boolean' }] },
      { name: 'n', label: 'N', type: 'integer', minimum: 1, maximum: 4, defaultValue: 1 },
    ]))
    expect(host.querySelector('[data-studio-model-param="watermark_info"]')).toBeNull()
    expect(host.textContent).not.toContain('水印')
  })

  it('detects image roles only from schema shape, not model names', () => {
    const model = imageModel([
      { name: 'aspect_ratio', label: 'Ratio', type: 'string', choices: ['1:1'] },
      { name: 'n', label: 'N', type: 'integer', minimum: 1, maximum: 3 },
      { name: 'whatever_name', label: 'Any', type: 'string', choices: ['a', 'b'] },
    ])
    const fields = canvasModelParameterFields(model, {})
    expect(fields.map(field => [field.name, canvasSchemaVisualRole(model, field)])).toEqual([
      ['aspect_ratio', 'aspect-ratio'], ['n', 'count'], ['whatever_name', 'choice-tiles'],
    ])
    const host = mountStatic(model)
    expect(host.querySelector('[data-studio-model-param="whatever_name"]')).toBeNull()
  })
})

describe('interactions keep raw backend values', () => {
  it('writes selected image ratio/count values after click', () => {
    const model = imageModel([
      { name: 'aspect_ratio', label: 'Aspect ratio', type: 'string', choices: ['1:1', '16:9'], defaultValue: '1:1' },
      { name: 'n', label: 'N', type: 'integer', minimum: 1, maximum: 4, defaultValue: 1 },
    ])
    const view = mountInteractive(model)
    act(() => { (view.container.querySelector('button[data-choice-value="16:9"]') as HTMLButtonElement).click() })
    expect(view.latest().aspect_ratio).toBe('16:9')
    act(() => { (view.container.querySelector('button[data-choice-value="3"]') as HTMLButtonElement).click() })
    expect(view.latest().n).toBe(3)
  })

  it('renders text model switches without descriptions', () => {
    const model: UserModelListItem = {
      id: 3, modelCode: 'text-model', modelName: 'Text', modelType: 'text', parameterRules: [],
      parameterSchema: [
        { name: 'reasoningEnabled', label: 'Reasoning', type: 'boolean', defaultValue: false, description: '是否开启深度思考。' },
        { name: 'reasoningLevel', label: 'Level', type: 'string', choices: ['low', 'high'], defaultValue: 'low' },
        { name: 'includeReasoning', label: 'Include reasoning', type: 'boolean', defaultValue: false },
        { name: 'temperature', label: 'Temperature', type: 'number', defaultValue: 0.7 },
      ],
    }
    const host = mountStatic(model)
    expect(host.textContent).not.toContain('是否开启深度思考')
    expect(host.querySelector('.studio-schema-param__description')).toBeNull()
    expect(host.querySelector('[data-studio-model-param="reasoningEnabled"]')).not.toBeNull()
  })
})

describe('audio and duration controls', () => {
  it('keeps the standard three video groups even when schema declares audio/multi-shot/count', () => {
    const model = videoModel([
      { name: 'aspect_ratio', label: 'Ratio', type: 'string', choices: ['16:9'], defaultValue: '16:9' },
      { name: 'audio_type', label: 'Audio type', type: 'string', choices: ['all', 'speech_only'], defaultValue: 'all' },
      { name: 'multi_shot', label: 'Multi shot', type: 'boolean', defaultValue: false },
      { name: 'n', label: 'N', type: 'integer', minimum: 1, maximum: 3, defaultValue: 1 },
    ])
    const host = mountStatic(model)
    expect([...host.querySelectorAll('[data-studio-model-param]')].map(node => node.getAttribute('data-studio-model-param'))).toEqual(['aspect_ratio'])
    expect(host.querySelector('[data-studio-model-param="audio_type"]')).toBeNull()
    expect(host.querySelector('[data-studio-model-param="multi_shot"]')).toBeNull()
    expect(host.querySelector('[data-studio-model-param="n"]')).toBeNull()
  })

  it('renders duration as a slider for ranges and hides automatic only when schema lacks -1', () => {
    const host = mountStatic(videoModel([
      { name: 'duration', label: 'Duration', type: 'integer', minimum: 2, maximum: 30, step: 1, defaultValue: 5 },
    ]))
    const group = host.querySelector('[data-studio-model-param="duration"]')!
    expect(group.textContent).toContain('5 秒')
    expect(group.textContent).toContain('生成内容的时长。')
    expect(group.querySelector('.ant-slider')).not.toBeNull()
    expect(group.textContent).not.toContain('自动时长')
  })
})
