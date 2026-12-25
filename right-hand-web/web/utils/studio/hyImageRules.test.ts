import { describe, expect, it } from 'vitest'
import type { UserModelListItem } from '~/types/business-api'
import { canvasModelParameterErrors, canvasModelParameterFields, canvasModelParameterValues } from './modelParameterSchema'

const model = {
  modelCode: 'generic-hy-image', modelType: 'image',
  parameterSchema: [
    { name: 'messages', label: '消息', type: 'array' },
    { name: 'size', label: '尺寸', type: 'string' },
    { name: 'generate_max_pixels', label: '面积档位', type: 'number' },
    { name: 'generation_mode', label: '生成模式', type: 'string', choices: ['single_realistic', 'multi'] },
    { name: 'allow_auto_multi', label: '自动组图', type: 'boolean', defaultValue: false, choices: ['true', 'false'] },
    { name: 'footnote', label: '水印文字', type: 'string' },
  ],
  parameterRules: [
    { label: 'allow_auto_multi only without generation_mode', match: 'all', conditions: [{ field: 'generation_mode', operator: 'present' }], actions: [{ field: 'allow_auto_multi', operator: 'forbidden' }] },
  ],
} as unknown as UserModelListItem

const skipModel = {
  modelCode: 'generic-hy-skip-llm', modelType: 'image',
  parameterSchema: [
    { name: 'generation_mode', label: '生成模式', type: 'string', choices: ['single_realistic', 'single_non_realistic', 'multi', 'transparent_normal'] },
    { name: 'skip_llm', label: '跳过模型改写', type: 'object', widget: 'hidden', properties: [{ name: 'value', label: '启用', type: 'boolean' }] },
  ],
  parameterRules: [
    { label: 'skip requires explicit mode', match: 'all', conditions: [{ field: 'skip_llm.value', operator: 'eq', value: true }], actions: [{ field: 'generation_mode', operator: 'required' }] },
    { label: 'skip only single modes', match: 'all', conditions: [{ field: 'skip_llm.value', operator: 'eq', value: true }], actions: [{ field: 'generation_mode', operator: 'choices', value: ['single_realistic', 'single_non_realistic'] }] },
  ],
} as unknown as UserModelListItem

describe('Hy image field rules', () => {
  it('validates official Hy size bounds and area for non-preview and preview', () => {
    expect(canvasModelParameterErrors(model, { size: '1024x1024' })).toEqual({})
    expect(canvasModelParameterErrors(model, { size: '256x256' })).toEqual({})
    expect(canvasModelParameterErrors(model, { size: '8192x512' })).toEqual({})
    expect(canvasModelParameterErrors(model, { size: '8192x1024' }).size).toBe('尺寸须为 宽x高，宽高各 256~8192 像素，面积不超过 4194304 像素')
    expect(canvasModelParameterErrors(model, { size: '2049x2049' }).size).toBeTruthy()
    expect(canvasModelParameterErrors(model, { size: '255x1024' }).size).toBeTruthy()
    expect(canvasModelParameterErrors(model, { size: '8193x256' }).size).toBeTruthy()
    expect(canvasModelParameterErrors(model, { size: 'auto' }).size).toBeTruthy()
    const preview = { ...model, parameterSchema: [...(model.parameterSchema as unknown[]), { name: 'session', label: '会话', type: 'string' }] } as unknown as UserModelListItem
    expect(canvasModelParameterErrors(preview, { size: '4096x4096' })).toEqual({})
    expect(canvasModelParameterErrors(preview, { size: '4096x4097' }).size).toBe('尺寸须为 宽x高，宽高各 256~8192 像素，面积不超过 16777216 像素')
  })
  it('allows allow_auto_multi only when generation_mode is omitted or empty', () => {
    expect(canvasModelParameterFields(model, {}).some(f => f.name === 'allow_auto_multi')).toBe(true)
    expect(canvasModelParameterValues(model, { allow_auto_multi: true })).toEqual({ allow_auto_multi: true })
    const fields = canvasModelParameterFields(model, { generation_mode: 'multi', allow_auto_multi: true })
    expect(fields.find(f => f.name === 'allow_auto_multi')?.forbidden).toBe(true)
    expect(canvasModelParameterValues(model, { generation_mode: 'multi', allow_auto_multi: true })).toEqual({ generation_mode: 'multi' })
    expect(canvasModelParameterErrors(model, { generation_mode: 'multi', allow_auto_multi: true }).allow_auto_multi).toBeTruthy()
    expect(canvasModelParameterErrors(model, { generation_mode: 'single_realistic' }).allow_auto_multi).toBeUndefined()
  })
  it('skip_llm=true requires an explicitly selected single_ image generation_mode', () => {
    expect(canvasModelParameterErrors(skipModel, {}, undefined)).toEqual({})
    expect(canvasModelParameterErrors(skipModel, { skip_llm: { value: false } })).toEqual({})
    expect(canvasModelParameterErrors(skipModel, { skip_llm: { value: true } }).generation_mode).toBe('请选择生成模式')
    expect(canvasModelParameterErrors(skipModel, { skip_llm: { value: true }, generation_mode: 'multi' }).generation_mode).toBe('请选择当前参数组合允许的选项')
    expect(canvasModelParameterErrors(skipModel, { skip_llm: { value: true }, generation_mode: 'single_realistic' })).toEqual({})
  })
  it('validates footnote as at most 16 Unicode characters, not UTF-16 code units', () => {
    expect(canvasModelParameterErrors(model, { footnote: '一二三四五六七八九十一二三四五六' })).toEqual({})
    expect(canvasModelParameterErrors(model, { footnote: '一二三四五六七八九十一二三四五六七' }).footnote).toBe('水印文字最多 16 个 Unicode 字符')
    expect(canvasModelParameterErrors(model, { footnote: '😀'.repeat(16) })).toEqual({})
    expect(canvasModelParameterErrors(model, { footnote: '😀'.repeat(17) }).footnote).toBe('水印文字最多 16 个 Unicode 字符')
  })
})
