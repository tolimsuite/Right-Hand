import { describe, expect, it } from 'vitest'
import type { UserModelListItem } from '@/types/business-api'
import type { UserImageGenerationRequest, UserVideoGenerationRequest } from '@/types/generation-api'
import type { ModelParameter } from '@/types/modelParameters'
import type { StudioCanvasNode } from '@/types/studio'
import { buildCanvasGenerationRequest } from './canvasGeneration'
import { buildStudioCanvasGenerationQuote } from './studioCanvasGenerationQuote'
import { studioCanvasImageParameters, studioCanvasVideoParameters } from './studioCanvasGenerationParameters'
import { canvasModelParameterErrors } from './modelParameterSchema'

const minimaxSchema: ModelParameter[] = [
  { name: 'prompt', label: 'Prompt', type: 'string', required: true },
  { name: 'size', label: 'Size', type: 'string', description: '宽×高，或 Auto。'.repeat(30) },
  { name: 'aspect_ratio', label: 'Aspect ratio', type: 'string', description: '宽高比例，例如 16:9。'.repeat(30) },
  { name: 'area', label: 'Area', type: 'string', choices: ['1K', '2K', '4K'] },
  { name: 'output_format', label: 'Output format', type: 'string', choices: ['jpeg', 'png', 'webp'] },
  { name: 'response_format', label: 'Response format', type: 'string', choices: ['url', 'b64_json'] },
  { name: 'output_compression', label: 'Output compression', type: 'number', minimum: 0, maximum: 100, step: 1 },
  { name: 'aigc_watermark', label: 'AIGC watermark', type: 'boolean', choices: ['true', 'false'] },
  { name: 'disable_prompt_enhanced', label: 'Disable prompt enhanced', type: 'boolean', choices: ['true', 'false'] },
  { name: 'n', label: 'N', type: 'number' },
]

function minimaxModel(overrides: Partial<UserModelListItem> = {}): UserModelListItem {
  return {
    id: 1,
    modelCode: 'minimax-image-h3-highspeed',
    modelName: 'Minimax-Image-H3-Highspeed',
    modelType: 'image',
    capabilityCode: 'text_to_image',
    generateMode: 'text_to_image',
    parameterSchema: minimaxSchema,
    parameterRules: [],
    capability: {
      sizeOptions: ['1K', '2K', '4K'],
      aspectRatioOptions: ['16:9', '1:1'],
      defaultSize: '2K',
      defaultAspectRatio: '1:1',
    },
    defaultSizeCode: '2K',
    defaultAspectRatio: '1:1',
    defaultOutputCount: 1,
    maxOutputCount: 10,
    ...overrides,
  }
}

function imageNode(modelParameters: Record<string, unknown>): StudioCanvasNode {
  return {
    id: 'image-node',
    position: { x: 0, y: 0 },
    data: {
      kind: 'image',
      title: '图片节点',
      prompt: '一只猫',
      model: 'minimax-image-h3-highspeed',
      modelName: 'Minimax-Image-H3-Highspeed',
      // Legacy controls may still exist in old drafts; schema mode must ignore them.
      generationOptions: { aspectRatio: '1:1', quality: '2K', count: 2, modelParameters },
    },
  } as unknown as StudioCanvasNode
}

