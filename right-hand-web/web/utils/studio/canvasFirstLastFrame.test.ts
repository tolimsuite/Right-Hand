import { describe, expect, it } from 'vitest'
import type { UserModelListItem } from '@/types/business-api'
import type { CanvasResource } from '@/types/canvas-api'
import type { ModelParameter, ModelParameterRule } from '@/types/modelParameters'
import type { StudioCanvasNode, StudioComposerRef } from '@/types/studio'
import type { UserGenerationReference, UserVideoGenerationRequest } from '@/types/generation-api'
import { modelForCapability } from '@/utils/modelCapability'
import {
  canvasOrdinaryVideoModels, canvasVideoCapabilityChoices, canvasVideoCapabilityRequestCode,
  canvasVideoUsesLastFrame, resolveCanvasVideoCapability
} from './canvasGenerationModels'
import { prepareCanvasVideoGenerationReferences } from './canvasGeneration'
import { buildStudioCanvasGenerationQuote } from './studioCanvasGenerationQuote'
import { buildStudioCanvasLiveQuote } from './studioCanvasLiveQuote'

const frameSchema: ModelParameter[] = [
  { name: 'prompt', label: '提示词', type: 'string', required: true },
  { name: 'first_frame_img', label: '首帧图片', type: 'string', required: true, widget: 'image' },
  { name: 'last_frame_img', label: '尾帧图片', type: 'string', required: true, widget: 'image' },
  { name: 'duration', label: '时长', type: 'number', required: true, choices: [5, 8, 10], defaultValue: 5, widget: 'duration-slider' },
  { name: 'quality', label: '画质', type: 'string', required: true, choices: ['360p', '540p', '720p', '1080p'], defaultValue: '720p', widget: 'choice-tiles' },
  { name: 'seed', label: '随机种子', type: 'number', minimum: 0, maximum: 2147483647, step: 1 },
  { name: 'generate_audio_switch', label: '生成音频', type: 'boolean', choices: ['true', 'false'], defaultValue: false, widget: 'audio-toggle' },
]
const frameRules: ModelParameterRule[] = [{
  match: 'all', label: '1080p 清晰度不支持 10 秒时长',
  conditions: [{ field: 'quality', operator: 'eq', value: '1080p' }],
  actions: [{ field: 'duration', operator: 'choices', value: [5, 8] }],
}]

/** Same capability shape /user/model/list returns for pixverse-video-v5.6. */
function pixverseModel(): UserModelListItem {
  const availability = [
    ['wand_pixverse_text_to_video', 'text_to_video'],
    ['wand_pixverse_image_to_video', 'image_to_video'],
    ['wand_pixverse_start_end_to_video', 'first_last_frame_to_video'],
    ['wand_pixverse_reference_to_video', 'reference_to_video'],
  ].map(([code, generateMode]) => ({
    code, generateMode, label: `Video API: ${code}`,
    parameterSchema: frameSchema, parameterRules: frameRules,
    presentation: { supportsTextInput: true, maxOutputCount: 1 },
  }))
  return {
    id: 1, modelCode: 'pixverse-video-v5.6', modelName: 'Pixverse-Video-v5.6', modelType: 'video',
    capabilityCode: 'wand_pixverse_text_to_video', generateMode: 'text_to_video',
    parameterSchema: frameSchema, parameterRules: frameRules, availableCapabilities: availability,
  } as unknown as UserModelListItem
}

function imageNode(id: string, title: string, resourceId: string): StudioCanvasNode {
  return { id, position: { x: 0, y: 0 }, data: { kind: 'image', title, canvasPrimaryResourceId: resourceId } } as unknown as StudioCanvasNode
}
function imageRef(nodeId: string, title: string, previewUrl: string): StudioComposerRef {
  return { id: `node:${nodeId}:ref`, kind: 'node', nodeId, title, mediaKind: 'image', previewUrl,
    channel: 'attachment', sourceKey: `node:${nodeId}` }
}
function videoNode(refs: StudioComposerRef[]): StudioCanvasNode {
  return {
    id: 'video-node', position: { x: 0, y: 0 },
    data: {
      kind: 'video', title: '首尾帧视频', prompt: '从白天客厅平稳过渡到夜晚卧室', model: 'pixverse-video-v5.6',
      generationOptions: { videoCapability: 'start_end_to_video',
        modelParameters: { duration: 8, quality: '540p', generate_audio_switch: true } },
      composerRefs: refs,
    },
  } as unknown as StudioCanvasNode
}

