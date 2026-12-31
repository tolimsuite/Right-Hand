import { describe, expect, it } from 'vitest'
import type { UserModelListItem } from '~/types/business-api'
import type { ModelParameter } from '~/types/modelParameters'
import {
  canvasAspectRatioValueLabel,
  canvasDurationValueLabel,
  canvasQualityValueLabel,
  canvasSchemaSummaryLabel,
} from './canvasParameterSummary'
import { canvasModelParameterFields } from './modelParameterSchema'

function imageModel(schema: ModelParameter[]): UserModelListItem {
  return {
    id: 1, modelCode: 'hidream-image-o1-1.5', modelName: 'HiDream-O1-Image-1.5', modelType: 'image',
    capabilityCode: 'wand_hidream_image_images_generations', generateMode: 'text_to_image',
    parameterSchema: schema, parameterRules: [],
  } as UserModelListItem
}

function videoModel(schema: ModelParameter[]): UserModelListItem {
  return {
    id: 2, modelCode: 'video-summary', modelName: 'Video summary', modelType: 'video',
    capabilityCode: 'test_video', generateMode: 'text_to_video', parameterSchema: schema, parameterRules: [],
  } as UserModelListItem
}

function textModel(schema: ModelParameter[]): UserModelListItem {
  return {
    id: 3, modelCode: 'text-summary', modelName: 'Text summary', modelType: 'text',
    capabilityCode: 'chat', generateMode: 'chat', parameterSchema: schema, parameterRules: [],
  } as UserModelListItem
}

const hidreamSchema: ModelParameter[] = [
  { name: 'prompt', label: '提示词', type: 'string', required: true },
  {
    name: 'size', label: '尺寸', type: 'string', defaultValue: 'auto',
    choices: ['2048x2048', '2304x1728', '1728x2304', '2560x1440', '1440x2560', '2496x1664', '1664x2496', 'auto'],
  },
]

