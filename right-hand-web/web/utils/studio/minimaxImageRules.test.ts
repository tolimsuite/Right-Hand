import { describe, expect, it } from 'vitest'
import type { UserModelListItem } from '~/types/business-api'
import { canvasModelParameterErrors } from './modelParameterSchema'

const model = {
  modelCode: 'generic-minimax-image', modelType: 'image',
  parameterSchema: [
    { name: 'size', label: '尺寸', type: 'string' },
    { name: 'aspect_ratio', label: '宽高比', type: 'string', defaultValue: 'auto' },
    { name: 'area', label: '面积档位', type: 'string', choices: ['1K', '2K', '4K'], defaultValue: '4K' },
    { name: 'output_compression', label: '输出压缩质量', type: 'number' },
  ],
} as unknown as UserModelListItem

describe('Minimax H3 image official size/aspect rules', () => {
  it('accepts official W×H area 655360..20000000 and ratio 1:3..3:1', () => {
    expect(canvasModelParameterErrors(model, { size: '2720x1536' })).toEqual({})
    expect(canvasModelParameterErrors(model, { size: '2048x2048' })).toEqual({})
    expect(canvasModelParameterErrors(model, { size: 'auto' })).toEqual({})
  })
  it('rejects area or ratio out of range', () => {
    expect(canvasModelParameterErrors(model, { size: '800x800' }).size).toBe('自定义尺寸面积须在 655360~20000000 像素之间，宽高比在 1:3~3:1 之间')
    expect(canvasModelParameterErrors(model, { size: '5000x5000' }).size).toBeTruthy()
    expect(canvasModelParameterErrors(model, { size: '4000x1000' }).size).toBeTruthy()
  })
  it('validates aspect_ratio X:Y with 1..300 integers and ratio 1:3..3:1', () => {
    expect(canvasModelParameterErrors(model, { aspect_ratio: '16:9' })).toEqual({})
    expect(canvasModelParameterErrors(model, { aspect_ratio: 'auto' })).toEqual({})
    expect(canvasModelParameterErrors(model, { aspect_ratio: '300:100' })).toEqual({})
    expect(canvasModelParameterErrors(model, { aspect_ratio: '301:100' }).aspect_ratio).toBeTruthy()
    expect(canvasModelParameterErrors(model, { aspect_ratio: '1:4' }).aspect_ratio).toBeTruthy()
  })
})
