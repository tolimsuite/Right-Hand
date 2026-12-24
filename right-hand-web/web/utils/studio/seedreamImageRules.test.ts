import { describe, expect, it } from 'vitest'
import type { UserModelListItem } from '~/types/business-api'
import { canvasModelParameterErrors } from './modelParameterSchema'

const model = {
  modelCode: 'generic-seedream-image', modelType: 'image',
  parameterSchema: [
    { name: 'images', label: '参考图', type: 'array' },
    { name: 'size', label: '尺寸', type: 'string', choices: ['1K', '1.5K', '2K'], defaultValue: '2K', widget: 'quality-tiles', description: '图像尺寸：分辨率档位 1K / 1.5K / 2K，或宽 x 高像素值（两种方式不可混用）' },
    { name: 'layer_decomposition', label: '图层拆分', type: 'boolean', choices: ['true', 'false'] },
  ],
} as unknown as UserModelListItem

describe('Seedream image custom size rules', () => {
  it('accepts official custom W×H total pixels and aspect range', () => {
    expect(canvasModelParameterErrors(model, { size: '1280x720' })).toEqual({})
    expect(canvasModelParameterErrors(model, { size: '960x960' })).toEqual({})
    expect(canvasModelParameterErrors(model, { size: '2048x2257' })).toEqual({})
    expect(canvasModelParameterErrors(model, { size: '3840x240' })).toEqual({})
    expect(canvasModelParameterErrors(model, { size: '2K' })).toEqual({})
  })
  it('rejects total pixels outside 921600..4624220 or aspect outside 1/16..16', () => {
    expect(canvasModelParameterErrors(model, { size: '960x959' }).size).toBe('自定义尺寸总像素须在 921600~4624220 之间，宽高比在 1:16~16:1 之间')
    expect(canvasModelParameterErrors(model, { size: '2048x2258' }).size).toBeTruthy()
    expect(canvasModelParameterErrors(model, { size: '3841x240' }).size).toBeTruthy()
    expect(canvasModelParameterErrors(model, { size: '240x3840' })).toEqual({})
    expect(canvasModelParameterErrors(model, { size: '240x3841' }).size).toBeTruthy()
  })
  it('layer decomposition rejects custom W×H and allows resolution tiers', () => {
    expect(canvasModelParameterErrors(model, { size: '1280x720', layer_decomposition: true }).size).toBe('图层拆分场景仅支持 1K、1.5K、2K 分辨率档位，不支持自定义宽高')
    expect(canvasModelParameterErrors(model, { size: '2K', layer_decomposition: true })).toEqual({})
  })
})
