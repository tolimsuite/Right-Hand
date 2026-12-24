import { describe, expect, it } from 'vitest'
import type { UserModelListItem } from '~/types/business-api'
import { canvasModelParameterErrors, canvasModelParameterFields, canvasModelParameterValues } from './modelParameterSchema'
import { studioMaterialStatistics, studioParameterRuleContext } from './studioParameterRuleContext'

const model = {
  modelCode: 'generic-kling-like-image',
  modelType: 'image',
  parameterSchema: [
    { name: 'prompt', label: '提示词', type: 'string', required: true },
    { name: 'negative_prompt', label: '反向提示词', type: 'string' },
    { name: 'aspect_ratio', label: '比例', type: 'string', defaultValue: 'auto', choices: ['16:9', '9:16', '1:1', 'auto'] },
  ],
  parameterRules: [
    { label: '仅文生图支持负向提示词', match: 'all', conditions: [{ field: 'materials.imageCount', operator: 'gt', value: 0 }], actions: [{ field: 'negative_prompt', operator: 'forbidden' }] },
    { label: '只有带参考图才支持自动比例', match: 'all', conditions: [{ field: 'materials.imageCount', operator: 'eq', value: 0 }], actions: [{ field: 'aspect_ratio', operator: 'choices', value: ['16:9', '9:16', '1:1'] }] },
  ],
} as unknown as UserModelListItem

describe('material-conditioned parameter rules', () => {
  it('counts the real current image and unique composer image references', () => {
    expect(studioMaterialStatistics({ kind: 'image', mediaUrl: 'https://files.test/current.png' })).toMatchObject({ imageCount: 1 })
    expect(studioMaterialStatistics({ kind: 'image', mediaUrl: 'https://files.test/current.png', composerRefs: [
      { id: 'ref1', mediaKind: 'image', previewUrl: 'https://files.test/current.png' },
      { id: 'ref2', mediaKind: 'image', previewUrl: 'https://files.test/other.png' },
      { id: 'audio', mediaKind: 'audio', previewUrl: 'https://files.test/voice.wav' },
    ] })).toMatchObject({ imageCount: 2, videoCount: 0, audioCount: 1, totalCount: 3 })
    expect(studioMaterialStatistics({ composerRefs: [] })).toEqual({ imageCount: 0, videoCount: 0, audioCount: 0, totalCount: 0 })
  })
  it('forbids negative_prompt only when a real image input exists, and removes the stale value', () => {
    const noImage = studioParameterRuleContext({ kind: 'image', composerRefs: [] })
    const withImage = studioParameterRuleContext({ kind: 'image', mediaUrl: 'https://files.test/current.png' })
    expect(canvasModelParameterFields(model, {}, noImage).find(f => f.name === 'negative_prompt')?.forbidden).not.toBe(true)
    expect(canvasModelParameterFields(model, {}, withImage).some(f => f.name === 'negative_prompt')).toBe(false)
    expect(canvasModelParameterValues(model, { negative_prompt: '不要出现文字', aspect_ratio: '16:9' }, withImage)).toEqual({ aspect_ratio: '16:9' })
    expect(canvasModelParameterErrors(model, { negative_prompt: '不要出现文字' }, withImage).negative_prompt).toBeTruthy()
  })
  it('narrows auto away without reference images and falls back to a legal choice', () => {
    const noImage = studioParameterRuleContext({ composerRefs: [] })
    const withImage = studioParameterRuleContext({ composerRefs: [{ id: 'r1', mediaKind: 'image', previewUrl: 'https://files.test/input.png' }] })
    const aspect = canvasModelParameterFields(model, {}, noImage).find(f => f.name === 'aspect_ratio')
    expect(aspect?.choices?.map(c => c.value)).toEqual(['16:9', '9:16', '1:1'])
    expect(aspect?.defaultValue).toBe('16:9')
    expect(canvasModelParameterValues(model, { aspect_ratio: 'auto' }, noImage)).toEqual({ aspect_ratio: '16:9' })
    const withRef = canvasModelParameterFields(model, {}, withImage).find(f => f.name === 'aspect_ratio')
    expect(withRef?.choices?.map(c => c.value)).toContain('auto')
    expect(canvasModelParameterValues(model, { aspect_ratio: 'auto' }, withImage)).toEqual({ aspect_ratio: 'auto' })
  })
  it('keeps wire values unchanged when the selection is legal', () => {
    const noImage = studioParameterRuleContext({ composerRefs: [] })
    const withImage = studioParameterRuleContext({ composerRefs: [{ id: 'r1', mediaKind: 'image', previewUrl: 'https://files.test/input.png' }] })
    expect(canvasModelParameterValues(model, { negative_prompt: '低清晰度', aspect_ratio: '16:9' }, noImage))
      .toEqual({ negative_prompt: '低清晰度', aspect_ratio: '16:9' })
    expect(canvasModelParameterErrors(model, { negative_prompt: '低清晰度', aspect_ratio: '16:9' }, noImage)).toEqual({})
    expect(canvasModelParameterValues(model, { aspect_ratio: 'auto' }, withImage)).toEqual({ aspect_ratio: 'auto' })
    expect(canvasModelParameterErrors(model, { aspect_ratio: 'auto' }, withImage)).toEqual({})
  })
})
