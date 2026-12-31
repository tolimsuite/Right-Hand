import { describe, expect, it } from 'vitest'
import type { UserModelListItem } from '~/types/business-api'
import type { CanvasResource } from '~/types/canvas-api'
import type { ModelParameter } from '~/types/modelParameters'
import type { StudioCanvasNode, StudioComposerRef, StudioFlowEdge } from '~/types/studio'
import type { UserVideoGenerationRequest } from '~/types/generation-api'
import {
  canvasOrdinaryVideoModels,
  canvasVideoCapabilityChoices,
  canvasVideoCapabilityRequestCode,
  canvasVideoInfersImageToVideo,
  resolveCanvasVideoCapability,
} from './canvasGenerationModels'
import { canvasVideoNodeLinks, canvasVideoLinkedRefs } from './canvasVideoLinkedNodes'
import { buildStudioCanvasGenerationQuote } from './studioCanvasGenerationQuote'

const happyWanSchema: ModelParameter[] = [
  { name: 'prompt', label: '提示词', type: 'string', required: true, widget: 'textarea' },
  { name: 'duration', label: '时长', type: 'integer', required: false, defaultValue: 5, minimum: 1, maximum: 45, step: 1, widget: 'duration-slider' },
  { name: 'resolution', label: '分辨率', type: 'string', required: false, defaultValue: '480p', choices: ['480p', '720p', '1080p'], widget: 'choice-tiles' },
  { name: 'ratio', label: '画面比例', type: 'string', required: false, defaultValue: '16:9', choices: ['16:9', '9:16', '1:1', '4:3'], widget: 'aspect-ratio' },
  { name: 'first_frame', label: '首帧图片地址', type: 'string', required: false, widget: 'image' },
  { name: 'last_frame', label: '尾帧图片地址', type: 'string', required: false, widget: 'image' },
  { name: 'generate_audio', label: '生成音频', type: 'boolean', required: false, defaultValue: true, choices: [true, false], widget: 'audio-toggle' },
  { name: 'watermark', label: '水印', type: 'boolean', required: false, defaultValue: false, choices: [true, false], widget: 'choice-tiles' },
]

/** Same capability shape /user/model/list returns for custom-model-happywan-prime. */
function happyWanPrime(): UserModelListItem {
  return {
    id: 11,
    modelCode: 'custom-model-happywan-prime',
    modelName: 'HappyWan Prime 视频模型',
    modelType: 'video',
    capabilityCode: 'video_generation',
    generateMode: 'text_to_video',
    inputRequirement: 'text_only',
    supportsImageInput: true,
    supportsFirstFrame: false,
    supportsLastFrame: false,
    parameterSchema: happyWanSchema,
    parameterRules: [],
    capability: { maxReferenceImages: 999, maxReferenceAudios: 0, supportsAudio: true, defaultDurationSeconds: 5, defaultSize: '1080P', defaultAspectRatio: '16:9' },
    availableCapabilities: [{
      code: 'video_generation',
      label: 'Video generation',
      generateMode: 'text_to_video',
      parameterSchema: happyWanSchema,
      parameterRules: [],
      presentation: { supportsTextInput: true, maxOutputCount: 1, supportsImageInput: true },
    }],
  } as unknown as UserModelListItem
}

function videoNode(overrides: Partial<StudioCanvasNode['data']> = {}): StudioCanvasNode {
  return {
    id: 'video-node',
    position: { x: 0, y: 0 },
    data: {
      kind: 'video', title: '视频1', prompt: '镜头缓慢推近', model: 'custom-model-happywan-prime',
      generationOptions: {}, composerRefs: [], ...overrides,
    },
  } as unknown as StudioCanvasNode
}

