import { describe, expect, it } from 'vitest'
import type { UserModelListItem } from '@/types/business-api'
import { studioExplicitModelSelection } from './studioExplicitModelSelection'

function model(overrides: Partial<UserModelListItem> = {}): UserModelListItem {
  return {
    id: 1,
    modelCode: 'minimax-image-h3-highspeed',
    modelName: 'Minimax-Image-H3-Highspeed',
    modelType: 'image',
    capabilityCode: 'text_to_image',
    generateMode: 'text_to_image',
    parameterSchema: [{ name: 'area', label: 'Area', type: 'string', choices: ['1K', '2K'] }],
    parameterRules: [],
    ...overrides,
  }
}

const existing = {
  aspectRatio: '16:9',
  count: 3,
  duration: 5,
  quality: '2K',
  audioEnabled: true,
  imageParameters: { output_format: 'png' },
  imageCustomSize: '1024x1024',
  modelParameters: { area: '1K', n: 3 },
  startFrameUrl: 'https://example.com/frame.png',
}

describe('canvas schema parameter cleanup on model/capability selection', () => {
  it('clears stale modelParameters when selecting another schema model', () => {
    const selected = studioExplicitModelSelection('image', model(), existing, false, true)
    expect(selected.generationOptions).toEqual({ startFrameUrl: existing.startFrameUrl })
  })

  it('clears stale modelParameters when switching back to a legacy model', () => {
    const legacy = model({ parameterSchema: [], capabilityCode: 'legacy_image', generateMode: 'text_to_image' })
    const selected = studioExplicitModelSelection('image', legacy, existing, false, true)
    expect(selected.generationOptions?.modelParameters).toBeUndefined()
    expect(selected.generationOptions).not.toHaveProperty('modelParameters')
  })

  it('does not delete modelParameters for legacy non-schema callers', () => {
    const legacy = model({ parameterSchema: [], capabilityCode: 'legacy_image', generateMode: 'text_to_image' })
    const selected = studioExplicitModelSelection('image', legacy, existing, false, false)
    expect(selected.generationOptions?.modelParameters).toEqual(existing.modelParameters)
  })
})