describe('canvas schema generation parameter mapping', () => {
  it('preserves area, aspectRatio and output fields in quote and submit payloads without inventing size', () => {
    const model = minimaxModel()
    const node = imageNode({
      area: '1K',
      aspect_ratio: '16:9',
      output_format: 'png',
      response_format: 'url',
      aigc_watermark: true,
      disable_prompt_enhanced: false,
    })
    const settings = studioCanvasImageParameters(node, model)
    expect(settings.size).toBeUndefined()
    expect(settings.expectedImageCount).toBe(1)
    expect(settings.aspectRatio).toBe('16:9')
    expect(settings.schemaParameters).toMatchObject({
      area: '1K',
      output_format: 'png',
      response_format: 'url',
      aigc_watermark: true,
      disable_prompt_enhanced: false,
    })

    const submit = buildCanvasGenerationRequest({
      kind: 'image',
      projectId: '1',
      workspaceId: '2',
      clientRequestId: 'schema-submit',
      prompt: '一只猫',
      node,
      model,
      references: [],
    })
    expect(submit).not.toHaveProperty('size')
    expect(submit.parameters).toMatchObject({
      area: '1K',
      aspectRatio: '16:9',
      output_format: 'png',
      response_format: 'url',
      aigc_watermark: true,
      disable_prompt_enhanced: false,
    })
    expect(submit.parameters).not.toHaveProperty('aspect_ratio')
    expect(submit.parameters).not.toHaveProperty('size')
    expect(submit.parameters).not.toHaveProperty('resolution')
    expect(submit.parameters).not.toHaveProperty('quality')
    expect(JSON.stringify(submit)).not.toMatch(/"size"\s*:\s*"(?:1K|2K|4K)"/i)

    const quote = buildStudioCanvasGenerationQuote({
      kind: 'image',
      node,
      model,
      prompt: '一只猫',
      snapshot: {
        projectId: '1',
        workspaceId: '2',
        nodes: [node],
        resource: () => undefined,
        version: () => undefined,
      },
    })
    expect(quote).not.toHaveProperty('size')
    expect(quote.parameters).toMatchObject({
      area: '1K',
      aspectRatio: '16:9',
      output_format: 'png',
    })
    expect(JSON.stringify(quote)).not.toMatch(/"size"\s*:\s*"(?:1K|2K|4K)"/i)
  })

  it('maps only schema size to the request size and leaves other fields raw', () => {
    const model = minimaxModel()
    const node = imageNode({ size: '1024x768', area: '1K', aspect_ratio: '16:9', output_format: 'png' })
    const request = buildCanvasGenerationRequest({
      kind: 'image',
      projectId: '1',
      workspaceId: '2',
      clientRequestId: 'schema-size',
      prompt: '一只猫',
      node,
      model,
      references: [],
    })
    expect(request).toMatchObject({
      size: '1024x768',
      parameters: { area: '1K', aspectRatio: '16:9', output_format: 'png' },
    })
    expect(request.parameters).not.toHaveProperty('size')
  })

  it('never sends a stale protocol choice and keeps the hidden schema default in image requests', () => {
    const model = minimaxModel({
      parameterSchema: minimaxSchema.map((parameter) => parameter.name === 'response_format'
        ? { ...parameter, defaultValue: 'url', widget: 'hidden' }
        : parameter.name === 'aspect_ratio' ? { ...parameter, defaultValue: 'auto' }
        : parameter.name === 'output_format' ? { ...parameter, defaultValue: 'jpeg' }
        : parameter.name === 'output_compression' ? { ...parameter, defaultValue: 95 } : parameter),
      parameterRules: [{ match: 'all', conditions: [{ field: 'output_format', operator: 'eq', value: 'png' }], actions: [{ field: 'output_compression', operator: 'forbidden' }] }],
    })
    const settings = studioCanvasImageParameters(imageNode({ response_format: 'b64_json' }), model)
    expect(settings.aspectRatio).toBe('auto')
    expect(settings.schemaParameters).toMatchObject({ response_format: 'url', output_format: 'jpeg', output_compression: 95 })
    expect(settings.schemaParameters).not.toMatchObject({ response_format: 'b64_json' })

    const request = buildCanvasGenerationRequest({
      kind: 'image', projectId: '1', workspaceId: '2', clientRequestId: 'schema-hidden-protocol',
      prompt: '一只猫', node: imageNode({ response_format: 'b64_json' }), model, references: [],
    })
    expect(request.parameters).toMatchObject({ aspectRatio: 'auto', response_format: 'url', output_format: 'jpeg', output_compression: 95 })
    expect(JSON.stringify(request)).not.toContain('b64_json')

    const pngRequest = buildCanvasGenerationRequest({
      kind: 'image', projectId: '1', workspaceId: '2', clientRequestId: 'schema-hidden-protocol-png',
      prompt: '一只猫', node: imageNode({ output_format: 'png' }), model, references: [],
    })
    expect(pngRequest.parameters).toMatchObject({ response_format: 'url', output_format: 'png' })
    expect(pngRequest.parameters).not.toHaveProperty('output_compression')
  })

  it('keeps schema resolution and quality as parameters instead of turning them into size', () => {
    const model = minimaxModel({
      parameterSchema: [
        ...minimaxSchema,
        { name: 'resolution', label: 'Resolution', type: 'string' },
        { name: 'quality', label: 'Quality', type: 'string' },
      ],
    })
    const node = imageNode({ resolution: '2k', quality: 'high', area: '1K' })
    const request = buildCanvasGenerationRequest({
      kind: 'image',
      projectId: '1',
      workspaceId: '2',
      clientRequestId: 'schema-resolution-quality',
      prompt: '一只猫',
      node,
      model,
      references: [],
    })
    expect(request).not.toHaveProperty('size')
    expect(request.parameters).toMatchObject({ resolution: '2k', quality: 'high', area: '1K' })
    expect(JSON.stringify(request)).not.toMatch(/"size"\s*:/i)
  })

  it('keeps schema defaults for area and aspect ratio and leaves unbounded optional numbers to model defaults', () => {
    const model = minimaxModel({
      parameterSchema: minimaxSchema.map((parameter) => parameter.name === 'area'
        ? { ...parameter, defaultValue: '1K' }
        : parameter.name === 'aspect_ratio' ? { ...parameter, defaultValue: '16:9' } : parameter),
    })
    const node = imageNode({})
    const request = buildCanvasGenerationRequest({
      kind: 'image',
      projectId: '1',
      workspaceId: '2',
      clientRequestId: 'schema-default',
      prompt: '一只猫',
      node,
      model,
      references: [],
    }) as UserImageGenerationRequest
    expect(request.parameters).toMatchObject({ area: '1K', aspectRatio: '16:9' })
    expect(request.expectedImageCount).toBe(1)
    expect(canvasModelParameterErrors(model, { n: 3 })).toEqual({})
  })

  it('keeps parameters.n and mirrors it into expectedImageCount', () => {
    const model = minimaxModel({
      parameterSchema: minimaxSchema.map((parameter) => parameter.name === 'n'
        ? { ...parameter, minimum: 1, maximum: 10, step: 1 } : parameter),
      maxOutputCount: 10,
    })
    const node = imageNode({ area: '1K', n: 3 })
    expect(canvasModelParameterErrors(model, { area: '1K', n: 3 })).toEqual({})
    const request = buildCanvasGenerationRequest({
      kind: 'image',
      projectId: '1',
      workspaceId: '2',
      clientRequestId: 'schema-n',
      prompt: '一只猫',
      node,
      model,
      references: [],
    }) as UserImageGenerationRequest
    expect(request.expectedImageCount).toBe(3)
    expect(request.parameters).toMatchObject({ area: '1K', n: 3 })
    const quote = buildStudioCanvasGenerationQuote({
      kind: 'image',
      node,
      model,
      prompt: '一只猫',
      snapshot: { projectId: '1', workspaceId: '2', nodes: [node], resource: () => undefined, version: () => undefined },
    }) as UserImageGenerationRequest
    expect(quote.expectedImageCount).toBe(3)
    expect(quote.parameters).toMatchObject({ area: '1K', n: 3 })

    const limited = { ...model, maxOutputCount: 2 }
    expect(canvasModelParameterErrors(limited, { n: 3 })).toMatchObject({ n: '生成数量不能超过 2' })
    expect(studioCanvasImageParameters(node, limited).expectedImageCount).toBe(3)
    expect(studioCanvasImageParameters(node, limited).schemaParameters?.n).toBe(3)
  })

  it('blocks N=0 through validation and never silently clamps it to 1', () => {
    const model = minimaxModel()
    const node = imageNode({ n: 0 })
    expect(canvasModelParameterErrors(model, { n: 0 })).toMatchObject({ n: '生成数量必须大于 0' })
    const settings = studioCanvasImageParameters(node, model)
    expect(settings.expectedImageCount).toBe(0)
    expect(settings.schemaParameters?.n).toBe(0)
  })

  it('keeps visual video widget values in the existing video request mapping without duplicate fields', () => {
    const videoSchema: ModelParameter[] = [
      { name: 'ratio', label: 'Ratio', type: 'string', widget: 'aspect-ratio', defaultValue: 'adaptive', choices: ['16:9', '9:16', 'adaptive'] },
      { name: 'duration', label: 'Duration', type: 'integer', widget: 'duration-slider', defaultValue: 8, choices: [-1, 5, 8] },
      { name: 'generate_audio_switch', label: 'Generate audio', type: 'boolean', widget: 'audio-toggle', defaultValue: false },
      { name: 'resolution', label: 'Resolution', type: 'string', widget: 'choice-tiles', defaultValue: '1080p', choices: ['480p', '720p', '1080p', '4k'] },
      { name: 'output_format', label: 'Output format', type: 'string', widget: 'choice-tiles', defaultValue: 'mp4', choices: ['mp4'] },
      { name: 'return_last_frame', label: 'Return last frame', type: 'boolean', widget: 'choice-tiles', defaultValue: true },
    ]
    const model = minimaxModel({
      modelCode: 'visual-video-model',
      modelName: 'Visual Video',
      modelType: 'video',
      capabilityCode: 'text_to_video',
      generateMode: 'text_to_video',
      parameterSchema: videoSchema,
      capability: {
        durationOptions: [3, 6], defaultDurationSeconds: 3,
        sizeOptions: ['720p'], defaultSize: '2K', defaultAspectRatio: '2:1',
      },
      defaultDurationSeconds: 3, defaultSizeCode: '2K', defaultAspectRatio: '2:1',
    })
    const node = {
      id: 'video-node',
      position: { x: 0, y: 0 },
      data: {
        kind: 'video',
        title: '视频节点',
        prompt: '一只猫',
        model: model.modelCode,
        generationOptions: { modelParameters: {
          ratio: '9:16', duration: -1, generate_audio_switch: true,
          resolution: '1080p', output_format: 'mp4', return_last_frame: false,
        } },
      },
    } as unknown as StudioCanvasNode
    const settings = studioCanvasVideoParameters(node, '一只猫', model)
    expect(settings.aspectRatio).toBe('9:16')
    expect(settings.durationSeconds).toBe(-1)
    expect(settings.audio).toBe(true)
    expect(settings.parameters).toEqual({ resolution: '1080p', output_format: 'mp4', return_last_frame: false })
    for (const mapped of ['ratio', 'aspect_ratio', 'duration', 'audio', 'generate_audio_switch']) {
      expect(settings.parameters).not.toHaveProperty(mapped)
    }
    const request = buildCanvasGenerationRequest({
      kind: 'video', projectId: '1', workspaceId: '2', clientRequestId: 'schema-video', prompt: '一只猫', node, model, references: [],
    }) as UserVideoGenerationRequest
    expect(request).toMatchObject({ aspectRatio: '9:16', durationSeconds: -1, audio: true })
    expect(request.parameters).toEqual({ resolution: '1080p', output_format: 'mp4', return_last_frame: false })

    const defaultsNode = { ...node, data: { ...node.data, generationOptions: { modelParameters: {} } } } as StudioCanvasNode
    const defaults = studioCanvasVideoParameters(defaultsNode, '一只猫', model)
    expect(defaults.aspectRatio).toBe('adaptive')
    expect(defaults.durationSeconds).toBe(8)
    expect(defaults.audio).toBe(false)
    expect(defaults.parameters).toEqual({ resolution: '1080p', output_format: 'mp4', return_last_frame: true })

    const noAutoModel = minimaxModel({
      ...model,
      parameterSchema: videoSchema.map((field) => field.name === 'duration' ? { ...field, choices: [5, 8], defaultValue: 5 } : field),
    })
    const legacyAutoNode = { ...node, data: { ...node.data, generationOptions: { modelParameters: { duration: -1 } } } } as StudioCanvasNode
    expect(studioCanvasVideoParameters(legacyAutoNode, '一只猫', noAutoModel).durationSeconds).toBe(-1)
  })

  it('keeps hidden video generation_mode defaults in quote and submit payloads', () => {
    const model = minimaxModel({
      modelCode: 'hy-video-v1.5',
      modelName: 'Hy-Video-v1.5',
      modelType: 'video',
      capabilityCode: 'wand_hunyuan_video_generation',
      generateMode: 'text_to_video',
      parameterSchema: [
        { name: 'generation_mode', label: 'Generation mode', type: 'string', required: true, defaultValue: 'text_to_video', choices: ['text_to_video', 'image_to_video'] },
        { name: 'ratio', label: '画面比例', type: 'string', widget: 'aspect-ratio', choices: ['16:9', '9:16'], defaultValue: '16:9' },
        { name: 'duration', label: '时长', type: 'number', widget: 'duration-slider', choices: [5], defaultValue: 5 },
        { name: 'resolution', label: '分辨率', type: 'string', widget: 'choice-tiles', choices: ['720p'], defaultValue: '720p' },
      ],
      parameterRules: [],
    })
    const node = {
      id: 'hy-video-node',
      position: { x: 0, y: 0 },
      data: {
        kind: 'video',
        title: 'Hy-Video-v1.5',
        prompt: '一只猫',
        model: model.modelCode,
        generationOptions: { modelParameters: { generation_mode: 'image_to_video', ratio: '9:16', resolution: '720p' } },
      },
    } as unknown as StudioCanvasNode
    const settings = studioCanvasVideoParameters(node, '一只猫', model)
    expect(settings.aspectRatio).toBe('9:16')
    expect(settings.durationSeconds).toBe(5)
    expect(settings.parameters).toMatchObject({ generation_mode: 'text_to_video', resolution: '720p' })
    expect(JSON.stringify(settings.parameters)).not.toContain('image_to_video')

    const request = buildCanvasGenerationRequest({
      kind: 'video', projectId: '1', workspaceId: '2', clientRequestId: 'hidden-video-mode', prompt: '一只猫', node, model, references: [],
    }) as UserVideoGenerationRequest
    expect(request.parameters).toMatchObject({ generation_mode: 'text_to_video', resolution: '720p' })
    expect(JSON.stringify(request)).not.toContain('"generation_mode":"image_to_video"')

    const quote = buildStudioCanvasGenerationQuote({
      kind: 'video', node, model, prompt: '一只猫',
      snapshot: { projectId: '1', workspaceId: '2', nodes: [node], resource: () => undefined, version: () => undefined },
    })
    expect(quote.parameters).toMatchObject({ generation_mode: 'text_to_video', resolution: '720p' })
  })
})
