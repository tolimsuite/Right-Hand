import { describe, expect, it } from 'vitest'
import type { UserModelListItem } from '@/types/business-api'
import type { ModelParameter } from '@/types/modelParameters'
import { canvasModelEffectiveParameterValues, canvasModelParameterErrors, canvasModelParameterFields, canvasSchemaVisualRole, describeSchemaFieldValue } from './modelParameterSchema'

function model(schema: ModelParameter[]): UserModelListItem {
  return { id: 1, modelCode: 'fixture-model', modelName: 'Fixture', modelType: 'image', capabilityCode: 'text_to_image', generateMode: 'text_to_image', parameterSchema: schema, parameterRules: [] } as unknown as UserModelListItem
}

describe('N12 structured field-level choices', () => {
  it('uses per-field labels for the same numeric value without changing the wire value', () => {
    const nonPreviewSchema: ModelParameter[] = [
      { name: 'generate_max_pixels', label: '面积档位', type: 'number', widget: 'quality-tiles', defaultValue: 4194304, choices: [{ value: 2359296, label: '1K' } as unknown as number, { value: 4194304, label: '2K' } as unknown as number] },
    ]
    const previewSchema: ModelParameter[] = [
      { name: 'generate_max_pixels', label: '面积档位', type: 'number', widget: 'quality-tiles', defaultValue: 2359296, choices: [{ value: 1048576, label: '1K' } as unknown as number, { value: 2359296, label: '1.5K' } as unknown as number, { value: 4194304, label: '2K' } as unknown as number] },
    ]
    const nonPreview = canvasModelParameterFields(model(nonPreviewSchema))[0]
    const preview = canvasModelParameterFields(model(previewSchema))[0]
    expect(nonPreview.choices?.map(choice => [choice.value, choice.label])).toEqual([[2359296, '1K'], [4194304, '2K']])
    expect(preview.choices?.map(choice => [choice.value, choice.label])).toEqual([[1048576, '1K'], [2359296, '1.5K'], [4194304, '2K']])
    expect(nonPreview.defaultValue).toBe(4194304)
    expect(preview.defaultValue).toBe(2359296)
    expect(describeSchemaFieldValue(nonPreview, 4194304)).toBe('2K')
    expect(describeSchemaFieldValue(preview, 2359296)).toBe('1.5K')
    expect(canvasModelParameterErrors(model(nonPreviewSchema), { generate_max_pixels: 4194304 })).toEqual({})
    expect(canvasModelParameterErrors(model(nonPreviewSchema), { generate_max_pixels: 1048576 }).generate_max_pixels).toBeTruthy()
  })

  it('treats watermark_info as optional boolean object and keeps wire shape on submit values', () => {
    const schema: ModelParameter[] = [
      { name: 'watermark_info', label: '水印设置', type: 'object', properties: [{ name: 'enabled', label: '同时生成含水印结果', type: 'boolean', widget: 'watermark-toggle', choices: [true, false] }] },
    ]
    const m = model(schema)
    const field = canvasModelParameterFields(m)[0]
    expect(field.kind).toBe('json')
    expect(field.properties?.[0].type).toBe('boolean')
    expect(canvasSchemaVisualRole(m, field.properties![0])).toBe('watermark')
    expect(canvasModelParameterErrors(m, {})).toEqual({})
    expect(canvasModelParameterErrors(m, { watermark_info: { enabled: true } })).toEqual({})
    expect(canvasModelEffectiveParameterValues(m, { watermark_info: { enabled: true } })).toEqual({ watermark_info: { enabled: true } })
    expect(canvasModelEffectiveParameterValues(m, { watermark_info: { enabled: false } })).toEqual({ watermark_info: { enabled: false } })
    expect(canvasModelEffectiveParameterValues(m, {})).toEqual({})
  })
})