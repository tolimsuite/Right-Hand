import { describe, expect, it } from 'vitest'
import type { UserModelListItem } from '~/types/business-api'
import type { StudioCanvasNode } from '~/types/studio'
import { canvasNodeHasProducedContent, resolveCanvasComposerModelSelection } from './canvasComposerModelResolution'
import { canvasModelDeclaresReferenceInput, canvasModelParameterFields, canvasModelParameterErrors, canvasSchemaVisualRole } from './modelParameterSchema'
import { modelSupportsCanvasCapability, compatibleCanvasGenerationModels, resolveCanvasVideoCapability } from './canvasGenerationModels'

function imageModel(code: string, overrides: Partial<UserModelListItem> = {}): UserModelListItem {
  return { id: 1, modelCode: code, modelName: code, modelType: 'image', parameterSchema: [{ name: 'prompt', type: 'string' }], parameterRules: [], ...overrides }
}
function node(data: Record<string, unknown>): StudioCanvasNode {
  return { id: 'node-1', position: { x: 0, y: 0 }, data: { kind: 'image', title: '图片', status: 'empty', prompt: '', ...data } } as unknown as StudioCanvasNode
}

describe('canvas composer model normalization', () => {
  it('treats an empty draft as produced-content-free and a saved result as produced content', () => {
    expect(canvasNodeHasProducedContent({ kind: 'image', status: 'empty', prompt: '', generationOptions: { modelParameters: { size: '2560x1440' } } })).toBe(false)
    expect(canvasNodeHasProducedContent({ kind: 'image', status: 'empty', prompt: '', mediaUrl: 'https://example.test/a.png' })).toBe(true)
    expect(canvasNodeHasProducedContent({ kind: 'video', status: 'queued', prompt: '' })).toBe(true)
    expect(canvasNodeHasProducedContent({ kind: 'video', status: 'empty', prompt: '', canvasGenerationRetry: { kind: 'video', prompt: 'x' } })).toBe(true)
    expect(canvasNodeHasProducedContent({ kind: 'image', status: 'empty', prompt: '', recordId: 12 })).toBe(true)
  })

  it('maps a legacy model code to its canonical model and clears stale options on an empty node', () => {
    const canonical = imageModel('new-model', { legacyModelCodes: ['legacy-model'], modelName: '正式模型' })
    const result = resolveCanvasComposerModelSelection({
      node: node({ model: 'legacy-model', modelName: 'legacy-model', generationOptions: { modelParameters: { size: '2560x1440' } } }),
      models: [canonical],
    })
    expect(result.invalid).toBe(false)
    expect(result.legacyMatched).toBe(canonical)
    expect(result.normalizePatch).toMatchObject({ model: 'new-model', modelName: '正式模型', generationOptions: undefined })
  })

  it('replaces an unavailable edit-only model on an empty draft with the compatible default', () => {
    const textToImage = imageModel('default-image', { generateMode: 'text_to_image', capabilityCode: 'gen' })
    const result = resolveCanvasComposerModelSelection({
      node: node({ model: 'edit-only-old', modelName: '旧编辑模型', generationOptions: { modelParameters: { size: '2560x1440' } } }),
      models: [textToImage],
      preferredModelCode: 'default-image',
    })
    expect(result.invalid).toBe(false)
    expect(result.defaultModel).toBe(textToImage)
    expect(result.normalizePatch).toEqual({ model: 'default-image', modelName: 'default-image', modelCostCredits: undefined, modelIsFree: undefined, generationOptions: undefined })
  })

  it('never silently swaps a node with produced content and gives a specific recovery reason', () => {
    const textToImage = imageModel('default-image', { generateMode: 'text_to_image' })
    const result = resolveCanvasComposerModelSelection({
      node: node({ model: 'removed-edit-model', mediaUrl: 'https://example.test/existing.png', composerRefs: [{ id: 'ref-1', kind: 'node', mediaKind: 'image', previewUrl: 'https://example.test/ref.png', channel: 'attachment' }], generationOptions: { modelParameters: { size: '2560x1440' } } }),
      models: [textToImage],
      preferredModelCode: 'default-image',
    })
    expect(result.invalid).toBe(true)
    expect(result.invalidReason).toBe('当前模型不支持带参考图编辑，请重新选择')
    expect(result.normalizePatch).toBeUndefined()
    expect(result.defaultModel).toBe(textToImage)
  })
})

