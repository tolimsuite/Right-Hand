import { describe, expect, it } from 'vitest'
import type { UserModelListItem } from '@/types/business-api'
import type { ModelParameter } from '@/types/modelParameters'
import type { StudioCanvasNode } from '@/types/studio'
import { buildStudioStoryboardVideoSubmission } from './studioComposerSubmission'

const schema: ModelParameter[] = [
  { name: 'prompt', label: 'Prompt', type: 'string' },
  { name: 'duration', label: 'Duration', type: 'number', defaultValue: 5, minimum: 1, maximum: 10 },
  { name: 'aspect_ratio', label: 'Aspect ratio', type: 'string', defaultValue: '16:9' },
  { name: 'resolution', label: 'Resolution', type: 'string', defaultValue: '720p' },
  { name: 'generate_audio_switch', label: 'Audio', type: 'boolean', defaultValue: true },
  { name: 'seed', label: 'Seed', type: 'number' },
  { name: 'settings', label: 'Settings', type: 'object', properties: [
    { name: 'resolution', label: 'Resolution', type: 'string' },
    { name: 'duration', label: 'Duration', type: 'number' },
    { name: 'audio', label: 'Audio', type: 'string' },
  ] },
  { name: 'options', label: 'Options', type: 'object', properties: [
    { name: 'watermark_info', label: 'Watermark', type: 'object', properties: [{ name: 'enabled', label: 'Enabled', type: 'boolean' }] },
  ] },
]

const model = {
  id: 7, modelCode: 'video-old-interface-model', modelName: 'Video old interface', modelType: 'video',
  capabilityCode: 'wand_kling_text_to_video', generateMode: 'text_to_video', parameterSchema: schema, parameterRules: [],
  capability: { supportsDuration: true, supportsAudio: true, defaultDurationSeconds: 5 },
  defaultDurationSeconds: 5, defaultAspectRatio: '16:9', defaultSizeCode: '720p', defaultOutputCount: 1, maxOutputCount: 1,
} as unknown as UserModelListItem

const node = (modelParameters: Record<string, unknown>) => ({
  id: 'video-node', position: { x: 0, y: 0 },
  data: { kind: 'video', title: '视频节点', prompt: 'a cat', model: model.modelCode, generationOptions: { modelParameters } },
}) as unknown as StudioCanvasNode

describe('old storyboard video interface keeps schema extension parameters', () => {
  it('maps core fields and forwards settings/options/seed without renaming or dropping them', () => {
    const submission = buildStudioStoryboardVideoSubmission({
      node: node({
        duration: 6, aspect_ratio: '9:16', resolution: '1080p', generate_audio_switch: false,
        seed: 42,
        settings: { resolution: '1080p', duration: 6, audio: 'native' },
        options: { watermark_info: { enabled: false } },
      }),
      model, storyboardId: 11, prompt: 'a cat walks', creationMode: 'multi', needsImage: false,
    })
    expect(submission.body.durationSeconds).toBe(6)
    expect(submission.body.aspectRatio).toBe('9:16')
    expect(submission.body.resolution).toBe('1080p')
    expect(submission.body.generateAudio).toBe(false)
    expect(submission.body.modelParameters).toEqual({
      duration: 6, aspect_ratio: '9:16', resolution: '1080p', generate_audio_switch: false, seed: 42,
      settings: { resolution: '1080p', duration: 6, audio: 'native' },
      options: { watermark_info: { enabled: false } },
    })
  })

  it('keeps the same extension map for image and grid storyboard directions', () => {
    const input = { node: node({ duration: 5, seed: 7, settings: { resolution: '720p' } }), model, storyboardId: 11, prompt: 'a cat', needsImage: true, storyboardImageUrl: 'https://example.test/frame.png' }
    const image = buildStudioStoryboardVideoSubmission({ ...input, creationMode: 'image' })
    const grid = buildStudioStoryboardVideoSubmission({ ...input, creationMode: 'auto_grid', needsImage: false })
    expect(image.kind).toBe('image')
    expect(grid.kind).toBe('grid')
    for (const submission of [image, grid]) {
      expect(submission.body.modelParameters).toMatchObject({ seed: 7, settings: { resolution: '720p' } })
    }
  })

  it('does not invent modelParameters for models without a declared schema', () => {
    const legacy = { ...model, parameterSchema: [], parameterRules: [] } as unknown as UserModelListItem
    const submission = buildStudioStoryboardVideoSubmission({ node: node({}), model: legacy, storyboardId: 11, prompt: 'a cat', creationMode: 'multi', needsImage: false })
    expect('modelParameters' in submission.body).toBe(false)
  })
})