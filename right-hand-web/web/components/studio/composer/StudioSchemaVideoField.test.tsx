// @vitest-environment jsdom
import { act, createElement, useState } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { renderToStaticMarkup } from 'react-dom/server'
import { afterEach, describe, expect, it } from 'vitest'
import type { UserModelListItem } from '@/types/business-api'
import type { ModelParameter, ModelParameterRule } from '@/types/modelParameters'
import { canvasModelParameterErrors, canvasModelParameterFields, canvasSchemaVisualRole } from '@/utils/studio/modelParameterSchema'
import { StudioSchemaVideoField, StudioSchemaVideoFields } from './StudioSchemaVideoField'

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
  { name: 'negative_prompt', label: 'Negative prompt', type: 'string' },
  { name: 'background', label: 'Background', type: 'string', choices: ['transparent', 'opaque', 'auto'] },
  { name: 'output_format', label: 'Output format', type: 'string', choices: ['png', 'jpeg'] },
  { name: 'watermark', label: 'Watermark', type: 'boolean', choices: ['true', 'false'] },
  { name: 'layer_decomposition', label: 'Layer decomposition', type: 'boolean' },
  { name: 'response_format', label: 'Response format', type: 'string', choices: ['url', 'b64_json'] },
  { name: 'optimize_prompt_options', label: 'Optimize options', type: 'object' },
  { name: 'images', label: 'Images', type: 'array', widget: 'image' },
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

