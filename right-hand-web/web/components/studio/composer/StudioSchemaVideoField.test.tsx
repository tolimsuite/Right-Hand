// @vitest-environment jsdom
import { act, createElement, useState } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { renderToStaticMarkup } from 'react-dom/server'
import { afterEach, describe, expect, it } from 'vitest'
import type { UserModelListItem } from '@/types/business-api'
import type { ModelParameter } from '@/types/modelParameters'
import { canvasModelParameterFields, canvasSchemaVisualRole } from '@/utils/studio/modelParameterSchema'
import { StudioSchemaVideoFields } from './StudioSchemaVideoField'

(globalThis as typeof globalThis & { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true

const visualSchema: ModelParameter[] = [
  { name: 'ratio', label: 'Ratio', type: 'string', widget: 'aspect-ratio', defaultValue: '16:9', choices: ['21:9', '16:9', '9:16', '4:3', '3:4', '1:1', 'adaptive'] },
  { name: 'duration', label: 'Duration', type: 'integer', widget: 'duration-slider', defaultValue: 5, choices: [-1, 5, 8, 10] },
  { name: 'generate_audio_switch', label: 'Generate audio', type: 'boolean', widget: 'audio-toggle', defaultValue: false },
  { name: 'resolution', label: 'Resolution', type: 'string', widget: 'choice-tiles', defaultValue: '1080p', choices: ['480p', '720p', '1080p', '4k'] },
  { name: 'output_format', label: 'Output format', type: 'string', defaultValue: 'mp4', choices: ['mp4'] },
  { name: 'return_last_frame', label: 'Return last frame', type: 'boolean', widget: 'choice-tiles', defaultValue: true },
]

function videoModel(parameterSchema: ModelParameter[] = visualSchema): UserModelListItem {
  return {
    id: 1,
    modelCode: 'visual-video-model',
    modelName: 'Visual Video',
    modelType: 'video',
    capabilityCode: 'text_to_video',
    generateMode: 'text_to_video',
    parameterSchema,
    parameterRules: [],
    capability: {
      sizeOptions: ['360P', '2K'],
      aspectRatioOptions: ['2:1'],
      defaultSize: '2K',
      defaultAspectRatio: '2:1',
      durationOptions: [3, 6],
      defaultDurationSeconds: 3,
    },
    defaultSizeCode: '2K',
    defaultAspectRatio: '2:1',
    defaultDurationSeconds: 3,
  }
}

const imageSchema: ModelParameter[] = [
  { name: 'aspect_ratio', label: 'Aspect ratio', type: 'string', widget: 'aspect-ratio', defaultValue: '1:1', choices: ['1:1', '16:9', '9:16'] },
  { name: 'n', label: 'N', type: 'integer', minimum: 1, maximum: 4, step: 1, defaultValue: 1 },
  { name: 'size', label: 'Size', type: 'string', defaultValue: '2K', choices: ['1K', '1.5K', '2K'], description: 'Size (1K/1.5K/2K) or Width x Height' },
  { name: 'background', label: 'Background', type: 'string', choices: ['transparent', 'opaque', 'auto'] },
  { name: 'output_format', label: 'Output format', type: 'string', choices: ['png', 'jpeg'] },
  { name: 'watermark', label: 'Watermark', type: 'boolean', choices: ['true', 'false'] },
  { name: 'layer_decomposition', label: 'Layer decomposition', type: 'boolean' },
  { name: 'response_format', label: 'Response format', type: 'string', choices: ['url', 'b64_json'] },
  { name: 'optimize_prompt_options', label: 'Optimize options', type: 'object' },
]

function imageModel(parameterSchema: ModelParameter[] = imageSchema): UserModelListItem {
  return {
    id: 2,
    modelCode: 'visual-image-model',
    modelName: 'Visual Image',
    modelType: 'image',
    parameterSchema,
    parameterRules: [],
    maxOutputCount: 4,
    defaultOutputCount: 1,
  }
}

function mountStatic(model: UserModelListItem, values: Record<string, unknown> = {}, options: { errors?: Record<string, string>; showValidation?: boolean } = {}) {
  const fields = canvasModelParameterFields(model, values)
  const html = renderToStaticMarkup(createElement(StudioSchemaVideoFields, {
    model, fields, values, errors: options.errors ?? {}, showValidation: options.showValidation, onChange: () => undefined, mediaKind: model.modelType === 'video' ? 'video' : 'image',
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

describe('StudioSchemaVideoFields visual form', () => {
  it('renders schema choices as upstream visual controls in the required order without native selects', () => {
    const model = videoModel()
    const host = mountStatic(model)
    expect(host.querySelectorAll('select')).toHaveLength(0)
    expect(host.textContent).toContain('比例')
    expect(host.textContent).toContain('视频时长')
    expect(host.textContent).toContain('音频')
    expect(host.textContent).toContain('清晰度')
    expect(host.textContent).toContain('更多参数')
    expect(host.textContent).not.toContain('360P')
    expect(host.textContent).not.toContain('2K')
    expect(host.textContent).not.toContain('2:1')
    expect(host.querySelector('.studio-params-panel--generation')).toBeNull()
    const order = [...host.querySelectorAll('[data-studio-model-param]')].map((node) => node.getAttribute('data-studio-model-param'))
    expect(order.indexOf('ratio')).toBeLessThan(order.indexOf('duration'))
    expect(order.indexOf('duration')).toBeLessThan(order.indexOf('generate_audio_switch'))
    expect(order.indexOf('generate_audio_switch')).toBeLessThan(order.indexOf('resolution'))
    expect(order.indexOf('resolution')).toBeLessThan(order.indexOf('output_format'))

    const ratio = host.querySelector('[data-studio-model-param="ratio"]')!
    const ratios = [...ratio.querySelectorAll('button')]
    expect(ratios.map((button) => button.getAttribute('data-choice-value'))).toEqual(['21:9', '16:9', '9:16', '4:3', '3:4', '1:1', 'adaptive'])
    expect(ratios.filter((button) => button.getAttribute('aria-pressed') === 'true').map((button) => button.getAttribute('data-choice-value'))).toEqual(['16:9'])
    expect(ratios.find((button) => button.getAttribute('data-choice-value') === 'adaptive')?.textContent).toContain('自适应')
    expect(ratio.querySelector('.aspect-ratio-picker__shape')).not.toBeNull()

    const audio = host.querySelector('[data-studio-model-param="generate_audio_switch"]')!
    expect([...audio.querySelectorAll('button')].map((button) => button.textContent)).toEqual(['无声视频', '生成音频'])
    expect(audio.querySelector('button[aria-pressed="true"]')?.getAttribute('data-choice-value')).toBe('false')

    const resolution = host.querySelector('[data-studio-model-param="resolution"]')!
    const qualityButtons = [...resolution.querySelectorAll('button')]
    expect(qualityButtons.map((button) => button.textContent)).toEqual(['480P', '720P', '1080P', '4K'])
    expect(qualityButtons.map((button) => button.getAttribute('data-choice-value'))).toEqual(['480p', '720p', '1080p', '4k'])
    expect(qualityButtons.find((button) => button.getAttribute('aria-pressed') === 'true')?.getAttribute('data-choice-value')).toBe('1080p')

    const duration = host.querySelector('[data-studio-model-param="duration"]')!
    expect([...duration.querySelectorAll('button')].some((button) => button.textContent === '自动时长')).toBe(true)
    expect([...duration.querySelectorAll('button')].some((button) => button.textContent === '指定秒数')).toBe(true)
    const handle = duration.querySelector('[role="slider"]')!
    expect(handle.getAttribute('aria-valuemin')).toBe('5')
    expect(handle.getAttribute('aria-valuemax')).toBe('10')
    expect(handle.getAttribute('aria-valuenow')).toBe('5')
    expect(handle.getAttribute('aria-valuetext')).toBe('5 秒')
    expect(duration.querySelector('.studio-video-duration')).not.toBeNull()
    expect(duration.textContent).toContain('5 秒')

    const output = host.querySelector('[data-studio-model-param="output_format"]')!
    expect([...output.querySelectorAll('button')].map((button) => button.textContent)).toEqual(['MP4'])
    const lastFrame = host.querySelector('[data-studio-model-param="return_last_frame"]')!
    expect([...lastFrame.querySelectorAll('button')].map((button) => button.textContent)).toEqual(['开启', '关闭'])
    expect(lastFrame.querySelector('button[aria-pressed="true"]')?.textContent).toBe('开启')
  })

  it('only shows automatic duration when schema choices explicitly contain -1', () => {
    const model = videoModel(visualSchema.map((field) => field.name === 'duration'
      ? { ...field, choices: [5, 8, 10], defaultValue: 8 } : field))
    const host = mountStatic(model)
    const duration = host.querySelector('[data-studio-model-param="duration"]')!
    expect([...duration.querySelectorAll('button')].some((button) => button.textContent === '自动时长')).toBe(false)
    expect([...duration.querySelectorAll('button')].some((button) => button.textContent === '指定秒数')).toBe(false)
    expect(duration.querySelector('[role="slider"]')?.getAttribute('aria-valuenow')).toBe('8')
    expect(duration.textContent).toContain('8 秒')
  })

  it('hides automatic controls without -1, keeps an explicit -1 visible, and never invents missing defaults', () => {
    const withoutAuto = videoModel(visualSchema.map((field) => field.name === 'duration'
      ? { ...field, choices: [5, 8, 10], defaultValue: 5 } : field))
    const host = mountStatic(withoutAuto, { duration: -1 })
    const duration = host.querySelector('[data-studio-model-param="duration"]')!
    expect([...duration.querySelectorAll('button')].some((button) => button.textContent === '自动时长')).toBe(false)
    expect(duration.textContent).toContain('-1 秒')

    const withoutDefaults = videoModel(visualSchema.map((field) => ({ ...field, defaultValue: undefined })))
    const defaultsHost = mountStatic(withoutDefaults)
    for (const name of ['ratio', 'generate_audio_switch', 'resolution', 'return_last_frame']) {
      const section = defaultsHost.querySelector('[data-studio-model-param="' + name + '"]')!
      expect(section.querySelectorAll('button[aria-pressed="true"]')).toHaveLength(0)
    }
  })

  it('renders continuous min/max/step duration ranges and single-value durations as fixed values', () => {
    const rangeModel = videoModel(visualSchema.map((field) => field.name === 'duration'
      ? { name: 'duration', label: 'Duration', type: 'integer', widget: 'duration-slider', minimum: 4, maximum: 15, step: 1, defaultValue: 6 } : field))
    const rangeHost = mountStatic(rangeModel)
    const range = rangeHost.querySelector('[data-studio-model-param="duration"] [role="slider"]')!
    expect(range.getAttribute('aria-valuemin')).toBe('4')
    expect(range.getAttribute('aria-valuemax')).toBe('15')
    expect(range.getAttribute('aria-valuenow')).toBe('6')
    expect(rangeHost.querySelector('[data-studio-model-param="duration"]')?.textContent).toContain('6 秒')
    expect(rangeHost.querySelectorAll('[data-studio-model-param="duration"] .studio-schema-video-duration__ticks')).toHaveLength(0)

    const fixedModel = videoModel(visualSchema.map((field) => field.name === 'duration'
      ? { name: 'duration', label: 'Duration', type: 'integer', widget: 'duration-slider', choices: [5], defaultValue: 5 } : field))
    const fixedHost = mountStatic(fixedModel)
    const fixedDuration = fixedHost.querySelector('[data-studio-model-param="duration"]')!
    expect(fixedDuration.querySelector('[role="slider"]')).toBeNull()
    expect(fixedDuration.textContent).toContain('5 秒')
    expect([...fixedDuration.querySelectorAll('button')].some((button) => button.textContent === '自动时长')).toBe(false)
  })

  it('falls back to a basic text input when an aspect-ratio widget has no choices', () => {
    const model = videoModel([{ name: 'aspect_ratio', label: 'Aspect ratio', type: 'string', widget: 'aspect-ratio' }])
    const host = mountStatic(model)
    const field = host.querySelector('[data-studio-model-param="aspect_ratio"]')!
    expect(field.querySelector('input[type="text"]')).not.toBeNull()
    expect(field.querySelector('input')?.getAttribute('placeholder')).toBe('比例格式 X:Y，例如 16:9；auto 表示自适应')
    expect(field.textContent).toContain('比例格式 X:Y，例如 16:9；auto 表示自适应')
    expect(field.querySelectorAll('button')).toHaveLength(0)
    expect(field.querySelector('select')).toBeNull()
  })

  it('writes modelParameters only after an interaction and preserves raw backend choice values', async () => {
    const model = videoModel()
    const calls: Array<[string, unknown]> = []
    let latest: Record<string, unknown> = {}
    function Harness() {
      const [values, setValues] = useState<Record<string, unknown>>({})
      latest = values
      const fields = canvasModelParameterFields(model, values)
      return createElement(StudioSchemaVideoFields, {
        model, fields, values, errors: {},
        onChange: (name: string, next: unknown) => {
          calls.push([name, next])
          setValues(current => ({ ...current, [name]: next }))
        },
      })
    }
    const host = document.createElement('div')
    document.body.appendChild(host)
    let root!: Root
    await act(async () => { root = createRoot(host); root.render(createElement(Harness)); roots.push(root) })
    expect(calls).toEqual([])
    expect(latest).toEqual({})
    const click = async (selector: string, text?: string) => {
      const candidates = [...host.querySelectorAll<HTMLButtonElement>(selector)]
      const target = text === undefined ? candidates[0] : candidates.find((button) => button.textContent?.trim() === text)
      expect(target).toBeDefined()
      await act(async () => { target!.click() })
    }
    await click('[data-studio-model-param="ratio"] button[data-choice-value="9:16"]')
    expect(calls.at(-1)).toEqual(['ratio', '9:16'])
    expect(host.querySelector('[data-studio-model-param="ratio"] button[data-choice-value="9:16"]')?.getAttribute('aria-pressed')).toBe('true')
    await click('[data-studio-model-param="generate_audio_switch"] button', '生成音频')
    expect(calls.at(-1)).toEqual(['generate_audio_switch', true])
    await click('[data-studio-model-param="resolution"] button[data-choice-value="4k"]')
    expect(calls.at(-1)).toEqual(['resolution', '4k'])
    expect(host.querySelector('[data-studio-model-param="resolution"] button[data-choice-value="4k"]')?.getAttribute('aria-pressed')).toBe('true')
    await click('[data-studio-model-param="duration"] button', '自动时长')
    expect(calls.at(-1)).toEqual(['duration', -1])
    expect(host.querySelector('[data-studio-model-param="duration"] .studio-video-duration__value')?.textContent).toBe('自动')
    await click('[data-studio-model-param="duration"] button', '指定秒数')
    expect(calls.at(-1)).toEqual(['duration', 5])
    expect(latest).toMatchObject({ ratio: '9:16', generate_audio_switch: true, resolution: '4k', duration: 5 })
  })
})

describe('StudioSchemaVideoFields image generation form', () => {
  it('hides protocol fields and gives clear hints for text fields without fixed choices', () => {
    const model = imageModel([
      { name: 'aspect_ratio', label: 'Aspect ratio', type: 'string', defaultValue: 'auto', description: 'Aspect ratio X:Y or auto' },
      { name: 'size', label: 'Size', type: 'string', description: 'Width x Height or auto' },
      { name: 'response_format', label: 'Response format', type: 'string', choices: ['url', 'b64_json'], defaultValue: 'url', widget: 'hidden' },
      { name: 'seed', label: 'Seed', type: 'string', description: 'Random seed; leave empty for random' },
    ])
    const host = mountStatic(model, { response_format: 'b64_json' })

    expect(host.querySelector('[data-studio-model-param="response_format"]')).toBeNull()
    expect(host.textContent).not.toContain('返回格式')
    expect(host.textContent).not.toContain('B64_JSON')
    expect(host.querySelectorAll('select')).toHaveLength(0)

    const ratio = host.querySelector('[data-studio-model-param="aspect_ratio"]')!
    expect(ratio.querySelector('input')?.getAttribute('placeholder')).toBe('默认 auto')
    expect(ratio.textContent).toContain('比例格式 X:Y，例如 16:9；auto 表示自适应')
    expect(ratio.querySelectorAll('button')).toHaveLength(0)

    const size = host.querySelector('[data-schema-role="custom-size"] input')!
    expect(size.getAttribute('placeholder')).toBe('宽x高，例如 1280x720；或 auto')

    const seed = host.querySelector('[data-studio-model-param="seed"]')!
    expect(seed.querySelector('input')?.getAttribute('placeholder')).toBe('请输入随机种子')
    expect(seed.textContent).toContain('Random seed; leave empty for random')

    const editCapability = { ...model, capabilityCode: 'wand_minimax_image_edits', generateMode: 'image_to_image' }
    const editHost = mountStatic(editCapability, { response_format: 'b64_json' })
    expect(editHost.querySelector('[data-studio-model-param="response_format"]')).toBeNull()
    expect(editHost.querySelector('[data-studio-model-param="aspect_ratio"] input')?.getAttribute('placeholder')).toBe('默认 auto')
    expect(editHost.querySelector('[data-studio-model-param="aspect_ratio"]')?.textContent).toContain('比例格式 X:Y，例如 16:9；auto 表示自适应')
  })

  it('renders ratio tiles, count tiles, quality/custom size, background, format and watermark from the schema', () => {
    const model = imageModel()
    const host = mountStatic(model)
    expect(host.querySelectorAll('select')).toHaveLength(0)
    expect(host.textContent).toContain('比例')
    expect(host.textContent).toContain('张数')
    expect(host.textContent).toContain('清晰度')
    expect(host.textContent).toContain('自定义尺寸')
    expect(host.textContent).toContain('背景')
    expect(host.textContent).toContain('输出格式')
    expect(host.textContent).toContain('水印')
    expect(host.textContent).toContain('更多参数')

    const ratio = host.querySelector('[data-studio-model-param="aspect_ratio"]')!
    expect(ratio.querySelectorAll('.aspect-ratio-picker__shape').length).toBe(3)
    expect(ratio.querySelector('button[aria-pressed="true"]')?.getAttribute('data-choice-value')).toBe('1:1')

    const count = host.querySelector('[data-studio-model-param="n"]')!
    expect([...count.querySelectorAll('button')].map((button) => button.textContent)).toEqual(['1张', '2张', '3张', '4张'])
    expect(count.querySelector('button[aria-pressed="true"]')?.getAttribute('data-choice-value')).toBe('1')

    const size = host.querySelector('[data-studio-model-param="size"][data-schema-role="quality"]')!
    expect([...size.querySelectorAll('button')].map((button) => button.textContent)).toEqual(['1K', '1.5K', '2K'])
    expect(size.querySelector('button[aria-pressed="true"]')?.getAttribute('data-choice-value')).toBe('2K')
    const custom = host.querySelector('[data-schema-role="custom-size"] input[aria-label="自定义尺寸（宽x高）"]')!
    expect(custom).not.toBeNull()

    const background = host.querySelector('[data-studio-model-param="background"]')!
    expect([...background.querySelectorAll('button')].map((button) => button.textContent)).toEqual(['自动', '透明', '不透明'])
    const format = host.querySelector('[data-studio-model-param="output_format"]')!
    expect([...format.querySelectorAll('button')].map((button) => button.textContent)).toEqual(['PNG', 'JPEG'])
    const watermark = host.querySelector('[data-studio-model-param="watermark"]')!
    expect([...watermark.querySelectorAll('button')].map((button) => button.textContent)).toEqual(['开启', '关闭'])

    const roleOrder = [...host.querySelectorAll('[data-studio-model-param]')].map((node) => node.getAttribute('data-schema-role'))
    expect(roleOrder.indexOf('aspect-ratio')).toBeLessThan(roleOrder.indexOf('count'))
    expect(roleOrder.indexOf('count')).toBeLessThan(roleOrder.indexOf('quality'))
    expect(roleOrder.indexOf('quality')).toBeLessThan(roleOrder.indexOf('custom-size'))
    expect(roleOrder.indexOf('output-format')).toBeLessThan(roleOrder.indexOf('watermark'))
  })

  it('shows the fixed-count hint when the model only supports one image', () => {
    const host = mountStatic(imageModel(imageSchema.map(field => field.name === 'n'
      ? { ...field, minimum: 1, maximum: 1, defaultValue: 1 } : field)), {})
    const count = host.querySelector('[data-studio-model-param="n"]')!
    expect(count.textContent).toContain('当前模型仅支持 1 张')
    expect(count.querySelectorAll('button')).toHaveLength(0)
    expect(count.querySelector('input')).toBeNull()
  })

  it('shows the fixed single-image count from the top-level model limit even when the schema has no count field', () => {
    const schemaWithoutCount = imageSchema.filter(field => field.name !== 'n')
    const seedreamLike = { ...imageModel(schemaWithoutCount), maxOutputCount: 1, defaultOutputCount: 1 }
    const host = mountStatic(seedreamLike, {})
    expect(host.textContent).toContain('张数')
    expect(host.textContent).toContain('当前模型仅支持 1 张')
    expect(host.querySelector('[data-studio-model-param="n"]')).toBeNull()
    // Multi-image models without a schema count field must not get invented choices.
    const multiWithoutCount = mountStatic({ ...imageModel(schemaWithoutCount), maxOutputCount: 4, defaultOutputCount: 1 }, {})
    expect(multiWithoutCount.textContent).not.toContain('当前模型仅支持')
    expect(multiWithoutCount.querySelector('[data-schema-role="count"]')).toBeNull()
  })

  it('never repeats “使用模型默认” and keeps missing defaults unselected with a neutral required hint', () => {
    const model = videoModel(visualSchema.map(field => ({ ...field, defaultValue: undefined })))
    const host = mountStatic(model, {})
    expect(host.textContent).not.toContain('使用模型默认')
    expect(host.querySelectorAll('button[aria-pressed="true"]')).toHaveLength(0)
    expect(host.textContent).not.toContain('请填写此项')

    const requiredResolution: ModelParameter = { name: 'resolution', label: 'Resolution', type: 'string', required: true, choices: ['768P', '2K'] }
    const requiredModel = videoModel([requiredResolution])
    const initial = mountStatic(requiredModel, {}, { errors: { resolution: '请填写此项' } })
    expect(initial.textContent).toContain('清晰度 *')
    expect(initial.textContent).toContain('请选择')
    expect(initial.textContent).not.toContain('使用模型默认')
    expect(initial.querySelector('[role="alert"]')).toBeNull()
    const afterInteraction = mountStatic(requiredModel, {}, { errors: { resolution: '请填写此项' }, showValidation: true })
    expect(afterInteraction.textContent).toContain('请填写此项')
    expect(afterInteraction.querySelector('[role="alert"]')?.textContent).toBe('请填写此项')
    const withDefault = mountStatic(videoModel([{ ...requiredResolution, defaultValue: '2K' }]), {})
    expect(withDefault.querySelector('[data-studio-model-param="resolution"] button[aria-pressed="true"]')?.textContent).toBe('2K')
    expect(withDefault.textContent).not.toContain('请选择')
  })

  it('writes raw schema names for image tiles and the custom W×H size', async () => {
    const model = imageModel()
    const calls: Array<[string, unknown]> = []
    let latest: Record<string, unknown> = {}
    function Harness() {
      const [values, setValues] = useState<Record<string, unknown>>({})
      latest = values
      const fields = canvasModelParameterFields(model, values)
      return createElement(StudioSchemaVideoFields, {
        model, mediaKind: 'image', fields, values, errors: {},
        onChange: (name: string, next: unknown) => { calls.push([name, next]); setValues(current => ({ ...current, [name]: next })) },
      })
    }
    const host = document.createElement('div')
    document.body.appendChild(host)
    let root!: Root
    await act(async () => { root = createRoot(host); root.render(createElement(Harness)); roots.push(root) })
    await act(async () => { (host.querySelector('[data-studio-model-param="background"] button[data-choice-value="transparent"]') as HTMLButtonElement).click() })
    expect(calls.at(-1)).toEqual(['background', 'transparent'])
    await act(async () => { (host.querySelector('[data-studio-model-param="output_format"] button[data-choice-value="png"]') as HTMLButtonElement).click() })
    expect(calls.at(-1)).toEqual(['output_format', 'png'])
    await act(async () => { (host.querySelector('[data-studio-model-param="watermark"] button[data-choice-value="false"]') as HTMLButtonElement).click() })
    expect(calls.at(-1)).toEqual(['watermark', false])
    const input = host.querySelector('[data-schema-role="custom-size"] input') as HTMLInputElement
    await act(async () => {
      const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value')!.set!
      setter.call(input, '1024x768')
      input.dispatchEvent(new Event('input', { bubbles: true }))
    })
    expect(latest).toMatchObject({ background: 'transparent', output_format: 'png', watermark: false, size: '1024x768' })
  })

  it('classifies roles only from declared schema fields and hides rule-forbidden optional fields', () => {
    const model = imageModel()
    const fields = canvasModelParameterFields(model, { size: '1024x1024' })
    expect(canvasSchemaVisualRole(model, fields.find(field => field.name === 'background')!)).toBe('background')
    expect(fields.some(field => field.name === 'color')).toBe(false)
  })
})