describe('canvas schema parameter summary chip', () => {
  it('uses Chinese labels for HiDream and keeps the active size visible', () => {
    const model = imageModel(hidreamSchema)
    const fields = canvasModelParameterFields(model, {})
    expect(canvasSchemaSummaryLabel(model, fields, {}, 'image')).toBe('自动')
    expect(canvasSchemaSummaryLabel(model, fields, { size: 'auto' }, 'image')).toBe('自动')
    expect(canvasSchemaSummaryLabel(model, fields, { size: '2048x2048' }, 'image')).toBe('2048 × 2048')
    expect(canvasSchemaSummaryLabel(model, fields, { size: '2560x1440' }, 'image')).toBe('2560 × 1440')
    expect(canvasSchemaSummaryLabel(model, fields, {}, 'image')).not.toContain('参数选项')
  })

  it('orders video summary as ratio → quality → duration → count → audio with Chinese units', () => {
    const model = videoModel([
      { name: 'generate_audio_switch', label: '音频', type: 'boolean', defaultValue: true },
      { name: 'resolution', label: '清晰度', type: 'string', defaultValue: '1080p', choices: ['480p', '720p', '1080p'] },
      { name: 'duration', label: '时长', type: 'integer', defaultValue: 5, choices: [-1, 5, 8] },
      { name: 'ratio', label: '比例', type: 'string', defaultValue: 'adaptive', choices: ['adaptive', '16:9', '9:16'] },
      { name: 'n', label: '数量', type: 'integer', defaultValue: 2 },
    ])
    const fields = canvasModelParameterFields(model, {})
    expect(canvasSchemaSummaryLabel(model, fields, {}, 'video')).toBe('自适应 1080P 5s 2个 含音频')
    const muted = canvasSchemaSummaryLabel(model, fields, { ratio: 'adaptive', resolution: '720p', duration: -1, generate_audio_switch: false }, 'video')
    expect(muted).toBe('自适应 720P 自动时长 2个')
    expect(muted).not.toContain('关闭')
    expect(canvasSchemaSummaryLabel(model, fields, {}, 'video')).not.toMatch(/adaptive/i)
  })

  it('localizes enum audio values and duration-default fields instead of showing silent/raw values', () => {
    const model = videoModel([
      { name: 'audio_type', label: '音频类型', type: 'string', defaultValue: 'speech_only', choices: ['all', 'speech_only', 'sound_effect_only'] },
      { name: 'duration', label: '时长', type: 'integer', defaultValue: 5 },
    ])
    const fields = canvasModelParameterFields(model, {})
    const summary = canvasSchemaSummaryLabel(model, fields, {}, 'video')
    expect(summary).toContain('5s')
    expect(summary).toContain('仅人声')
    expect(summary).not.toContain('无声')
  })

  it('does not repeat default-off text switches and labels changed text switches', () => {
    const model = textModel([
      { name: 'stream', label: '流式返回', type: 'boolean', defaultValue: false },
      { name: 'reasoningEnabled', label: '深度思考', type: 'boolean', defaultValue: false },
      { name: 'reasoningLevel', label: '思考强度', type: 'string' },
      { name: 'includeReasoning', label: '返回推理过程', type: 'boolean', defaultValue: false },
    ])
    const fields = canvasModelParameterFields(model, {})
    expect(canvasSchemaSummaryLabel(model, fields, {}, 'text')).toBe('默认')
    expect(canvasSchemaSummaryLabel(model, fields, { reasoningEnabled: false, includeReasoning: false }, 'text')).toBe('默认')
    expect(canvasSchemaSummaryLabel(model, fields, { reasoningEnabled: true }, 'text')).toBe('深度思考 开启')
    expect(canvasSchemaSummaryLabel(model, fields, { reasoningEnabled: true, includeReasoning: true }, 'text'))
      .toBe('深度思考 开启 返回推理过程 开启')
    expect(canvasSchemaSummaryLabel(model, fields, { reasoningLevel: 'high' }, 'text')).toBe('思考强度 high')
  })

  it('summarizes default-off switches for other text schema orders without repeating 关闭', () => {
    const model = textModel([
      { name: 'includeReasoning', label: 'Include reasoning', type: 'boolean', defaultValue: false },
      { name: 'stream', label: 'Stream response', type: 'boolean', defaultValue: false },
      { name: 'reasoningEnabled', label: 'Reasoning enabled', type: 'boolean', defaultValue: false },
      { name: 'reasoningLevel', label: 'Reasoning level', type: 'string' },
      { name: 'reasoningBudgetTokens', label: 'Reasoning budget', type: 'integer', minimum: 0 },
    ])
    const fields = canvasModelParameterFields(model, {})
    expect(fields.map(field => field.name)).toEqual(['includeReasoning', 'reasoningEnabled', 'reasoningLevel', 'reasoningBudgetTokens'])
    const initial = canvasSchemaSummaryLabel(model, fields, {}, 'text')
    expect(initial).toBe('默认')
    expect(initial).not.toContain('关闭')
    expect(canvasSchemaSummaryLabel(model, fields, { includeReasoning: false, reasoningEnabled: false }, 'text')).toBe('默认')
    expect(canvasSchemaSummaryLabel(model, fields, { includeReasoning: true }, 'text')).toBe('返回推理过程 开启')
    const both = canvasSchemaSummaryLabel(model, fields, { reasoningEnabled: true, includeReasoning: true, reasoningBudgetTokens: 2048 }, 'text')
    expect(both).toBe('返回推理过程 开启 深度思考 开启 推理令牌上限 2048')
    expect(both).not.toContain('关闭')
  })

  it('formats standalone ratio/quality/duration values in Chinese', () => {
    expect(canvasAspectRatioValueLabel('adaptive')).toBe('自适应')
    expect(canvasAspectRatioValueLabel('auto')).toBe('自动')
    expect(canvasAspectRatioValueLabel('16:9')).toBe('16:9')
    expect(canvasQualityValueLabel('1080p')).toBe('1080P')
    expect(canvasQualityValueLabel('2048x2048')).toBe('2048 × 2048')
    expect(canvasQualityValueLabel('auto')).toBe('自动')
    expect(canvasQualityValueLabel('standard')).toBe('标准')
    expect(canvasQualityValueLabel('high')).toBe('高品质模式')
    expect(canvasQualityValueLabel('high', 'High')).toBe('高品质模式')
    expect(canvasQualityValueLabel('high', '高品质')).toBe('高品质')
    expect(canvasQualityValueLabel(2359296, '1K')).toBe('1K')
    expect(canvasDurationValueLabel(-1, true)).toBe('自动时长')
    expect(canvasDurationValueLabel(5)).toBe('5s')
    expect(canvasDurationValueLabel(-1, false)).toBe('-1 秒')
  })
})