describe('canvas video image input inference for generic video capabilities', () => {
  it('fills image_to_video for a single text_to_video capability whose schema declares first_frame', () => {
    const raw = happyWanPrime()
    expect(canvasVideoInfersImageToVideo(raw)).toBe(true)
    const normalized = canvasOrdinaryVideoModels([raw])[0]
    expect(canvasVideoCapabilityChoices(normalized).map(choice => [choice.code, choice.label])).toEqual([
      ['text_to_video', '文生视频'],
      ['image_to_video', '图生视频'],
    ])
    expect(canvasVideoCapabilityChoices(normalized)[1]?.requestCapabilityCode).toBe('video_generation')
    expect(canvasVideoCapabilityRequestCode(normalized, 'image_to_video')).toBe('video_generation')
    expect(canvasVideoCapabilityChoices(raw).map(choice => choice.code)).toEqual(['text_to_video', 'image_to_video'])
  })

  it('resolves image_to_video only when an image reference is available', () => {
    const model = canvasOrdinaryVideoModels([happyWanPrime()])[0]
    const draft = videoNode()
    expect(resolveCanvasVideoCapability({ node: draft, model, links: { imageCount: 0, videoCount: 0 } })).toBe('text_to_video')
    expect(resolveCanvasVideoCapability({ node: draft, model, links: { imageCount: 1, videoCount: 0 } })).toBe('image_to_video')
    // A stored text-only selection re-resolves once image material is attached.
    const storedText = videoNode({ generationOptions: { videoCapability: 'text_to_video' } })
    expect(resolveCanvasVideoCapability({ node: storedText, model, links: { imageCount: 1, videoCount: 0 } })).toBe('image_to_video')
    // Explicit image_to_video persists after reload.
    const storedImage = videoNode({ generationOptions: { videoCapability: 'image_to_video' } })
    expect(resolveCanvasVideoCapability({ node: storedImage, model, links: { imageCount: 1, videoCount: 0 } })).toBe('image_to_video')
  })

  it('does not invent image_to_video for content-array models without first-frame schema', () => {
    const model = {
      id: 12, modelCode: 'minimax-video-h3', modelName: 'MiniMax H3', modelType: 'video',
      capabilityCode: 'wand_minimax_video_v2_generation', generateMode: 'text_to_video', supportsImageInput: true,
      parameterSchema: [
        { name: 'prompt', type: 'string' },
        { name: 'content', type: 'array', widget: 'image' },
      ],
      parameterRules: [],
      availableCapabilities: [{ code: 'wand_minimax_video_v2_generation', generateMode: 'text_to_video', presentation: {} }],
    } as unknown as UserModelListItem
    expect(canvasVideoInfersImageToVideo(model)).toBe(false)
    expect(canvasVideoCapabilityChoices(canvasOrdinaryVideoModels([model])[0]).map(choice => choice.code)).toEqual(['text_to_video'])
  })

  it('quotes HappyWan Prime image references with the real video_generation capability and FIRST_FRAME role', () => {
    const image: StudioCanvasNode = {
      id: 'image-1', position: { x: 0, y: 0 },
      data: { kind: 'image', title: '图片1', mediaUrl: 'https://files.test/ref.png', canvasPrimaryResourceId: '93' },
    } as unknown as StudioCanvasNode
    const ref: StudioComposerRef = {
      id: 'node:image-1', kind: 'node', nodeId: 'image-1', title: '图片1', mediaKind: 'image',
      previewUrl: 'https://files.test/ref.png', channel: 'attachment', sourceKey: 'node:image-1',
    }
    const node = videoNode({ composerRefs: [ref] })
    const model = canvasOrdinaryVideoModels([happyWanPrime()])[0]
    expect(canvasVideoNodeLinks(canvasVideoLinkedRefs({ node, nodes: [image, node] }))).toEqual({ imageCount: 1, videoCount: 0 })
    const resources = new Map<string, CanvasResource>([
      ['93', { resourceId: '93', mediaType: 'IMAGE', resourceUrl: 'https://files.test/ref.png' } as CanvasResource],
    ])
    const request = buildStudioCanvasGenerationQuote({
      kind: 'video', node, model, prompt: node.data.prompt,
      snapshot: { projectId: '1', workspaceId: '2', nodes: [image, node], resource: id => resources.get(id), version: () => undefined },
    }) as UserVideoGenerationRequest
    expect(request).toMatchObject({
      modelName: 'custom-model-happywan-prime',
      capabilityCode: 'video_generation',
      durationSeconds: 5,
      aspectRatio: '16:9',
      audio: true,
      parameters: { resolution: '480p', watermark: false },
    })
    expect(request.references).toEqual([{ resourceId: '93', mention: '图片1', role: 'FIRST_FRAME' }])
  })

  it('resolves edge-connected image nodes for quote refs and preparation', () => {
    const image: StudioCanvasNode = {
      id: 'image-edge', position: { x: 0, y: 0 },
      data: { kind: 'image', title: '图片1', mediaUrl: 'https://files.test/edge.png', canvasPrimaryResourceId: '94' },
    } as unknown as StudioCanvasNode
    const node = videoNode()
    const edge = { id: 'edge-1', source: 'image-edge', target: 'video-node', data: { kind: 'reference' } } as unknown as StudioFlowEdge
    const linked = canvasVideoLinkedRefs({ node, nodes: [image, node], edges: [edge] })
    expect(canvasVideoNodeLinks(linked)).toEqual({ imageCount: 1, videoCount: 0 })
    const model = canvasOrdinaryVideoModels([happyWanPrime()])[0]
    expect(resolveCanvasVideoCapability({ node, model, links: canvasVideoNodeLinks(linked) })).toBe('image_to_video')
    const resources = new Map<string, CanvasResource>([
      ['94', { resourceId: '94', mediaType: 'IMAGE', resourceUrl: 'https://files.test/edge.png' } as CanvasResource],
    ])
    const snapshot = { projectId: '1', workspaceId: '2', nodes: [image, node], edges: [edge], resource: (id: string) => resources.get(id), version: () => undefined }
    const request = buildStudioCanvasGenerationQuote({ kind: 'video', node, model, prompt: node.data.prompt, snapshot }) as UserVideoGenerationRequest
    expect(request.capabilityCode).toBe('video_generation')
    expect(request.references).toEqual([{ resourceId: '94', mention: '图片1', role: 'FIRST_FRAME' }])

    const missing = buildStudioCanvasGenerationQuote.bind(null, {
      kind: 'video', node, model, prompt: node.data.prompt,
      snapshot: { ...snapshot, resource: () => undefined },
    })
    expect(missing).toThrow('引用「图片1」尚未准备好，请先补齐引用后报价')
  })
})
