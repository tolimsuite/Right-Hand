// @vitest-environment jsdom
import { act, createElement, useState } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { renderToStaticMarkup } from 'react-dom/server'
import { afterEach, describe, expect, it } from 'vitest'
import type { UserModelListItem } from '@/types/business-api'
import type { ModelParameter } from '@/types/modelParameters'
import { canvasModelParameterFields } from '~/utils/studio/modelParameterSchema'
import { canvasSchemaSummaryLabel } from '~/utils/studio/canvasParameterSummary'
import { StudioSchemaParamsFields } from './StudioSchemaVideoField'

(globalThis as typeof globalThis & { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true

const hidreamSchema: ModelParameter[] = [
  { name: 'prompt', label: '提示词', type: 'string', required: true },
  {
    name: 'size',
    label: '尺寸',
    type: 'string',
    defaultValue: 'auto',
    description: '生成尺寸（7 档预设，原生 2K；默认 auto，由模型自适应决定输出尺寸）',
    choices: ['2048x2048', '2304x1728', '1728x2304', '2560x1440', '1440x2560', '2496x1664', '1664x2496', 'auto'],
  },
]

const model = {
  id: 19,
  modelCode: 'hidream-image-o1-1.5',
  modelName: 'HiDream-O1-Image-1.5',
  modelType: 'image',
  capabilityCode: 'wand_hidream_image_images_generations',
  generateMode: 'text_to_image',
  parameterSchema: hidreamSchema,
  parameterRules: [],
  maxOutputCount: 1,
  defaultOutputCount: 1,
} as UserModelListItem

const roots: Root[] = []
afterEach(() => {
  for (const root of roots.splice(0)) act(() => root.unmount())
  document.body.innerHTML = ''
})

describe('HiDream image parameter controls', () => {
  it('renders every declared size option and not only the automatic choice', () => {
    const fields = canvasModelParameterFields(model, {})
    const host = document.createElement('div')
    host.innerHTML = renderToStaticMarkup(createElement(StudioSchemaParamsFields, {
      model, fields, values: {}, errors: {}, mediaKind: 'image', onChange: () => undefined,
    }))
    const buttons = [...host.querySelectorAll('[data-studio-model-param="size"] button[data-choice-value]')]
    expect(buttons.map(button => button.getAttribute('data-choice-value'))).toEqual([
      '2048x2048', '2304x1728', '1728x2304', '2560x1440', '1440x2560', '2496x1664', '1664x2496', 'auto',
    ])
    expect(buttons.filter(button => button.disabled)).toHaveLength(0)
    expect(buttons.map(button => button.textContent)).toContain('2048 × 2048')
    expect(buttons.find(button => button.getAttribute('aria-pressed') === 'true')?.textContent).toBe('自动')
    expect(host.textContent).not.toContain('参数选项')
    expect(host.querySelector('[data-studio-model-param="size"] [role="group"], [data-studio-model-param="size"]')?.getAttribute('data-schema-role')).toBe('quality')
  })

  it('uses the reference Chinese labels for ratio, quality, duration, audio and count', () => {
    const videoModel = {
      id: 11,
      modelCode: 'custom-model-happywan-prime',
      modelName: 'HappyWan Prime 视频模型',
      modelType: 'video',
      capabilityCode: 'video_generation',
      generateMode: 'text_to_video',
      maxOutputCount: 2,
      defaultOutputCount: 1,
      parameterSchema: [
        { name: 'prompt', label: '提示词', type: 'string', required: true },
        { name: 'ratio', label: '画面比例', type: 'string', defaultValue: '16:9', choices: ['16:9', '1:1', '9:16'] },
        { name: 'quality', label: '清晰度', type: 'string', defaultValue: 'standard', choices: ['standard', 'high'] },
        { name: 'duration', label: '时长', type: 'integer', defaultValue: 10, choices: [5, 10] },
        { name: 'generate_audio', label: '生成音频', type: 'boolean', defaultValue: true },
        { name: 'n', label: '数量', type: 'integer', minimum: 1, maximum: 2, defaultValue: 1 },
      ],
      parameterRules: [],
    } as UserModelListItem
    const fields = canvasModelParameterFields(videoModel, {})
    const host = document.createElement('div')
    host.innerHTML = renderToStaticMarkup(createElement(StudioSchemaParamsFields, {
      model: videoModel, fields, values: {}, errors: {}, mediaKind: 'video', onChange: () => undefined,
    }))
    for (const title of ['比例', '生成品质', '视频时长']) expect(host.textContent).toContain(title)
    expect([...host.querySelectorAll('[data-studio-model-param="quality"] button')].map(button => button.textContent)).toEqual(['标准', '高品质模式'])
    expect(host.querySelector('[data-studio-model-param="duration"] .ant-slider')).not.toBeNull()
    expect(host.querySelector('[data-studio-model-param="generate_audio"]')).toBeNull()
    expect(host.querySelector('[data-studio-model-param="n"]')).toBeNull()
    expect(canvasSchemaSummaryLabel(videoModel, fields, {}, 'video')).toBe('16:9 标准 10s 1个 含音频')
  })

  it('updates the selected size and summary chip when a non-auto option is clicked', async () => {
    const calls: Array<[string, unknown]> = []
    let latest: Record<string, unknown> = {}
    function Harness() {
      const [values, setValues] = useState<Record<string, unknown>>({})
      latest = values
      const fields = canvasModelParameterFields(model, values)
      return createElement(StudioSchemaParamsFields, {
        model, fields, values, errors: {}, mediaKind: 'image',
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
    const option = host.querySelector<HTMLButtonElement>('[data-studio-model-param="size"] button[data-choice-value="2048x2048"]')!
    await act(async () => { option.click() })
    expect(calls).toEqual([['size', '2048x2048']])
    expect(latest).toEqual({ size: '2048x2048' })
    expect(host.querySelector('[data-studio-model-param="size"] button[data-choice-value="2048x2048"]')?.getAttribute('aria-pressed')).toBe('true')
    expect(canvasSchemaSummaryLabel(model, canvasModelParameterFields(model, latest), latest, 'image')).toBe('2048 × 2048')
  })
})

describe('text model parameter controls', () => {
  const deepseekModel = {
    id: 31,
    modelCode: 'deepseek-v4.1-flash-1214',
    modelName: 'DeepSeek V4.1 Flash',
    modelType: 'text',
    capabilityCode: 'chat',
    generateMode: 'chat',
    parameterSchema: [
      { name: 'prompt', label: '提示词', type: 'string', required: true, widget: 'textarea' },
      { name: 'stream', label: '流式返回', type: 'boolean', defaultValue: false },
      { name: 'reasoningEnabled', label: '深度思考', type: 'boolean', defaultValue: false },
      { name: 'reasoningLevel', label: '思考强度', type: 'string', description: '选择推理强度等级。' },
      { name: 'reasoningBudgetTokens', label: '推理令牌上限', type: 'integer', minimum: 0 },
      { name: 'includeReasoning', label: '返回推理过程', type: 'boolean', defaultValue: false },
    ],
    parameterRules: [],
  } as UserModelListItem

  it('toggles text switches and updates the summary chip without repeating 关闭', async () => {
    const calls: Array<[string, unknown]> = []
    let latest: Record<string, unknown> = {}
    function Harness() {
      const [values, setValues] = useState<Record<string, unknown>>({})
      latest = values
      const fields = canvasModelParameterFields(deepseekModel, values)
      return createElement(StudioSchemaParamsFields, {
        model: deepseekModel, fields, values, errors: {}, mediaKind: 'text',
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
    const switchButtons = (name: string) => [...host.querySelectorAll<HTMLButtonElement>(`[data-studio-model-param="${name}"] button`)]
    expect(switchButtons('reasoningEnabled').map(button => button.textContent)).toEqual(['开启', '关闭'])
    expect(switchButtons('includeReasoning').map(button => button.textContent)).toEqual(['开启', '关闭'])
    expect(switchButtons('reasoningEnabled').find(button => button.getAttribute('aria-pressed') === 'true')?.getAttribute('data-choice-value')).toBe('false')
    expect(switchButtons('includeReasoning').find(button => button.getAttribute('aria-pressed') === 'true')?.getAttribute('data-choice-value')).toBe('false')
    expect(canvasSchemaSummaryLabel(deepseekModel, canvasModelParameterFields(deepseekModel, latest), latest, 'text')).toBe('默认')

    await act(async () => { switchButtons('reasoningEnabled')[0].click() })
    expect(calls.at(-1)).toEqual(['reasoningEnabled', true])
    expect(latest).toEqual({ reasoningEnabled: true })
    expect(canvasSchemaSummaryLabel(deepseekModel, canvasModelParameterFields(deepseekModel, latest), latest, 'text')).toBe('深度思考 开启')

    await act(async () => { switchButtons('includeReasoning')[0].click() })
    expect(calls.at(-1)).toEqual(['includeReasoning', true])
    expect(latest).toEqual({ reasoningEnabled: true, includeReasoning: true })
    const enabledSummary = canvasSchemaSummaryLabel(deepseekModel, canvasModelParameterFields(deepseekModel, latest), latest, 'text')
    expect(enabledSummary).toBe('深度思考 开启 返回推理过程 开启')
    expect(enabledSummary).not.toContain('关闭')

    await act(async () => { switchButtons('reasoningEnabled')[1].click() })
    expect(calls.at(-1)).toEqual(['reasoningEnabled', false])
    expect(latest).toEqual({ reasoningEnabled: false, includeReasoning: true })
    expect(canvasSchemaSummaryLabel(deepseekModel, canvasModelParameterFields(deepseekModel, latest), latest, 'text')).toBe('返回推理过程 开启')
  })
})