function quoteFixture() {
  const first = imageNode('image-first', '白天客厅', '93')
  const last = imageNode('image-last', '夜晚卧室', '94')
  const refs = [
    imageRef('image-first', '白天客厅', 'https://files.test/first.png'),
    imageRef('image-last', '夜晚卧室', 'https://files.test/last.png'),
  ]
  const node = videoNode(refs)
  const resources = new Map<string, CanvasResource>([
    ['93', { resourceId: '93', mediaType: 'IMAGE', resourceUrl: 'https://files.test/first.png' }],
    ['94', { resourceId: '94', mediaType: 'IMAGE', resourceUrl: 'https://files.test/last.png' }],
  ])
  return {
    first, last, node,
    snapshot: {
      projectId: '7', workspaceId: '8', nodes: [first, last, node],
      resource: (id: string) => resources.get(id), version: () => undefined,
    },
  }
}

describe('canvas first/last-frame generation', () => {
  it('keeps the canonical canvas mode but sends the real model capability code', () => {
    const raw = pixverseModel()
    const normalized = canvasOrdinaryVideoModels([raw])[0]
    expect(canvasVideoCapabilityChoices(normalized).map((choice) => choice.code)).toEqual([
      'text_to_video', 'image_to_video', 'start_end_to_video', 'reference_to_video',
    ])
    expect(canvasVideoCapabilityRequestCode(raw, 'start_end_to_video')).toBe('wand_pixverse_start_end_to_video')
    expect(canvasVideoCapabilityRequestCode(normalized, 'start_end_to_video')).toBe('wand_pixverse_start_end_to_video')
    expect(canvasVideoCapabilityRequestCode(modelForCapability(normalized, 'start_end_to_video'), 'start_end_to_video'))
      .toBe('wand_pixverse_start_end_to_video')
    // Modes already resolvable through a unique generateMode keep their existing canonical payload.
    expect(canvasVideoCapabilityRequestCode(normalized, 'text_to_video')).toBe('text_to_video')
    expect(canvasVideoUsesLastFrame('start_end_to_video')).toBe(true)
    expect(canvasVideoUsesLastFrame('image_to_video')).toBe(false)
  })

  it('quotes FLF with the model capability code and FIRST_FRAME / LAST_FRAME references', () => {
    const { node, snapshot } = quoteFixture()
    const model = canvasOrdinaryVideoModels([pixverseModel()])[0]
    expect(resolveCanvasVideoCapability({ node, model, links: { imageCount: 2, videoCount: 0 } }))
      .toBe('start_end_to_video')
    const request = buildStudioCanvasGenerationQuote({
      kind: 'video', node, model, prompt: node.data.prompt, snapshot,
    }) as UserVideoGenerationRequest
    expect(request.capabilityCode).toBe('wand_pixverse_start_end_to_video')
    expect(request.references?.map((reference) => [reference.resourceId, reference.role])).toEqual([
      ['93', 'FIRST_FRAME'], ['94', 'LAST_FRAME'],
    ])
    expect(request).toMatchObject({
      modelName: 'pixverse-video-v5.6', durationSeconds: 8, audio: true, parameters: { quality: '540p' },
    })
  })

  it('maps the second image to LAST_FRAME only in FLF mode', () => {
    const model = canvasOrdinaryVideoModels([pixverseModel()])[0]
    const candidates = [
      { resourceId: '93', title: '首帧', mediaType: 'IMAGE' as const },
      { resourceId: '94', title: '尾帧', mediaType: 'IMAGE' as const },
    ]
    const frameRefs: UserGenerationReference[] = [
      { resourceId: '93', mention: 'first', role: 'REFERENCE' },
      { resourceId: '94', mention: 'last', role: 'REFERENCE' },
    ]
    prepareCanvasVideoGenerationReferences('start_end_to_video', model, frameRefs, candidates)
    expect(frameRefs.map((reference) => reference.role)).toEqual(['FIRST_FRAME', 'LAST_FRAME'])

    const imageRefs: UserGenerationReference[] = [
      { resourceId: '93', mention: 'first', role: 'REFERENCE' },
      { resourceId: '94', mention: 'last', role: 'REFERENCE' },
    ]
    prepareCanvasVideoGenerationReferences('image_to_video', model, imageRefs, candidates)
    expect(imageRefs.map((reference) => reference.role)).toEqual(['FIRST_FRAME', 'REFERENCE'])
  })

  it('includes the real capability code and last frame in the non-canvas live quote', () => {
    const { node } = quoteFixture()
    const model = canvasOrdinaryVideoModels([pixverseModel()])[0]
    const quote = buildStudioCanvasLiveQuote({
      node, modelCode: model.modelCode, model, prompt: node.data.prompt,
    })
    expect(quote?.payload).toMatchObject({
      capabilityCode: 'wand_pixverse_start_end_to_video',
      imageUrl: 'https://files.test/first.png',
      options: { lastFrameImageUrl: 'https://files.test/last.png' },
    })
    expect(quote?.payload.options).not.toHaveProperty('referenceImages')
  })
})