describe('video mode follows attached material', () => {
  it('re-resolves a stored text mode to omni when an image reference is attached', () => {
    const model = imageModel('kling-video-v4', {
      modelType: 'video', generateMode: 'text_to_video', capabilityCode: 'wand_kling_text_to_video',
      availableCapabilities: [
        { code: 'wand_kling_text_to_video', generateMode: 'text_to_video' } as never,
        { code: 'wand_kling_omni_video', generateMode: 'omni_video' } as never,
      ],
    })
    const draft = node({ kind: 'video', model: 'kling-video-v4', generationOptions: { videoCapability: 'text_to_video', modelParameters: { settings: { resolution: '1080p' } } } })
    expect(resolveCanvasVideoCapability({ node: draft, model, links: { imageCount: 0, videoCount: 0 } })).toBe('text_to_video')
    expect(resolveCanvasVideoCapability({ node: draft, model, links: { imageCount: 1, videoCount: 0 } })).toBe('reference_to_video')
    expect(resolveCanvasVideoCapability({ node: draft, model, links: { imageCount: 0, videoCount: 0, audioCount: 1 } })).toBe('text_to_video')
  })

  it('keeps text mode when the model only declares text-only transport that carries refs itself', () => {
    const model = imageModel('minimax-video-h3', {
      modelType: 'video', generateMode: 'text_to_video', capabilityCode: 'wand_minimax_video_v2_generation',
      availableCapabilities: [{ code: 'wand_minimax_video_v2_generation', generateMode: 'text_to_video' } as never],
    })
    const draft = node({ kind: 'video', model: 'minimax-video-h3', generationOptions: { videoCapability: 'text_to_video' } })
    expect(resolveCanvasVideoCapability({ node: draft, model, links: { imageCount: 1, videoCount: 0 } })).toBe('text_to_video')
  })
})

describe('multi-capability compatibility', () => {
  it('accepts a model whose requested capability exists in availableCapabilities but is not the top-level mode', () => {
    const model = imageModel('multi-cap', {
      generateMode: 'text_to_image', capabilityCode: 'cap-text',
      availableCapabilities: [
        { code: 'cap-text', generateMode: 'text_to_image', parameterSchema: [{ name: 'prompt', type: 'string' }] } as never,
        { code: 'cap-edit', generateMode: 'image_to_image', parameterSchema: [{ name: 'prompt', type: 'string' }, { name: 'images', type: 'array', widget: 'image' }] } as never,
      ],
    })
    expect(modelSupportsCanvasCapability(model, 'image', 'image_to_image')).toBe(true)
    expect(modelSupportsCanvasCapability(model, 'image', 'image_upscale')).toBe(false)
    expect(compatibleCanvasGenerationModels([model], 'image', true)).toEqual([model])
  })

  it('maps reference fields and protocol arrays without asking users to type JSON', () => {
    const model = imageModel('hy-preview', { parameterSchema: [
      { name: 'prompt', type: 'string', required: true },
      { name: 'messages', type: 'array', required: true, widget: 'image', items: { name: 'item', label: 'Item', type: 'string' } },
      { name: 'size', type: 'string' },
    ] })
    expect(canvasModelDeclaresReferenceInput(model)).toBe(true)
    const fields = canvasModelParameterFields(model)
    expect(fields.map(field => field.name)).toEqual(['size'])
    expect(canvasModelParameterErrors(model, {})).toEqual({})
    expect(canvasSchemaVisualRole(model, fields[0])).toBe('custom-size')
  })
})