function mountStatic(model: UserModelListItem, values: Record<string, unknown> = {}, options: { errors?: Record<string, string>; showValidation?: boolean; videoModeLabel?: string } = {}) {
  const fields = canvasModelParameterFields(model, values)
  const html = renderToStaticMarkup(createElement(StudioSchemaVideoFields, {
    model, fields, values, errors: options.errors ?? {}, showValidation: options.showValidation, videoModeLabel: options.videoModeLabel, onChange: () => undefined, mediaKind: model.modelType === 'video' ? 'video' : 'image',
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
  it('renders named-reference subjects in the single-field editor and keeps them out of the unified template', () => {
    const subjectModel = videoModel([
      { name: 'prompt', label: '提示词', type: 'string' },
      { name: 'subjects', label: '主体参考', type: 'array', widget: 'image', items: { name: 'item', type: 'string' } },
    ])
    const subjectsField = canvasModelParameterFields(subjectModel).find(field => field.name === 'subjects')!
    const host = document.createElement('div')
    host.innerHTML = renderToStaticMarkup(createElement(StudioSchemaVideoField, {
      model: subjectModel, field: subjectsField,
      value: [{ name: 'girl', images: ['girl_image'], videos: ['girl_motion'], voice_id: 'voice-1' }],
      onChange: () => undefined,
    }))
    expect(host.querySelector('[data-schema-role="subjects"]')).not.toBeNull()
    expect(host.querySelectorAll('textarea').length).toBe(0)
    expect(host.querySelector('input[aria-label="主体 1 名称"]')?.getAttribute('value')).toBe('girl')
    expect(host.querySelector('input[aria-label="主体 1 图片引用名称"]')?.getAttribute('value')).toBe('girl_image')
    expect(host.querySelector('input[aria-label="主体 1 视频引用名称"]')?.getAttribute('value')).toBe('girl_motion')
    expect(host.querySelector('input[aria-label="主体 1 音色 ID"]')?.getAttribute('value')).toBe('voice-1')
    expect(host.textContent).toContain('不要填写 URL')
    const unified = mountStatic(subjectModel)
    expect(unified.querySelector('.studio-schema-fields > [data-schema-role="subjects"]')).toBeNull()
    expect(unified.querySelector('.studio-schema-more-params [data-schema-role="subjects"]')).not.toBeNull()
  })

  it('renders schema choices as upstream visual controls in the required order without native selects', () => {
    const model = videoModel()
    const host = mountStatic(model)
    expect(host.querySelectorAll('select')).toHaveLength(0)
    expect(host.textContent).toContain('比例')
    expect(host.textContent).toContain('视频时长')
    expect(host.textContent).toContain('音频')
    expect(host.textContent).toContain('清晰度')
    const more = host.querySelector('.studio-schema-more-params')
    expect(more).not.toBeNull()
    expect(more?.querySelector('[data-studio-model-param="output_format"]')).not.toBeNull()
    expect(more?.querySelector('[data-studio-model-param="return_last_frame"]')).not.toBeNull()
    expect(host.textContent).not.toContain('360P')
    expect(host.textContent).not.toContain('2K')
    expect(host.textContent).not.toContain('2:1')
    expect(host.querySelector('.studio-params-panel--generation')).toBeNull()
    const order = [...host.querySelectorAll('[data-studio-model-param]')].map((node) => node.getAttribute('data-studio-model-param'))
    expect(order.indexOf('ratio')).toBeLessThan(order.indexOf('duration'))
    expect(order.indexOf('duration')).toBeLessThan(order.indexOf('resolution'))
    expect(order.indexOf('resolution')).toBeLessThan(order.indexOf('generate_audio_switch'))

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

    expect(host.querySelector('.studio-schema-fields > [data-studio-model-param="output_format"]')).toBeNull()
    expect(host.querySelector('.studio-schema-fields > [data-studio-model-param="return_last_frame"]')).toBeNull()
    expect(more?.querySelector('[data-studio-model-param="return_last_frame"] button[aria-pressed="true"]')?.getAttribute('data-choice-value')).toBe('true')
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
    for (const name of ['ratio', 'generate_audio_switch', 'resolution']) {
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
    expect(fixedDuration.querySelector('.studio-video-duration')).toBeNull()
    expect(fixedDuration.querySelector('input')).toBeNull()
    expect(fixedDuration.querySelector('.studio-params-panel__fixed-count')?.textContent).toContain('固定 5 秒')
    expect(fixedDuration.querySelector('[data-studio-param-description="duration"]')?.textContent).toContain('视频时长')
    expect(fixedDuration.textContent).toContain('5 秒')
    expect([...fixedDuration.querySelectorAll('button')].some((button) => button.textContent === '自动时长')).toBe(false)
  })

  it('falls back to a basic text input when an aspect-ratio widget has no choices', () => {
    const model = videoModel([{ name: 'aspect_ratio', label: 'Aspect ratio', type: 'string', widget: 'aspect-ratio' }])
    const host = mountStatic(model)
    const field = host.querySelector('[data-studio-model-param="aspect_ratio"]')!
    expect(field.querySelector('input[type="text"]')).not.toBeNull()
    expect(field.querySelector('input')?.getAttribute('placeholder')).toBe('比例格式 X:Y，例如 16:9；选“自动”由模型决定')
    expect(field.textContent).toContain('比例格式 X:Y，例如 16:9；选“自动”由模型决定')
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
    expect(ratio.textContent).toContain('比例格式 X:Y，例如 16:9；选“自动”由模型决定')
    expect(ratio.querySelectorAll('button')).toHaveLength(0)

    expect(host.querySelector('[data-schema-role="custom-size"] input')).toBeNull()
    expect(host.querySelector('[data-schema-role="custom-size"] button')?.textContent).toBe('自定义尺寸')

    expect(host.querySelector('.studio-schema-fields > [data-studio-model-param="seed"]')).toBeNull()
    expect(host.querySelector('.studio-schema-more-params [data-studio-model-param="seed"]')).not.toBeNull()

    const editCapability = { ...model, capabilityCode: 'wand_minimax_image_edits', generateMode: 'image_to_image' }
    const editHost = mountStatic(editCapability, { response_format: 'b64_json' })
    expect(editHost.querySelector('[data-studio-model-param="response_format"]')).toBeNull()
    expect(editHost.querySelector('[data-studio-model-param="aspect_ratio"] input')?.getAttribute('placeholder')).toBe('默认 auto')
    expect(editHost.querySelector('[data-studio-model-param="aspect_ratio"]')?.textContent).toContain('比例格式 X:Y，例如 16:9；选“自动”由模型决定')
  })

  it('renders the five shared image controls in the main area and keeps other schema fields in more params', () => {
    const model = imageModel()
    const host = mountStatic(model)
    expect(host.querySelectorAll('select')).toHaveLength(0)
    const main = host.querySelector('.studio-schema-fields')!
    const mainText = [...main.children]
      .filter(child => !child.classList.contains('studio-schema-more-params'))
      .map(child => child.textContent).join('')
    expect(mainText).toContain('比例')
    expect(mainText).toContain('张数')
    expect(mainText).toContain('清晰度')
    expect(mainText).toContain('自定义尺寸')
    expect(mainText).not.toContain('背景')
    expect(mainText).not.toContain('输出格式')
    expect(mainText).not.toContain('水印')
    const more = host.querySelector('.studio-schema-more-params')
    expect(more).not.toBeNull()
    expect(host.textContent).toContain('更多参数')
    for (const name of ['background', 'output_format', 'watermark', 'layer_decomposition', 'response_format', 'optimize_prompt_options']) {
      expect(host.querySelector(`.studio-schema-fields > [data-studio-model-param="${name}"]`)).toBeNull()
      expect(more?.querySelector(`[data-studio-model-param="${name}"]`)).not.toBeNull()
    }

    const ratio = host.querySelector('[data-studio-model-param="aspect_ratio"]')!
    expect(ratio.querySelectorAll('.aspect-ratio-picker__shape').length).toBe(3)
    expect(ratio.querySelector('button[aria-pressed="true"]')?.getAttribute('data-choice-value')).toBe('1:1')

    const count = host.querySelector('[data-studio-model-param="n"]')!
    expect([...count.querySelectorAll('button')].map((button) => button.textContent)).toEqual(['1张', '2张', '3张', '4张'])
    expect(count.querySelector('button[aria-pressed="true"]')?.getAttribute('data-choice-value')).toBe('1')

    const size = host.querySelector('[data-studio-model-param="size"][data-schema-role="quality"]')!
    expect([...size.querySelectorAll('button')].map((button) => button.textContent)).toEqual(['1K', '1.5K', '2K'])
    expect(size.querySelector('button[aria-pressed="true"]')?.getAttribute('data-choice-value')).toBe('2K')
    expect(host.querySelector('[data-schema-role="custom-size"] input[aria-label="自定义尺寸（宽x高）"]')).toBeNull()
    expect(host.querySelector('[data-schema-role="custom-size"] button')?.textContent).toBe('自定义尺寸')

    const roleOrder = [...host.querySelectorAll('.studio-schema-fields > [data-schema-role]')].map((node) => node.getAttribute('data-schema-role'))
    // Fixed image template: 张数 → 比例 → 清晰度/尺寸 → 参考图/输入 → 反向提示词
    expect(roleOrder.indexOf('count')).toBeLessThan(roleOrder.indexOf('aspect-ratio'))
    expect(roleOrder.indexOf('aspect-ratio')).toBeLessThan(roleOrder.indexOf('quality'))
    expect(roleOrder.indexOf('quality')).toBeLessThan(roleOrder.indexOf('custom-size'))
    expect(roleOrder.indexOf('custom-size')).toBeLessThan(roleOrder.indexOf('reference-input'))
    expect(roleOrder.indexOf('reference-input')).toBeLessThan(roleOrder.indexOf('negative-prompt'))
    expect(roleOrder).toEqual(['count', 'aspect-ratio', 'quality', 'custom-size', 'reference-input', 'negative-prompt'])
  })

  it('shows the fixed-count hint when the model only supports one image', () => {
    const host = mountStatic(imageModel(imageSchema.map(field => field.name === 'n'
      ? { ...field, minimum: 1, maximum: 1, defaultValue: 1 } : field)), {})
    const count = host.querySelector('[data-studio-model-param="n"]')!
    expect(count.textContent).toContain('当前模型仅支持 1 张')
    expect(count.querySelectorAll('button')).toHaveLength(0)
    expect(count.querySelector('input')).toBeNull()
  })

  it('hides the count block for single-image models even when the schema has no count field', () => {
    const schemaWithoutCount = imageSchema.filter(field => field.name !== 'n')
    const seedreamLike = { ...imageModel(schemaWithoutCount), maxOutputCount: 1, defaultOutputCount: 1 }
    const host = mountStatic(seedreamLike, {})
    expect(host.textContent).not.toContain('张数')
    expect(host.textContent).not.toContain('当前模型仅支持')
    expect(host.querySelector('[data-studio-model-param="n"]')).toBeNull()
    expect(host.querySelector('[data-schema-role="count"]')).toBeNull()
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
    const initial = mountStatic(requiredModel, {}, { errors: { resolution: '请选择清晰度' } })
    expect(initial.textContent).toContain('清晰度 *')
    expect(initial.textContent).toContain('请选择')
    expect(initial.textContent).not.toContain('使用模型默认')
    expect(initial.querySelector('[role="alert"]')).toBeNull()
    const afterInteraction = mountStatic(requiredModel, {}, { errors: { resolution: '请选择清晰度' }, showValidation: true })
    expect(afterInteraction.textContent).toContain('请选择清晰度')
    expect(afterInteraction.querySelector('[role="alert"]')?.textContent).toBe('请选择清晰度')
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
    await act(async () => { (host.querySelector('[data-studio-model-param="aspect_ratio"] button[data-choice-value="16:9"]') as HTMLButtonElement).click() })
    expect(calls.at(-1)).toEqual(['aspect_ratio', '16:9'])
    await act(async () => { (host.querySelector('[data-studio-model-param="n"] button[data-choice-value="2"]') as HTMLButtonElement).click() })
    expect(calls.at(-1)).toEqual(['n', 2])
    await act(async () => { (host.querySelector('[data-schema-role="custom-size"] button') as HTMLButtonElement).click() })
    const input = host.querySelector('[data-schema-role="custom-size"] input') as HTMLInputElement
    await act(async () => {
      const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value')!.set!
      setter.call(input, '1024x768')
      input.dispatchEvent(new Event('input', { bubbles: true }))
    })
    expect(latest).toMatchObject({ aspect_ratio: '16:9', n: 2, size: '1024x768' })
  })

  it('classifies roles only from declared schema fields and hides rule-forbidden optional fields', () => {
    const model = imageModel()
    const fields = canvasModelParameterFields(model, { size: '1024x1024' })
    expect(canvasSchemaVisualRole(model, fields.find(field => field.name === 'background')!)).toBe('background')
    expect(fields.some(field => field.name === 'color')).toBe(false)
  })
})

describe('StudioSchemaVideoFields duration consistency', () => {
  it('shows unconstrained video duration as a compact read-only default row, never a raw number input or boxed fallback', () => {
    const model = videoModel([{ name: 'duration', label: 'Duration', type: 'integer', defaultValue: 5 }])
    const host = mountStatic(model)
    const section = host.querySelector('[data-studio-model-param="duration"]')!
    expect(section.querySelector('input')).toBeNull()
    expect(section.querySelector('[role="slider"]')).toBeNull()
    expect(section.querySelector('.studio-schema-duration-fallback')).toBeNull()
    expect(section.querySelector('.studio-params-panel__fixed-count')?.textContent).toContain('默认 5 秒')
    expect(section.textContent).toContain('5 秒')
    expect(section.textContent).toContain('模型默认')
    expect(section.querySelector('[data-studio-param-description="duration"]')?.textContent).toContain('视频时长')
    expect(host.textContent).not.toContain('缺少取值范围')
    expect(host.textContent).not.toContain('请联系管理员')
  })

  it('lists discrete durations as clickable seconds and disables them while automatic duration is active', async () => {
    const model = videoModel()
    const host = mountStatic(model)
    const ticks = [...host.querySelectorAll('.studio-schema-video-duration__ticks button')]
    expect(ticks.map(button => button.textContent)).toEqual(['5s', '8s', '10s'])
    expect(ticks.filter(button => button.getAttribute('aria-pressed') === 'true').map(button => button.textContent)).toEqual(['5s'])
    const roots: Root[] = []
    function Harness() {
      const [values, setValues] = useState<Record<string, unknown>>({})
      const fields = canvasModelParameterFields(model, values)
      return createElement(StudioSchemaVideoFields, { model, fields, values, errors: {}, onChange: (name: string, next: unknown) => setValues(current => ({ ...current, [name]: next })) })
    }
    const container = document.createElement('div')
    document.body.appendChild(container)
    await act(async () => { const root = createRoot(container); root.render(createElement(Harness)); roots.push(root) })
    await act(async () => { (container.querySelector('[data-studio-model-param="duration"] button[data-choice-value="-1"]') as HTMLButtonElement).click() })
    expect(container.querySelector('.studio-video-duration__value')?.textContent).toBe('自动')
    expect([...container.querySelectorAll('.studio-schema-video-duration__ticks button')].every(button => (button as HTMLButtonElement).disabled)).toBe(true)
    for (const root of roots) act(() => root.unmount())
    document.body.innerHTML = ''
  })

  it('keeps unbounded provider numeric fields such as seed in more params instead of the main video template', () => {
    const model = videoModel([{ name: 'seed', label: 'Seed', type: 'integer', description: 'Random seed' }])
    const host = mountStatic(model)
    expect(host.querySelector('.studio-schema-fields > [data-studio-model-param="seed"]')).toBeNull()
    const seed = host.querySelector('.studio-schema-more-params [data-studio-model-param="seed"]')
    expect(seed).not.toBeNull()
    expect(seed?.querySelector('input[type="number"]')).not.toBeNull()
    expect(host.textContent).toContain('随机种子')
    expect(host.textContent).not.toContain('缺少取值范围')
  })
})
describe('StudioSchemaVideoFields nested Kling-style settings', () => {
  const settingsField: ModelParameter = {
    name: 'settings', label: 'Settings', type: 'object',
    properties: [
      { name: 'resolution', label: 'Resolution', type: 'string', choices: ['720p', '1080p'], defaultValue: '720p' },
      { name: 'aspect_ratio', label: 'Aspect ratio', type: 'string', choices: ['16:9', '9:16'], defaultValue: '16:9' },
      { name: 'duration', label: 'Duration', type: 'integer', minimum: 3, maximum: 30, step: 1, defaultValue: 10 },
      { name: 'audio', label: 'Audio', type: 'string', choices: ['native', 'off'], defaultValue: 'off' },
    ],
  }

  it('renders nested settings in the primary area with the same tiles and duration slider', () => {
    const host = mountStatic(videoModel([settingsField]))
    const settings = host.querySelector('[data-studio-model-param="settings"][data-schema-role="object-fields"]')!
    expect(settings).not.toBeNull()
    expect(settings.closest('.studio-schema-more-params')).toBeNull()
    expect(settings.querySelector('textarea')).toBeNull()
    const resolution = settings.querySelector('[data-studio-model-param="resolution"]')!
    expect([...resolution.querySelectorAll('button')].map(button => button.textContent)).toEqual(['720P', '1080P'])
    expect(settings.querySelector('[data-studio-model-param="aspect_ratio"] .aspect-ratio-picker__shape')).not.toBeNull()
    const duration = settings.querySelector('[data-studio-model-param="duration"] [role="slider"]')!
    expect(duration.getAttribute('aria-valuemin')).toBe('3')
    expect(duration.getAttribute('aria-valuemax')).toBe('30')
    expect(duration.getAttribute('aria-valuenow')).toBe('10')
    expect(settings.querySelector('[data-studio-model-param="duration"] .studio-video-duration__value')?.textContent).toBe('10 秒')
    const audio = settings.querySelector('[data-studio-model-param="audio"]')!
    expect([...audio.querySelectorAll('button')].map(button => button.textContent)).toEqual(['原生音频', '关闭'])
  })

  it('writes nested changes into the parent settings object with the displayed defaults', async () => {
    const model = videoModel([settingsField])
    const calls: Array<[string, unknown]> = []
    function Harness() {
      const [values, setValues] = useState<Record<string, unknown>>({})
      const fields = canvasModelParameterFields(model, values)
      return createElement(StudioSchemaVideoFields, { model, fields, values, errors: {}, onChange: (name: string, next: unknown) => { calls.push([name, next]); setValues(current => ({ ...current, [name]: next })) } })
    }
    const host = document.createElement('div'); document.body.appendChild(host)
    let root!: Root
    await act(async () => { root = createRoot(host); root.render(createElement(Harness)); roots.push(root) })
    await act(async () => { (host.querySelector('[data-studio-model-param="resolution"] button[data-choice-value="1080p"]') as HTMLButtonElement).click() })
    expect(calls.at(-1)?.[0]).toBe('settings')
    expect(calls.at(-1)?.[1]).toMatchObject({ resolution: '1080p', aspect_ratio: '16:9', duration: 10, audio: 'off' })
    expect(host.querySelector('[data-studio-model-param="resolution"] button[data-choice-value="1080p"]')?.getAttribute('aria-pressed')).toBe('true')
  })

  it('lets nested image count tiles use their own range even when the model maxOutputCount is 1', () => {
    const model = { ...imageModel([{ name: 'settings', type: 'object', properties: [{ name: 'n', type: 'integer', minimum: 1, maximum: 9, step: 1, defaultValue: 1 }] }]), maxOutputCount: 1, defaultOutputCount: 1 }
    const host = mountStatic(model)
    const count = host.querySelector('[data-studio-model-param="n"]')!
    expect([...count.querySelectorAll('button')].map(button => button.textContent)).toEqual(['1张', '2张', '3张', '4张', '5张', '6张', '7张', '8张', '9张'])
  })
})
describe('StudioSchemaVideoFields fixed media templates', () => {
  it('orders video slots as generation mode → ratio → duration → quality → audio → multi-shot', () => {
    const templateModel = videoModel([
      { name: 'watermark', label: 'Watermark', type: 'boolean', choices: ['true', 'false'], defaultValue: false },
      { name: 'resolution', label: 'Resolution', type: 'string', choices: ['720p', '1080p'], defaultValue: '720p' },
      { name: 'generate_audio_switch', label: 'Generate audio', type: 'boolean', choices: ['true', 'false'], defaultValue: false },
      { name: 'duration', label: 'Duration', type: 'integer', widget: 'duration-slider', minimum: 5, maximum: 10, step: 1, defaultValue: 5 },
      { name: 'ratio', label: 'Ratio', type: 'string', widget: 'aspect-ratio', choices: ['16:9', '9:16'], defaultValue: '16:9' },
      { name: 'output_format', label: 'Output format', type: 'string', choices: ['mp4'], defaultValue: 'mp4' },
      { name: 'generate_multi_clip_switch', label: '多镜头生成', type: 'boolean', choices: ['true', 'false'], defaultValue: false },
    ])
    const host = renderToStaticMarkup(createElement(StudioSchemaVideoFields, {
      model: templateModel,
      fields: canvasModelParameterFields(templateModel),
      values: {},
      errors: {},
      mediaKind: 'video',
      videoModeLabel: '文生视频',
      onChange: () => undefined,
    }))
    const container = document.createElement('div'); container.innerHTML = host
    const nodes = [...container.querySelectorAll('[data-studio-model-param]')]
    const roles = nodes.map(node => node.getAttribute('data-schema-role'))
    expect(roles[0]).toBe('generation-mode')
    expect(nodes[0].textContent).toContain('文生视频')
    expect(roles.indexOf('generation-mode')).toBeLessThan(roles.indexOf('aspect-ratio'))
    expect(roles.indexOf('aspect-ratio')).toBeLessThan(roles.indexOf('duration'))
    expect(roles.indexOf('duration')).toBeLessThan(roles.indexOf('quality'))
    expect(roles.indexOf('quality')).toBeLessThan(roles.indexOf('audio'))
    expect(roles.indexOf('audio')).toBeLessThan(roles.indexOf('multi-shot'))
    expect(nodes.find(node => node.getAttribute('data-schema-role') === 'multi-shot')?.textContent).toContain('多镜头')
    expect(container.querySelector('.studio-schema-fields > [data-schema-role="watermark"]')).toBeNull()
    const more = container.querySelector('.studio-schema-more-params')
    expect(more).not.toBeNull()
    const watermark = more?.querySelector('[data-studio-model-param="watermark"]')
    expect(watermark).not.toBeNull()
    expect(watermark?.querySelector('button[data-choice-value="false"]')?.getAttribute('aria-pressed')).toBe('true')
    expect(watermark?.querySelector('button[data-choice-value="true"]')?.getAttribute('aria-pressed')).toBe('false')
    expect(more?.querySelector('[data-studio-model-param="output_format"]')).not.toBeNull()
  })

  it('hides Hy-Image messages and WAND/Kling protocol arrays from the form instead of showing required JSON', () => {
    const model = imageModel([
      { name: 'messages', label: 'Messages', type: 'array', required: true, widget: 'image', description: 'Multi-turn conversation content' },
      { name: 'size', label: 'Size', type: 'string', description: 'Width x Height, Width and Height [256, 8192]' },
      { name: 'seed', label: 'Seed', type: 'integer', description: 'Random seed [0, 2^63-1]' },
      { name: 'generate_max_pixels', label: 'Target area', type: 'number', defaultValue: 2359296 },
      { name: 'use_search_tool', label: 'Web search', type: 'object' },
      { name: 'output_format', label: 'Output format', type: 'string', choices: ['png', 'jpeg'] },
    ])
    const host = mountStatic(model)
    expect(host.textContent).not.toContain('Messages')
    expect(host.textContent).not.toContain('messages')
    expect(host.textContent).not.toContain('Multi-turn conversation')
    expect(host.querySelector('[data-studio-model-param="messages"]')).toBeNull()
    expect(host.querySelector('textarea[aria-label="Messages"]')).toBeNull()
    expect(host.textContent).not.toContain('请填写 JSON')
    expect(host.querySelector('[data-studio-model-param="size"]')).not.toBeNull()
    expect(host.querySelector('.studio-schema-fields > [data-studio-model-param="output_format"]')).toBeNull()
    expect(host.querySelector('[data-studio-model-param="__reference_input"]')?.textContent).toContain('参考')
    const more = host.querySelector('.studio-schema-more-params')
    expect(more).not.toBeNull()
    expect(host.textContent).toContain('更多参数')
    for (const name of ['seed', 'generate_max_pixels', 'output_format', 'use_search_tool']) {
      expect(more?.querySelector(`[data-studio-model-param="${name}"]`)).not.toBeNull()
    }
    expect(more?.querySelector('[data-studio-model-param="messages"]')).toBeNull()
  })

  it('keeps bounded output compression and seed in more params instead of the main image template', () => {
    const model = imageModel([
      { name: 'aspect_ratio', type: 'string', choices: ['16:9', '1:1'] },
      { name: 'output_format', type: 'string', choices: ['png', 'jpeg', 'webp'] },
      { name: 'output_compression', label: 'Compression', type: 'number', minimum: 0, maximum: 100, step: 1 },
      { name: 'seed', type: 'integer' },
    ])
    const host = mountStatic(model)
    expect(host.querySelector('.studio-schema-fields > [data-studio-model-param="output_compression"]')).toBeNull()
    const more = host.querySelector('.studio-schema-more-params')
    expect(more).not.toBeNull()
    const compression = more?.querySelector('[data-studio-model-param="output_compression"]')
    expect(compression?.getAttribute('data-schema-role')).toBe('compression')
    expect(compression?.querySelector('input')?.getAttribute('type')).toBe('number')
    expect(compression?.querySelector('input')?.getAttribute('min')).toBe('0')
    expect(compression?.querySelector('input')?.getAttribute('max')).toBe('100')
    expect(compression?.querySelector('input')?.getAttribute('step')).toBe('1')
    expect(more?.querySelector('[data-studio-model-param="output_format"]')).not.toBeNull()
    expect(more?.querySelector('[data-studio-model-param="seed"]')).not.toBeNull()
  })

  it('renders audio enum and multi-shot roles from declared schema fields', () => {
    const model = videoModel([
      { name: 'audio_type', label: '音频类型', type: 'string', choices: ['all', 'speech_only', 'sound_effect_only'], defaultValue: 'all' },
      { name: 'generate_multi_clip_switch', label: '多镜头生成', type: 'boolean', choices: ['true', 'false'], defaultValue: false },
    ])
    const host = mountStatic(model)
    const audioType = host.querySelector('[data-studio-model-param="audio_type"]')!
    expect(audioType.getAttribute('data-schema-role')).toBe('audio')
    expect(audioType.textContent).toContain('音频类型')
    expect([...audioType.querySelectorAll('button')].map(button => button.textContent)).toEqual(['全部', '仅人声', '仅音效'])
    const multiShot = host.querySelector('[data-studio-model-param="generate_multi_clip_switch"]')!
    expect(multiShot.getAttribute('data-schema-role')).toBe('multi-shot')
    expect([...multiShot.querySelectorAll('button')].map(button => button.textContent)).toEqual(['多镜头', '单镜头'])

    const booleanModel = videoModel([{ name: 'multi_shot', label: '多镜头', type: 'boolean', defaultValue: true }])
    const booleanHost = mountStatic(booleanModel)
    const booleanMultiShot = booleanHost.querySelector('[data-studio-model-param="multi_shot"]')!
    expect([...booleanMultiShot.querySelectorAll('button')].map(button => button.textContent)).toEqual(['多镜头', '单镜头'])
  })
})

describe('Generic image template presentation', () => {
  const previewFields: ModelParameter[] = [
    { name: 'messages', label: 'Messages', type: 'array', required: true, widget: 'image' },
    { name: 'size', label: 'Size', type: 'string', description: '宽 x 高（如 1024x1536）；宽高 [256, 8192]，面积 ≤ 16777216；留空时由模型按提示词与面积档位自动决定尺寸。' },
    { name: 'generate_max_pixels', label: 'Generate max pixels', type: 'number', choices: [1048576, 2359296, 4194304], defaultValue: 2359296, widget: 'quality-tiles', description: '未填写尺寸时生效' },
    { name: 'resize_max_pixels', label: 'Resize max pixels', type: 'number', defaultValue: 1048576, description: '参考图面积上限' },
    { name: 'seed', label: 'Seed', type: 'number', minimum: 0, maximum: 9007199254740991, step: 1 },
    { name: 'session', label: 'Session', type: 'string' },
    { name: 'footnote', label: 'Footnote', type: 'string' },
    { name: 'use_search_tool', label: 'Use search tool', type: 'object', properties: [{ name: 'value', label: '启用', type: 'boolean', defaultValue: false, choices: ['true', 'false'] }] },
  ]

  function previewModel(rules: ModelParameterRule[] = []): UserModelListItem {
    return { ...imageModel(previewFields), maxOutputCount: 1, defaultOutputCount: 1, parameterRules: rules }
  }

  const sizeRule: ModelParameterRule[] = [{
    match: 'all',
    conditions: [{ field: 'size', operator: 'present' }],
    actions: [{ field: 'generate_max_pixels', operator: 'forbidden' }],
  }]

  it('keeps generic size controls in main and moves other schema fields to more params', () => {
    const host = mountStatic(previewModel(sizeRule))
    expect(host.querySelector('[data-studio-model-param="size"]')?.getAttribute('data-schema-role')).toBe('custom-size')
    expect(host.querySelector('[data-studio-model-param="messages"]')).toBeNull()
    const more = host.querySelector('.studio-schema-more-params')
    expect(more).not.toBeNull()
    for (const name of ['generate_max_pixels', 'resize_max_pixels', 'seed', 'session', 'footnote', 'use_search_tool']) {
      expect(host.querySelector(`.studio-schema-fields > [data-studio-model-param="${name}"]`)).toBeNull()
      expect(more?.querySelector(`[data-studio-model-param="${name}"]`)).not.toBeNull()
    }
    expect(host.textContent).toContain('参考图面积上限')
    expect(host.textContent).toContain('Session')
    expect(host.textContent).toContain('Footnote')
    expect(host.textContent).toContain('Use search tool')
  })

  it('hides rule-forbidden fields without residual values while keeping saved fields in more params', () => {
    const host = mountStatic(previewModel(sizeRule), { size: '1024x1024', footnote: '保留但不展示' })
    expect(host.querySelector('[data-studio-model-param="size"] input')?.getAttribute('value')).toBe('1024x1024')
    expect(host.querySelector('[data-studio-model-param="generate_max_pixels"]')).toBeNull()
    const more = host.querySelector('.studio-schema-more-params')
    expect(more).not.toBeNull()
    expect(more?.querySelector('[data-studio-model-param="footnote"] input')?.getAttribute('value')).toBe('保留但不展示')
  })

  it('keeps visible choice groups in more params, hides hidden widgets, and exposes required children in main', () => {
    const technical: ModelParameter[] = [
      { name: 'generation_mode', label: 'Generation mode', type: 'string', choices: ['single_realistic', 'single_non_realistic', 'single_local_edit'], widget: 'choice-tiles' },
      { name: 'allow_auto_multi', label: 'Allow auto multi', type: 'boolean', defaultValue: false, choices: ['true', 'false'] },
      { name: 'implicit_label', label: 'Implicit label', type: 'object', widget: 'hidden', properties: [{ name: 'producer_id', type: 'string', required: true }, { name: 'produce_id', type: 'string', required: true }] },
      { name: 'moderation', label: 'Moderation', type: 'object', widget: 'hidden', properties: [{ name: 'value', type: 'boolean', required: true, defaultValue: true, choices: ['true', 'false'] }] },
      { name: 'skip_llm', label: 'Skip LLM', type: 'object', widget: 'hidden', properties: [{ name: 'value', type: 'boolean', required: true, defaultValue: false, choices: ['true', 'false'] }] },
    ]
    const host = mountStatic(imageModel(technical), {}, { showValidation: true })
    const more = host.querySelector('.studio-schema-more-params')
    expect(more).not.toBeNull()
    expect(host.querySelector('.studio-schema-fields > [data-studio-model-param="generation_mode"]')).toBeNull()
    expect(more?.querySelector('[data-studio-model-param="generation_mode"]')).not.toBeNull()
    expect(more?.querySelector('[data-studio-model-param="allow_auto_multi"]')).not.toBeNull()
    for (const name of ['moderation', 'skip_llm']) {
      expect(host.querySelector(`[data-studio-model-param="${name}"]`)).toBeNull()
      expect(more?.querySelector(`[data-studio-model-param="${name}"]`)).toBeNull()
    }
    const implicit = host.querySelector('[data-studio-model-param="implicit_label"]')
    expect(implicit?.textContent).toContain('自定义 AIGC 标识')
    expect(implicit?.closest('.studio-schema-more-params')).toBeNull()
    expect(implicit?.querySelector('[data-studio-model-param="producer_id"] input')).not.toBeNull()
    expect(implicit?.querySelector('[data-studio-model-param="produce_id"] input')).not.toBeNull()
    expect(host.querySelectorAll('[data-studio-model-param="implicit_label"]')).toHaveLength(1)
  })

  it('expands and restores a multiline negative prompt without changing its wire value', async () => {
    const model = imageModel([{ name: 'negative_prompt', label: 'Negative prompt', type: 'string' }])
    let latest: Record<string, unknown> = { negative_prompt: '第一行\n第二行' }
    function Harness() {
      const [values, setValues] = useState<Record<string, unknown>>({ negative_prompt: '第一行\n第二行' })
      latest = values
      return createElement(StudioSchemaVideoFields, {
        model, mediaKind: 'image', fields: canvasModelParameterFields(model, values), values, errors: {},
        onChange: (name: string, next: unknown) => setValues(current => ({ ...current, [name]: next })),
      })
    }
    const host = document.createElement('div')
    document.body.appendChild(host)
    await act(async () => { const root = createRoot(host); root.render(createElement(Harness)); roots.push(root) })
    const group = host.querySelector('[data-studio-model-param="negative_prompt"]')!
    let textarea = group.querySelector('textarea')!
    let toggle = group.querySelector('button')!
    expect(textarea.rows).toBe(3)
    expect(textarea.value).toBe('第一行\n第二行')
    expect(toggle.textContent).toBe('拉高输入框')
    expect(toggle.getAttribute('aria-expanded')).toBe('false')
    await act(async () => { toggle.click() })
    textarea = group.querySelector('textarea')!
    toggle = group.querySelector('button')!
    expect(textarea.rows).toBe(8)
    expect(toggle.textContent).toBe('收起')
    expect(toggle.getAttribute('aria-expanded')).toBe('true')
    await act(async () => {
      const setter = Object.getOwnPropertyDescriptor(window.HTMLTextAreaElement.prototype, 'value')!.set!
      setter.call(textarea, '不要文字\n不要水印')
      textarea.dispatchEvent(new Event('input', { bubbles: true }))
    })
    expect(latest.negative_prompt).toBe('不要文字\n不要水印')
    await act(async () => { group.querySelector('button')!.click() })
    textarea = group.querySelector('textarea')!
    expect(textarea.rows).toBe(3)
    expect(textarea.value).toBe('不要文字\n不要水印')
    expect(group.querySelector('button')?.textContent).toBe('拉高输入框')
  })
})

describe('required-no-default fields outside the media template', () => {
  it('keeps all Kling long-image settings fields including scene selector, page length and resolution', () => {
    const model = imageModel([
      { name: 'settings', label: '输出设置', type: 'object', required: true, properties: [
        { name: 'skill', label: '长图场景', type: 'string', required: true, choices: ['ecommerce', 'webpage'] },
        { name: 'length', label: '页面长度', type: 'string', choices: ['short', 'medium', 'long'], defaultValue: 'medium' },
        { name: 'resolution', label: '清晰度', type: 'string', choices: ['1k', '2k'], defaultValue: '1k' },
      ] },
    ])
    const host = mountStatic(model)
    const skill = host.querySelector('[data-studio-model-param="skill"]')
    expect(skill).not.toBeNull()
    expect(skill!.textContent).toContain('长图场景 *')
    expect([...skill!.querySelectorAll('button')].map(button => button.getAttribute('data-choice-value'))).toEqual(['ecommerce', 'webpage'])
    const length = host.querySelector('[data-studio-model-param="length"]')
    expect(length).not.toBeNull()
    expect([...length!.querySelectorAll('button')].map(button => button.getAttribute('data-choice-value'))).toEqual(['short', 'medium', 'long'])
    expect(host.querySelector('[data-studio-model-param="resolution"]')).not.toBeNull()
    expect(canvasModelParameterErrors(model, {})).toEqual({ 'settings.skill': '请选择长图场景' })
  })

  it('keeps all declared Kling motion settings fields including required character orientation', () => {
    const model = videoModel([
      { name: 'settings', label: '输出设置', type: 'object', required: true, properties: [
        { name: 'character_orientation', label: '人物朝向', type: 'string', required: true, choices: ['image', 'video'] },
        { name: 'audio', label: '音频', type: 'string', defaultValue: 'original', choices: ['original', 'off'] },
        { name: 'resolution', label: '清晰度', type: 'string', defaultValue: '720p', choices: ['720p', '1080p'] },
        { name: 'unknown_optional', label: '额外可选字段', type: 'string' },
      ] },
    ])
    const host = mountStatic(model)
    const orientation = host.querySelector('[data-studio-model-param="character_orientation"]')
    expect(orientation).not.toBeNull()
    expect(orientation!.textContent).toContain('人物朝向 *')
    expect([...orientation!.querySelectorAll('button')].map(button => button.getAttribute('data-choice-value'))).toEqual(['image', 'video'])
    expect(host.querySelector('[data-studio-model-param="audio"]')).not.toBeNull()
    expect(host.querySelector('[data-studio-model-param="resolution"]')).not.toBeNull()
    expect(host.querySelector('[data-studio-model-param="unknown_optional"]')).not.toBeNull()
    expect(canvasModelParameterErrors(model, {})).toEqual({ 'settings.character_orientation': '请选择人物朝向' })
  })
})

const happyWanSchema: ModelParameter[] = [
  { name: 'prompt', label: '提示词', type: 'string', required: true, widget: 'textarea' },
  { name: 'duration', label: '时长', type: 'integer', minimum: 1, maximum: 45, step: 1, defaultValue: 5, widget: 'duration-slider' },
  { name: 'resolution', label: '分辨率', type: 'string', choices: ['480p', '720p', '1080p'], defaultValue: '480p', widget: 'choice-tiles' },
  { name: 'ratio', label: '画面比例', type: 'string', choices: ['16:9', '9:16', '1:1', '4:3'], defaultValue: '16:9', widget: 'aspect-ratio' },
  { name: 'first_frame', label: '首帧图片地址', type: 'string', widget: 'image' },
  { name: 'last_frame', label: '尾帧图片地址', type: 'string', widget: 'image' },
  { name: 'generate_audio', label: '生成音频', type: 'boolean', choices: [true, false], defaultValue: true, widget: 'audio-toggle' },
  { name: 'watermark', label: '水印', type: 'boolean', choices: [true, false], defaultValue: false, widget: 'choice-tiles' },
]

const wanSchema: ModelParameter[] = happyWanSchema.map(field => {
  if (field.name === 'duration') return { ...field, minimum: 2, maximum: 30 }
  if (field.name === 'ratio') return { ...field, choices: ['16:9', '4:3', '1:1', '3:4', '9:16', 'adaptive'] }
  return field
})

function customModel(modelCode: string, parameterSchema: ModelParameter[]): UserModelListItem {
  return {
    ...videoModel(parameterSchema),
    modelCode,
    modelName: modelCode,
    capabilityCode: 'video_generation',
    generateMode: 'text_to_video',
  }
}

describe('StudioSchemaVideoFields generic others fallback and custom models', () => {
  it('renders HappyWan and HappyWan Prime main controls, four ratios, and 1-45 duration range', () => {
    for (const code of ['custom-model-happywan', 'custom-model-happywan-prime']) {
      const model = customModel(code, happyWanSchema)
      const host = mountStatic(model, {}, { videoModeLabel: '文生视频' })
      const mainRoles = [...host.querySelectorAll('.studio-schema-fields > [data-schema-role]')]
        .map(node => node.getAttribute('data-schema-role'))
      expect(mainRoles).toEqual(['generation-mode', 'aspect-ratio', 'duration', 'quality', 'audio'])
      expect(host.querySelector('[data-schema-role="generation-mode"]')?.textContent).toContain('文生视频')

      const ratios = [...host.querySelectorAll('[data-studio-model-param="ratio"] button')]
      expect(ratios.map(button => button.getAttribute('data-choice-value'))).toEqual(['16:9', '9:16', '1:1', '4:3'])
      expect(ratios.filter(button => button.getAttribute('aria-pressed') === 'true').map(button => button.getAttribute('data-choice-value'))).toEqual(['16:9'])

      const resolution = host.querySelector('[data-studio-model-param="resolution"]')!
      expect(resolution.getAttribute('data-schema-role')).toBe('quality')
      expect([...resolution.querySelectorAll('button')].map(button => button.textContent)).toEqual(['480P', '720P', '1080P'])
      expect(resolution.querySelector('button[aria-pressed="true"]')?.getAttribute('data-choice-value')).toBe('480p')

      const duration = host.querySelector('[data-studio-model-param="duration"]')!
      const handle = duration.querySelector('[role="slider"]')!
      expect(handle.getAttribute('aria-valuemin')).toBe('1')
      expect(handle.getAttribute('aria-valuemax')).toBe('45')
      expect(handle.getAttribute('aria-valuenow')).toBe('5')
      expect(duration.textContent).toContain('5 秒')

      const audio = host.querySelector('[data-studio-model-param="generate_audio"]')!
      expect(audio.getAttribute('data-schema-role')).toBe('audio')
      expect(audio.querySelector('button[aria-pressed="true"]')?.getAttribute('data-choice-value')).toBe('true')
      expect([...audio.querySelectorAll('button')].map(button => button.textContent)).toEqual(['无声视频', '生成音频'])

      const more = host.querySelector('.studio-schema-more-params')!
      expect(more).not.toBeNull()
      expect([...more.querySelectorAll('[data-studio-model-param]')].map(node => node.getAttribute('data-studio-model-param'))).toEqual(['watermark'])
      const watermark = more.querySelector('[data-studio-model-param="watermark"]')!
      expect(watermark.querySelector('button[data-choice-value="false"]')?.getAttribute('aria-pressed')).toBe('true')
      expect(watermark.querySelector('button[data-choice-value="true"]')?.getAttribute('aria-pressed')).toBe('false')
      expect([...watermark.querySelectorAll('button')].map(button => button.getAttribute('data-choice-value'))).toEqual(['true', 'false'])

      for (const name of ['ratio', 'duration', 'resolution', 'generate_audio']) {
        expect(host.querySelectorAll(`[data-studio-model-param="${name}"]`)).toHaveLength(1)
        expect(more.querySelector(`[data-studio-model-param="${name}"]`)).toBeNull()
      }
      for (const name of ['prompt', 'first_frame', 'last_frame']) {
        expect(host.querySelector(`[data-studio-model-param="${name}"]`)).toBeNull()
      }
    }
  })

  it('renders Wan and Wan Prime main controls, six ratios including adaptive, and 2-30 duration range', () => {
    for (const code of ['custom-model-wan-v3.0', 'custom-model-wan-v3.0-prime']) {
      const model = customModel(code, wanSchema)
      const host = mountStatic(model, {}, { videoModeLabel: '文生视频' })
      const mainRoles = [...host.querySelectorAll('.studio-schema-fields > [data-schema-role]')]
        .map(node => node.getAttribute('data-schema-role'))
      expect(mainRoles).toEqual(['generation-mode', 'aspect-ratio', 'duration', 'quality', 'audio'])

      const ratios = [...host.querySelectorAll('[data-studio-model-param="ratio"] button')]
      expect(ratios.map(button => button.getAttribute('data-choice-value'))).toEqual(['16:9', '4:3', '1:1', '3:4', '9:16', 'adaptive'])
      expect(ratios.find(button => button.getAttribute('data-choice-value') === 'adaptive')?.textContent).toContain('自适应')
      expect(ratios.find(button => button.getAttribute('aria-pressed') === 'true')?.getAttribute('data-choice-value')).toBe('16:9')

      const resolution = host.querySelector('[data-studio-model-param="resolution"]')!
      expect([...resolution.querySelectorAll('button')].map(button => button.textContent)).toEqual(['480P', '720P', '1080P'])
      expect(resolution.querySelector('button[aria-pressed="true"]')?.getAttribute('data-choice-value')).toBe('480p')

      const duration = host.querySelector('[data-studio-model-param="duration"]')!
      const handle = duration.querySelector('[role="slider"]')!
      expect(handle.getAttribute('aria-valuemin')).toBe('2')
      expect(handle.getAttribute('aria-valuemax')).toBe('30')
      expect(handle.getAttribute('aria-valuenow')).toBe('5')

      const audio = host.querySelector('[data-studio-model-param="generate_audio"]')!
      expect(audio.querySelector('button[aria-pressed="true"]')?.getAttribute('data-choice-value')).toBe('true')

      const more = host.querySelector('.studio-schema-more-params')!
      expect([...more.querySelectorAll('[data-studio-model-param]')].map(node => node.getAttribute('data-studio-model-param'))).toEqual(['watermark'])
      const watermark = more.querySelector('[data-studio-model-param="watermark"]')!
      expect(watermark.querySelector('button[data-choice-value="false"]')?.getAttribute('aria-pressed')).toBe('true')
      expect(watermark.querySelector('button[data-choice-value="true"]')?.getAttribute('aria-pressed')).toBe('false')
      for (const name of ['ratio', 'duration', 'resolution', 'generate_audio']) {
        expect(host.querySelectorAll(`[data-studio-model-param="${name}"]`)).toHaveLength(1)
        expect(more.querySelector(`[data-studio-model-param="${name}"]`)).toBeNull()
      }
    }
  })

  it('shows watermark in more params, collapses it, and writes true/false only after user interaction', async () => {
    const model = customModel('custom-model-happywan', happyWanSchema)
    const calls: Array<[string, unknown]> = []
    let latest: Record<string, unknown> = {}
    function Harness() {
      const [values, setValues] = useState<Record<string, unknown>>({})
      latest = values
      return createElement(StudioSchemaVideoFields, {
        model, mediaKind: 'video', fields: canvasModelParameterFields(model, values), values, errors: {},
        onChange: (name: string, next: unknown) => {
          calls.push([name, next])
          setValues(current => ({ ...current, [name]: next }))
        },
      })
    }
    const host = document.createElement('div')
    document.body.appendChild(host)
    await act(async () => { const root = createRoot(host); root.render(createElement(Harness)); roots.push(root) })
    expect(calls).toEqual([])
    expect(latest).toEqual({})
    const more = host.querySelector('.studio-schema-more-params')!
    expect(more).not.toBeNull()
    const toggle = more.querySelector('.studio-schema-more-params__toggle') as HTMLButtonElement
    expect(toggle.textContent).toContain('更多参数')
    expect(toggle.getAttribute('aria-expanded')).toBe('true')
    const watermark = () => host.querySelector('.studio-schema-more-params [data-studio-model-param="watermark"]')!
    expect(watermark().querySelector('button[data-choice-value="false"]')?.getAttribute('aria-pressed')).toBe('true')
    expect(watermark().querySelector('button[data-choice-value="true"]')?.getAttribute('aria-pressed')).toBe('false')

    await act(async () => { toggle.click() })
    expect(host.querySelector('.studio-schema-more-params__toggle')?.getAttribute('aria-expanded')).toBe('false')
    expect(host.querySelector('.studio-schema-more-params__content')).toBeNull()
    expect(host.querySelector('[data-studio-model-param="watermark"]')).toBeNull()
    await act(async () => { (host.querySelector('.studio-schema-more-params__toggle') as HTMLButtonElement).click() })
    expect(host.querySelector('.studio-schema-more-params__toggle')?.getAttribute('aria-expanded')).toBe('true')
    expect(watermark()).not.toBeNull()

    await act(async () => { (watermark().querySelector('button[data-choice-value="true"]') as HTMLButtonElement).click() })
    expect(calls.at(-1)).toEqual(['watermark', true])
    expect(watermark().querySelector('button[data-choice-value="true"]')?.getAttribute('aria-pressed')).toBe('true')
    expect(watermark().querySelector('button[data-choice-value="false"]')?.getAttribute('aria-pressed')).toBe('false')
    await act(async () => { (watermark().querySelector('button[data-choice-value="false"]') as HTMLButtonElement).click() })
    expect(calls.at(-1)).toEqual(['watermark', false])
    expect(watermark().querySelector('button[data-choice-value="false"]')?.getAttribute('aria-pressed')).toBe('true')
    expect(calls).toEqual([['watermark', true], ['watermark', false]])
  })

  it('does not duplicate nested settings children or primary fields in more params', () => {
    const settingsField: ModelParameter = {
      name: 'settings', label: '输出设置', type: 'object',
      properties: [
        { name: 'resolution', label: 'Resolution', type: 'string', choices: ['720p', '1080p'], defaultValue: '720p' },
        { name: 'aspect_ratio', label: 'Aspect ratio', type: 'string', choices: ['16:9', '9:16'], defaultValue: '16:9' },
        { name: 'duration', label: 'Duration', type: 'integer', minimum: 3, maximum: 30, step: 1, defaultValue: 10 },
        { name: 'audio', label: 'Audio', type: 'string', choices: ['native', 'off'], defaultValue: 'off' },
      ],
    }
    const model = videoModel([
      settingsField,
      { name: 'watermark', label: '水印', type: 'boolean', choices: [true, false], defaultValue: false },
    ])
    const host = mountStatic(model, {}, { videoModeLabel: '文生视频' })
    const more = host.querySelector('.studio-schema-more-params')!
    expect(more).not.toBeNull()
    expect([...more.querySelectorAll('[data-studio-model-param]')].map(node => node.getAttribute('data-studio-model-param'))).toEqual(['watermark'])
    const settings = host.querySelector('[data-studio-model-param="settings"]')!
    expect(settings.closest('.studio-schema-more-params')).toBeNull()
    expect(host.querySelectorAll('[data-studio-model-param="settings"]')).toHaveLength(1)
    for (const name of ['resolution', 'aspect_ratio', 'duration', 'audio']) {
      expect(host.querySelectorAll(`[data-studio-model-param="${name}"]`)).toHaveLength(1)
      expect(settings.querySelectorAll(`[data-studio-model-param="${name}"]`)).toHaveLength(1)
      expect(more.querySelector(`[data-studio-model-param="${name}"]`)).toBeNull()
    }
  })

  it('keeps required-no-default fields editable in more params', async () => {
    const model = videoModel([
      { name: 'ratio', label: 'Ratio', type: 'string', widget: 'aspect-ratio', choices: ['16:9', '9:16'], defaultValue: '16:9' },
      { name: 'required_scene', label: '长图场景', type: 'string', required: true, choices: ['ecommerce', 'webpage'] },
    ])
    const calls: Array<[string, unknown]> = []
    let latest: Record<string, unknown> = {}
    function Harness() {
      const [values, setValues] = useState<Record<string, unknown>>({})
      latest = values
      return createElement(StudioSchemaVideoFields, {
        model, mediaKind: 'video', fields: canvasModelParameterFields(model, values), values, errors: {},
        onChange: (name: string, next: unknown) => {
          calls.push([name, next])
          setValues(current => ({ ...current, [name]: next }))
        },
      })
    }
    const host = document.createElement('div')
    document.body.appendChild(host)
    await act(async () => { const root = createRoot(host); root.render(createElement(Harness)); roots.push(root) })
    const more = host.querySelector('.studio-schema-more-params')!
    expect(more).not.toBeNull()
    const scene = more.querySelector('[data-studio-model-param="required_scene"]')!
    expect(scene).not.toBeNull()
    expect(scene.textContent).toContain('长图场景 *')
    expect(host.querySelector('.studio-schema-fields > [data-studio-model-param="required_scene"]')).toBeNull()
    expect([...scene.querySelectorAll('button')].map(button => button.getAttribute('data-choice-value'))).toEqual(['ecommerce', 'webpage'])
    await act(async () => { (scene.querySelector('button[data-choice-value="webpage"]') as HTMLButtonElement).click() })
    expect(calls.at(-1)).toEqual(['required_scene', 'webpage'])
    expect(latest).toEqual({ required_scene: 'webpage' })
    expect(scene.querySelector('button[data-choice-value="webpage"]')?.getAttribute('aria-pressed')).toBe('true')
  })

  it('keeps hidden, forbidden, prompt, canvas-input, protocol, and transport fields out of the panel', () => {
    const model = videoModel([
      { name: 'prompt', label: '提示词', type: 'string', required: true },
      { name: 'first_frame', label: '首帧', type: 'string', widget: 'image' },
      { name: 'last_frame', label: '尾帧', type: 'string', widget: 'image' },
      { name: 'messages', label: 'Messages', type: 'array', widget: 'image' },
      { name: 'images', label: 'Images', type: 'array', widget: 'image' },
      { name: 'stream', label: 'Stream', type: 'boolean' },
      { name: 'hidden_secret', label: '隐藏参数', type: 'string', widget: 'hidden' },
      { name: 'forbidden_field', label: '禁用参数', type: 'string' },
      { name: 'ratio', label: 'Ratio', type: 'string', widget: 'aspect-ratio', choices: ['16:9', '9:16'], defaultValue: '16:9' },
      { name: 'watermark', label: '水印', type: 'boolean', choices: [true, false], defaultValue: false },
    ])
    model.parameterRules = [{
      match: 'all',
      conditions: [{ field: 'ratio', operator: 'eq', value: '16:9' }],
      actions: [{ field: 'forbidden_field', operator: 'forbidden' }],
    }]
    const host = mountStatic(model)
    for (const name of ['prompt', 'first_frame', 'last_frame', 'messages', 'images', 'stream', 'hidden_secret', 'forbidden_field']) {
      expect(host.querySelector(`[data-studio-model-param="${name}"]`)).toBeNull()
    }
    expect(host.textContent).not.toContain('隐藏参数')
    expect(host.textContent).not.toContain('禁用参数')
    const more = host.querySelector('.studio-schema-more-params')!
    expect(more).not.toBeNull()
    expect([...more.querySelectorAll('[data-studio-model-param]')].map(node => node.getAttribute('data-studio-model-param'))).toEqual(['watermark'])

    const stale = mountStatic(model, { forbidden_field: 'stale' })
    const forbidden = stale.querySelector('.studio-schema-more-params [data-studio-model-param="forbidden_field"]')
    expect(forbidden).not.toBeNull()
    expect(forbidden?.querySelector('input')?.hasAttribute('disabled')).toBe(true)
    expect(forbidden?.querySelector('[role="alert"]')?.textContent).toContain('当前参数组合不支持此项')
  })
})

describe('StudioSchemaVideoFields visible parameter guidance', () => {
  it('renders persistent Chinese fallback explanations for special parameters without duplicating inline hints', () => {
    const model = videoModel([
      { name: 'generation_mode', label: 'Generation mode', type: 'string', choices: ['single_realistic', 'multi'], widget: 'choice-tiles' },
      { name: 'aspect_ratio', label: 'Aspect ratio', type: 'string', widget: 'aspect-ratio', choices: ['16:9', '9:16'], defaultValue: '16:9' },
      { name: 'duration', label: 'Duration', type: 'integer', widget: 'duration-slider', choices: [5], defaultValue: 5 },
      { name: 'resolution', label: 'Resolution', type: 'string', widget: 'choice-tiles', choices: ['720p', '1080p'], defaultValue: '720p' },
      { name: 'generate_audio', label: 'Generate audio', type: 'boolean', widget: 'audio-toggle', defaultValue: false, choices: ['true', 'false'] },
      { name: 'revise', label: 'Revise', type: 'boolean', choices: ['true', 'false'] },
      { name: 'moderation', label: 'Moderation', type: 'boolean', choices: ['true', 'false'] },
      { name: 'seed', label: 'Seed', type: 'integer' },
      { name: 'footnote', label: 'Footnote', type: 'string' },
    ])
    const host = mountStatic(model)
    const expectations: Record<string, string> = {
      generation_mode: '生成模式',
      aspect_ratio: '画面比例',
      duration: '视频时长',
      resolution: '清晰度',
      generate_audio: '音频开关',
      revise: '智能改写',
      moderation: '内容审核',
      seed: '随机种子',
      footnote: '水印文字',
    }
    for (const [name, expected] of Object.entries(expectations)) {
      const group = host.querySelector(`[data-studio-model-param="${name}"]`)
      expect(group, name).not.toBeNull()
      const hints = [...group!.querySelectorAll('.studio-schema-param__description, .studio-schema-param__hint')]
      expect(hints.length, name).toBe(1)
      expect(hints[0].textContent, name).toContain(expected)
    }
    expect(host.querySelector('[data-studio-model-param="seed"]')!.textContent).toContain('2147483647')
    expect(host.querySelector('[data-studio-model-param="footnote"]')!.textContent).toContain('16 个 Unicode 字符')
    expect(host.querySelector('[data-studio-model-param="seed"]')!.querySelector('input[type="number"]')).not.toBeNull()
    expect(host.querySelector('[data-studio-model-param="footnote"]')!.querySelector('input[type="text"]')).not.toBeNull()
  })

  it('keeps Chinese schema descriptions authoritative over the local fallback dictionary', () => {
    const model = videoModel([
      { name: 'duration', label: 'Duration', type: 'integer', widget: 'duration-slider', choices: [5], defaultValue: 5, description: '固定为 5 秒的视频时长。' },
      { name: 'seed', label: 'Seed', type: 'integer', description: '随机种子中文原文。' },
      { name: 'footnote', label: 'Footnote', type: 'string', description: '水印中文原文。' },
    ])
    const host = mountStatic(model)
    expect(host.querySelector('[data-studio-model-param="duration"] [data-studio-param-description="duration"]')?.textContent).toContain('固定为 5 秒的视频时长。')
    expect(host.querySelector('[data-studio-model-param="seed"]')?.textContent).toContain('随机种子中文原文。')
    expect(host.querySelector('[data-studio-model-param="footnote"]')?.textContent).toContain('水印中文原文。')
    expect(host.querySelector('[data-studio-model-param="footnote"]')?.textContent).toContain('16 个 Unicode 字符')
  })

  it('restores Kling-Image-v4 result_type and series_amount controls and writes them into settings', async () => {
    const model = imageModel([
      { name: 'contents', label: '参考素材', type: 'array', required: true, widget: 'image' },
      { name: 'settings', label: '输出设置', type: 'object', description: '输出设置（默认：single / 2k / auto）', properties: [
        { name: 'result_type', label: '生成类型', type: 'string', choices: ['single', 'series'], defaultValue: 'single' },
        { name: 'n', label: '张数', type: 'integer', minimum: 1, maximum: 9, step: 1, defaultValue: 1 },
        { name: 'series_amount', label: '组图张数', type: 'string', choices: ['2', '3', '4', 'auto'], defaultValue: '4' },
        { name: 'resolution', label: '清晰度', type: 'string', choices: ['2k', '4k'], defaultValue: '2k' },
        { name: 'aspect_ratio', label: '比例', type: 'string', choices: ['1:1', 'auto'], defaultValue: 'auto' },
      ] },
      { name: 'options', label: '高级选项', type: 'object', widget: 'hidden' },
    ])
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
    const settings = host.querySelector('[data-studio-model-param="settings"][data-schema-role="object-fields"]')
    expect(settings).not.toBeNull()
    expect(settings!.closest('.studio-schema-more-params')).toBeNull()
    expect(settings!.querySelector('[data-studio-param-description="settings"]')?.textContent).toContain('输出设置')
    const resultType = settings!.querySelector('[data-studio-model-param="result_type"]')!
    expect([...resultType.querySelectorAll('button')].map(button => button.getAttribute('data-choice-value'))).toEqual(['single', 'series'])
    expect(resultType.querySelector('[data-studio-param-description="result_type"]')?.textContent).toContain('生成类型')
    const seriesAmount = settings!.querySelector('[data-studio-model-param="series_amount"]')!
    expect([...seriesAmount.querySelectorAll('button')].map(button => button.getAttribute('data-choice-value'))).toEqual(['2', '3', '4', 'auto'])
    expect(seriesAmount.querySelector('[data-studio-param-description="series_amount"]')?.textContent).toContain('组图张数')
    expect(host.querySelector('[data-studio-model-param="options"]')).toBeNull()
    await act(async () => { (resultType.querySelector('button[data-choice-value="series"]') as HTMLButtonElement).click() })
    expect(calls.at(-1)?.[0]).toBe('settings')
    expect(calls.at(-1)?.[1]).toMatchObject({ result_type: 'series', series_amount: '4', resolution: '2k', aspect_ratio: 'auto', n: 1 })
    await act(async () => { (seriesAmount.querySelector('button[data-choice-value="auto"]') as HTMLButtonElement).click() })
    expect(latest).toMatchObject({ settings: { result_type: 'series', series_amount: 'auto' } })
  })

  it('shows Kling-Video-v4 nested dynamic_range as a visible settable control', () => {
    const model = videoModel([{ name: 'settings', label: '输出设置', type: 'object', properties: [
      { name: 'resolution', label: '清晰度', type: 'string', choices: ['720p', '1080p'], defaultValue: '1080p' },
      { name: 'aspect_ratio', label: '比例', type: 'string', choices: ['16:9', '9:16'], defaultValue: '16:9' },
      { name: 'duration', label: '视频时长', type: 'integer', minimum: 3, maximum: 30, step: 1, defaultValue: 10 },
      { name: 'dynamic_range', label: '动态范围', type: 'string', choices: ['sdr', 'hdr'], defaultValue: 'sdr' },
    ] }])
    const host = mountStatic(model, {}, { videoModeLabel: '文生视频' })
    const dynamicRange = host.querySelector('[data-studio-model-param="dynamic_range"]')
    expect(dynamicRange).not.toBeNull()
    expect([...dynamicRange!.querySelectorAll('button')].map(button => button.getAttribute('data-choice-value'))).toEqual(['sdr', 'hdr'])
    expect(dynamicRange!.querySelector('button[aria-pressed="true"]')?.getAttribute('data-choice-value')).toBe('sdr')
    expect(dynamicRange!.querySelector('[data-studio-param-description="dynamic_range"]')?.textContent).toContain('动态范围')
  })
})
