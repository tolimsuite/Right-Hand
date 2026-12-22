import { describe, expect, it } from 'vitest'
import type { UserModelListItem } from '~/types/business-api'
import type { ModelParameter, ModelParameterRule } from '~/types/modelParameters'
import {
  modelForCapability,
  parseModelCapability,
  parseVideoQualityOptions,
  resolveModelAspectRatioOptions,
  resolveModelSizeOptions,
  resolveModelSupportsAudio
} from './modelCapability'

function field(name: string, type: ModelParameter['type'], extra: Partial<ModelParameter> = {}): ModelParameter {
  return { name, label: name, type, ...extra }
}

function rule(
  conditions: ModelParameterRule['conditions'],
  actions: ModelParameterRule['actions']
): ModelParameterRule {
  return { match: 'all', conditions, actions }
}

function model(overrides: Partial<UserModelListItem> = {}): UserModelListItem {
  return {
    id: 1,
    modelCode: 'test-model',
    modelName: 'Test Model',
    modelType: 'image',
    ...overrides
  }
}

describe('schema-projected capability snapshot', () => {
  it('seedream-image-v5.5 derives no fake ratio, size, duration or audio from legacy capability', () => {
    const schema = [
      field('prompt', 'string', { required: true }),
      field('size', 'string'),
      field('background', 'string', { choices: ['transparent', 'opaque', 'auto'] }),
      field('output_format', 'string', { choices: ['png', 'jpeg'] }),
      field('watermark', 'boolean', { choices: ['true', 'false'] })
    ]
    const item = model({
      modelCode: 'seedream-image-v5.5',
      parameterSchema: schema,
      capability: {
        aspectRatioOptions: ['16:9', '9:16', '1:1'],
        sizeOptions: ['1k', '2k', '4k'],
        durationOptions: [5, 10],
        defaultAspectRatio: '16:9',
        defaultSize: '2k',
        defaultDurationSeconds: 10,
        supportsAudio: true
      } as UserModelListItem['capability'],
      defaultAspectRatio: '16:9',
      defaultSizeCode: '2K',
      defaultDurationSeconds: 10,
      supportsDuration: true
    })

    const snapshot = parseModelCapability(item)
    expect(snapshot.aspectRatioOptions).toEqual([])
    expect(snapshot.defaultAspectRatio).toBe('')
    expect(snapshot.sizeOptions).toEqual([])
    expect(snapshot.defaultSize).toBe('')
    expect(snapshot.durationOptions).toEqual([])
    expect(snapshot.defaultDurationSeconds).toBe(0)
    expect(snapshot.supportsDuration).toBe(false)
    expect(snapshot.supportsAudio).toBe(false)
    expect(snapshot.audioOptions).toBeUndefined()
    expect(snapshot.maxOutputCount).toBe(1)
    expect(snapshot.defaultOutputCount).toBe(1)
    expect(snapshot.countOptions).toBeUndefined()
    expect(JSON.stringify(snapshot)).not.toMatch(/1k|2k|4k|16:9|9:16|1:1|720p|1080p/i)
    expect(parseVideoQualityOptions(item)).toEqual([])
    expect(resolveModelSupportsAudio(item)).toBe(false)
    const schemaOnly = { ...item, capability: undefined, sizeOptions: undefined }
    expect(resolveModelSizeOptions(schemaOnly)).toEqual([])
    expect(resolveModelAspectRatioOptions(schemaOnly)).toEqual([])
  })

  it('minimax-image-h3-highspeed projects n, area tiers and applies size and png rules', () => {
    const schema: ModelParameter[] = [
      field('prompt', 'string', { required: true }),
      field('n', 'integer', { minimum: 1, maximum: 10, step: 1, defaultValue: 1 }),
      field('size', 'string'),
      field('aspect_ratio', 'string'),
      field('area', 'string', { choices: ['1K', '2K', '4K'] }),
      field('output_format', 'string', { choices: ['jpeg', 'png', 'webp'] }),
      field('output_compression', 'number', { minimum: 0, maximum: 100, step: 1, defaultValue: 95 })
    ]
    const rules: ModelParameterRule[] = [
      rule(
        [
          { field: 'size', operator: 'present' },
          { field: 'size', operator: 'neq', value: 'auto' }
        ],
        [
          { field: 'aspect_ratio', operator: 'forbidden' },
          { field: 'area', operator: 'forbidden' }
        ]
      ),
      rule(
        [{ field: 'output_format', operator: 'eq', value: 'png' }],
        [{ field: 'output_compression', operator: 'forbidden' }]
      )
    ]
    const item = model({
      modelCode: 'minimax-image-h3-highspeed',
      parameterSchema: schema,
      parameterRules: rules,
      maxOutputCount: 10
    })

    const snapshot = parseModelCapability(item)
    expect(snapshot.aspectRatioOptions).toEqual([])
    expect(snapshot.sizeOptions).toEqual(['1k', '2k', '4k'])
    expect(snapshot.defaultSize).toBe('1k')
    expect(snapshot.maxOutputCount).toBe(10)
    expect(snapshot.defaultOutputCount).toBe(1)
    expect(snapshot.countOptions).toEqual([1, 2, 3, 4, 5, 6, 7, 8, 9, 10])
    expect(snapshot.durationOptions).toEqual([])
    expect(snapshot.supportsDuration).toBe(false)
    expect(snapshot.supportsAudio).toBe(false)

    const cleared = parseModelCapability(item, { size: '1024x1024' })
    expect(cleared.aspectRatioOptions).toEqual([])
    expect(cleared.sizeOptions).toEqual([])
    expect(cleared.defaultSize).toBe('')

    const aspectSchema = schema.map((parameter) => parameter.name === 'aspect_ratio'
      ? { ...parameter, choices: ['1:1', '16:9', '3:4'], defaultValue: '16:9' }
      : parameter)
    const aspectItem = { ...item, parameterSchema: aspectSchema }
    const withRatio = parseModelCapability(aspectItem)
    expect(withRatio.aspectRatioOptions).toEqual(['1:1', '16:9', '3:4'])
    expect(withRatio.defaultAspectRatio).toBe('16:9')
    const ratioCleared = parseModelCapability(aspectItem, { size: '1024x1024' })
    expect(ratioCleared.aspectRatioOptions).toEqual([])
    expect(ratioCleared.defaultAspectRatio).toBe('')
    const autoSize = parseModelCapability(aspectItem, { size: 'auto' })
    expect(autoSize.aspectRatioOptions).toEqual(['1:1', '16:9', '3:4'])
    expect(autoSize.sizeOptions).toEqual(['1k', '2k', '4k'])
    const png = parseModelCapability(aspectItem, { output_format: 'png' })
    expect(png.aspectRatioOptions).toEqual(['1:1', '16:9', '3:4'])
    expect(png.sizeOptions).toEqual(['1k', '2k', '4k'])

    expect(parseModelCapability({ ...item, defaultOutputCount: 5 }).defaultOutputCount).toBe(5)
    expect(parseModelCapability({ ...item, defaultOutputCount: 11 }).defaultOutputCount).toBe(1)
  })

  it('pixverse-video-v5.6 shares one top-level schema across four capabilities and narrows duration for 1080p', () => {
    const schema: ModelParameter[] = [
      field('prompt', 'string', { required: true }),
      field('duration', 'number', { choices: [5, 8, 10], defaultValue: 5 }),
      field('quality', 'string', { choices: ['360p', '540p', '720p', '1080p'], defaultValue: '720p' }),
      field('aspect_ratio', 'string'),
      field('generate_audio_switch', 'boolean', { choices: ['true', 'false'], defaultValue: false })
    ]
    const rules = [
      rule(
        [{ field: 'quality', operator: 'eq', value: '1080p' }],
        [{ field: 'duration', operator: 'choices', value: [5, 8] }]
      )
    ]
    const codes = ['text_to_video', 'image_to_video', 'first_last_frame_to_video', 'reference_to_video']
    const item = model({
      modelCode: 'pixverse-video-v5.6',
      modelType: 'video',
      parameterSchema: schema,
      parameterRules: rules,
      availableCapabilities: codes.map((code) => ({ code, generateMode: code }))
    })
    expect(item.availableCapabilities).toHaveLength(4)

    for (const capability of item.availableCapabilities ?? []) {
      const snapshot = parseModelCapability(modelForCapability(item, capability.code))
      expect(snapshot.durationOptions).toEqual([5, 8, 10])
      expect(snapshot.defaultDurationSeconds).toBe(5)
      expect(snapshot.supportsDuration).toBe(true)
      expect(snapshot.supportsAudio).toBe(true)
      expect(snapshot.audioOptions).toEqual(['silent', 'with_audio'])
      expect(snapshot.sizeOptions).toEqual(['360p', '540p', '720p', '1080p'])
      expect(snapshot.defaultSize).toBe('720p')
      expect(snapshot.aspectRatioOptions).toEqual([])
    }

    const fastQuality = parseModelCapability(item, { quality: '1080p' })
    expect(fastQuality.durationOptions).toEqual([5, 8])
    expect(fastQuality.defaultDurationSeconds).toBe(5)
    const suppliedOutOfRange = parseModelCapability(item, { quality: '1080p', durationSeconds: 10 })
    expect(suppliedOutOfRange.durationOptions).toEqual([5, 8])
    expect(suppliedOutOfRange.defaultDurationSeconds).toBe(5)
    const legacyHookShape = parseModelCapability(item, { options: { resolution: '1080P' } })
    expect(legacyHookShape.durationOptions).toEqual([5, 8])
  })

  it('minimax-video-h3 enumerates the duration range and keeps the adaptive ratio default', () => {
    const schema: ModelParameter[] = [
      field('content', 'array', { required: true }),
      field('resolution', 'string', { choices: ['768P', '2K'] }),
      field('duration', 'number', { minimum: 4, maximum: 15, step: 1, defaultValue: 5 }),
      field('ratio', 'string', {
        choices: ['21:9', '16:9', '4:3', '1:1', '3:4', '9:16', 'adaptive'],
        defaultValue: 'adaptive'
      }),
      field('aigc_watermark', 'boolean', { choices: ['true', 'false'], defaultValue: false })
    ]
    const item = model({ modelCode: 'minimax-video-h3', modelType: 'video', parameterSchema: schema })
    const snapshot = parseModelCapability(item)
    expect(snapshot.durationOptions).toEqual([4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15])
    expect(snapshot.defaultDurationSeconds).toBe(5)
    expect(snapshot.supportsDuration).toBe(true)
    expect(snapshot.aspectRatioOptions).toEqual(['21:9', '16:9', '4:3', '1:1', '3:4', '9:16', 'adaptive'])
    expect(snapshot.defaultAspectRatio).toBe('adaptive')
    expect(snapshot.sizeOptions).toEqual(['768p', '2k'])
    expect(snapshot.defaultSize).toBe('768p')
    expect(snapshot.supportsAudio).toBe(false)
    expect(snapshot.audioOptions).toBeUndefined()
    expect(parseVideoQualityOptions(item)).toEqual(['768p', '2k'])
    expect(resolveModelSizeOptions(item)).toEqual(['768p', '2k'])
    expect(resolveModelAspectRatioOptions(item)).toEqual(['21:9', '16:9', '4:3', '1:1', '3:4', '9:16', 'adaptive'])
  })

  it('kling-video-v4.5-preview uses generate_audio choices and never treats watermark as audio', () => {
    const schema: ModelParameter[] = [
      field('prompt', 'string', { required: true }),
      field('duration', 'integer', { minimum: 1, maximum: 60, step: 1, defaultValue: 5 }),
      field('resolution', 'string', { choices: ['720p', '1080p'] }),
      field('ratio', 'string', { choices: ['16:9', '9:16', '1:1', '4:3'] }),
      field('generate_audio', 'boolean', { choices: ['true', 'false'], defaultValue: true }),
      field('watermark', 'boolean', { choices: ['true', 'false'], defaultValue: false })
    ]
    const item = model({ modelCode: 'kling-video-v4.5-preview', modelType: 'video', parameterSchema: schema })
    const snapshot = parseModelCapability(item)
    expect(snapshot.durationOptions).toEqual(Array.from({ length: 60 }, (_, index) => index + 1))
    expect(snapshot.defaultDurationSeconds).toBe(5)
    expect(snapshot.sizeOptions).toEqual(['720p', '1080p'])
    expect(snapshot.defaultSize).toBe('720p')
    expect(snapshot.aspectRatioOptions).toEqual(['16:9', '9:16', '1:1', '4:3'])
    expect(snapshot.defaultAspectRatio).toBe('16:9')
    expect(snapshot.supportsAudio).toBe(true)
    expect(snapshot.audioOptions).toEqual(['silent', 'with_audio'])
    expect(resolveModelSupportsAudio(item)).toBe(true)
  })

  it('custom-model-wan-v3.0 accepts boolean audio choices and missing duration step as one second', () => {
    const schema: ModelParameter[] = [
      field('prompt', 'string', { required: true }),
      field('duration', 'integer', { minimum: 2, maximum: 30, defaultValue: 5 }),
      field('resolution', 'string', { choices: ['480p', '720p', '1080p'], defaultValue: '480p' }),
      field('ratio', 'string', {
        choices: ['16:9', '4:3', '1:1', '3:4', '9:16', 'adaptive'],
        defaultValue: '16:9'
      }),
      field('generate_audio', 'boolean', { choices: [true, false], defaultValue: true }),
      field('watermark', 'boolean', { choices: [true, false], defaultValue: false })
    ]
    const item = model({ modelCode: 'custom-model-wan-v3.0', modelType: 'video', parameterSchema: schema })
    const snapshot = parseModelCapability(item)
    expect(snapshot.durationOptions).toEqual(Array.from({ length: 29 }, (_, index) => index + 2))
    expect(snapshot.defaultDurationSeconds).toBe(5)
    expect(snapshot.sizeOptions).toEqual(['480p', '720p', '1080p'])
    expect(snapshot.defaultSize).toBe('480p')
    expect(snapshot.defaultAspectRatio).toBe('16:9')
    expect(snapshot.supportsAudio).toBe(true)
    expect(snapshot.audioOptions).toEqual(['silent', 'with_audio'])
  })
})

describe('schema audio and duration edge cases', () => {
  it('limits audioOptions to the true or false choices the schema actually allows', () => {
    const trueOnly = parseModelCapability(model({
      modelType: 'video',
      parameterSchema: [field('generate_audio_switch', 'boolean', { choices: ['true'] })]
    }))
    expect(trueOnly.supportsAudio).toBe(true)
    expect(trueOnly.audioOptions).toEqual(['with_audio'])

    const falseOnly = parseModelCapability(model({
      modelType: 'video',
      parameterSchema: [field('audio', 'boolean', { choices: [false] })]
    }))
    expect(falseOnly.supportsAudio).toBe(true)
    expect(falseOnly.audioOptions).toEqual(['silent'])

    const unconstrained = parseModelCapability(model({
      modelType: 'video',
      parameterSchema: [field('generate_audio', 'boolean')]
    }))
    expect(unconstrained.supportsAudio).toBe(true)
    expect(unconstrained.audioOptions).toEqual(['silent', 'with_audio'])

    const forbidden = parseModelCapability(model({
      modelType: 'video',
      parameterSchema: [field('generate_audio', 'boolean')],
      parameterRules: [rule([], [{ field: 'generate_audio', operator: 'forbidden' }])]
    }))
    expect(forbidden.supportsAudio).toBe(false)
    expect(forbidden.audioOptions).toEqual([])
  })

  it('allows -1 only when schema duration choices declare it or legacy automatic duration is explicit', () => {
    const schemaAuto = parseModelCapability(model({
      modelType: 'video',
      parameterSchema: [field('duration', 'integer', { choices: [-1, 5, 8], defaultValue: -1 })]
    }))
    expect(schemaAuto.durationOptions).toEqual([-1, 5, 8])
    expect(schemaAuto.defaultDurationSeconds).toBe(-1)
    expect(schemaAuto.supportsDuration).toBe(true)

    const legacyModel = model({
      capability: { durationOptions: [-1, 5, 8], defaultDurationSeconds: -1 } as UserModelListItem['capability']
    })
    expect(parseModelCapability(legacyModel).durationOptions).toEqual([5, 8])
    expect(parseModelCapability(legacyModel).defaultDurationSeconds).toBe(5)
    const withAuto = parseModelCapability(legacyModel, undefined, true)
    expect(withAuto.durationOptions).toEqual([-1, 5, 8])
    expect(withAuto.defaultDurationSeconds).toBe(-1)
  })

  it('caps very large duration ranges and rejects invalid steps without inventing options', () => {
    const huge = parseModelCapability(model({
      modelType: 'video',
      parameterSchema: [field('duration', 'number', { minimum: 1, maximum: 10000, step: 1 })]
    }))
    expect(huge.durationOptions).toEqual([])
    expect(huge.supportsDuration).toBe(false)
    expect(huge.defaultDurationSeconds).toBe(0)

    const invalidStep = parseModelCapability(model({
      modelType: 'video',
      parameterSchema: [field('duration', 'number', { minimum: 4, maximum: 15, step: 0 })]
    }))
    expect(invalidStep.durationOptions).toEqual([])
    expect(invalidStep.supportsDuration).toBe(false)
  })
})

describe('normalized parameter aliases drive schema rules', () => {
  const schema: ModelParameter[] = [
    field('prompt', 'string'),
    field('ratio', 'string', { choices: ['16:9', '9:16'], defaultValue: '16:9' }),
    field('duration', 'number', { choices: [5, 10], defaultValue: 5 }),
    field('resolution', 'string', { choices: ['720p', '1080p'], defaultValue: '720p' }),
    field('n', 'integer', { minimum: 1, maximum: 10, step: 1, defaultValue: 1 }),
    field('generate_audio', 'boolean', { choices: ['true', 'false'], defaultValue: false }),
    field('size', 'string', { choices: ['1024x1024', '1280x720'] })
  ]
  const rules: ModelParameterRule[] = [
    rule([{ field: 'ratio', operator: 'eq', value: '9:16' }], [{ field: 'duration', operator: 'forbidden' }]),
    rule([{ field: 'duration', operator: 'eq', value: 10 }], [{ field: 'ratio', operator: 'forbidden' }]),
    rule([{ field: 'resolution', operator: 'eq', value: '1080p' }], [{ field: 'duration', operator: 'choices', value: [5] }]),
    rule([{ field: 'generate_audio', operator: 'eq', value: true }], [{ field: 'n', operator: 'maximum', value: 1 }]),
    rule([{ field: 'n', operator: 'gt', value: 2 }], [{ field: 'ratio', operator: 'forbidden' }]),
    rule([{ field: 'size', operator: 'eq', value: '1280x720' }], [{ field: 'resolution', operator: 'choices', value: ['720p'] }])
  ]
  const item = model({
    modelType: 'video',
    parameterSchema: schema,
    parameterRules: rules,
    maxOutputCount: 10
  })

  it('maps aspectRatio to ratio and durationSeconds to duration', () => {
    const ratioTriggered = parseModelCapability(item, { aspectRatio: '9:16' })
    expect(ratioTriggered.durationOptions).toEqual([])
    expect(ratioTriggered.supportsDuration).toBe(false)
    const durationTriggered = parseModelCapability(item, { durationSeconds: 10 })
    expect(durationTriggered.aspectRatioOptions).toEqual([])
    expect(durationTriggered.defaultAspectRatio).toBe('')
    const nestedOptions = parseModelCapability(item, { options: { aspectRatio: '9:16' } })
    expect(nestedOptions.durationOptions).toEqual([])
  })

  it('maps quality to the selected resolution field, audio to generate_audio and expectedImageCount to n', () => {
    const quality = parseModelCapability(item, { quality: '1080p' })
    expect(quality.sizeOptions).toEqual(['720p', '1080p'])
    expect(quality.durationOptions).toEqual([5])
    const audio = parseModelCapability(item, { audio: true })
    expect(audio.supportsAudio).toBe(true)
    expect(audio.maxOutputCount).toBe(1)
    expect(audio.countOptions).toEqual([1])
    const count = parseModelCapability(item, { expectedImageCount: 3 })
    expect(count.aspectRatioOptions).toEqual([])
    expect(count.defaultAspectRatio).toBe('')
    const size = parseModelCapability(item, { size: '1280x720' })
    expect(size.sizeOptions).toEqual(['720p'])
  })
})

describe('legacy fallback removal and direct option resolvers', () => {
  it('returns empty defaults for a schema without any choices and for an empty capability', () => {
    const schema = [
      field('prompt', 'string'),
      field('size', 'string'),
      field('ratio', 'string'),
      field('duration', 'number')
    ]
    const snapshot = parseModelCapability(model({ parameterSchema: schema }))
    expect(snapshot.aspectRatioOptions).toEqual([])
    expect(snapshot.sizeOptions).toEqual([])
    expect(snapshot.durationOptions).toEqual([])
    expect(snapshot.defaultAspectRatio).toBe('')
    expect(snapshot.defaultSize).toBe('')
    expect(snapshot.defaultDurationSeconds).toBe(0)
    expect(snapshot.supportsDuration).toBe(false)
    expect(snapshot.supportsAudio).toBe(false)
    expect(snapshot.maxOutputCount).toBe(1)
    expect(snapshot.defaultOutputCount).toBe(1)

    const empty = parseModelCapability(model({ capability: {} }))
    expect(empty.aspectRatioOptions).toEqual([])
    expect(empty.sizeOptions).toEqual([])
    expect(empty.durationOptions).toEqual([])
    expect(empty.defaultAspectRatio).toBe('')
    expect(empty.defaultSize).toBe('')
    expect(empty.defaultDurationSeconds).toBe(0)
    expect(empty.supportsDuration).toBe(false)
    expect(empty.supportsAudio).toBe(false)
    expect(empty.maxOutputCount).toBe(1)
    expect(empty.defaultOutputCount).toBe(1)
    expect(parseVideoQualityOptions(model({ capability: {} }))).toEqual([])
    expect(parseModelCapability(null).sizeOptions).toEqual([])
  })

  it('keeps real legacy capability choices and defaults', () => {
    const item = model({
      capability: {
        aspectRatioOptions: ['16:9', '1:1'],
        sizeOptions: ['1024x1024', '1536x1024'],
        durationOptions: [5, 10],
        defaultAspectRatio: '16:9',
        defaultSize: '1536x1024',
        defaultDurationSeconds: 10,
        supportsAudio: true
      } as UserModelListItem['capability'],
      maxOutputCount: 3,
      defaultOutputCount: 2
    })
    const snapshot = parseModelCapability(item)
    expect(snapshot.aspectRatioOptions).toEqual(['16:9', '1:1'])
    expect(snapshot.sizeOptions).toEqual(['1024x1024', '1536x1024'])
    expect(snapshot.durationOptions).toEqual([5, 10])
    expect(snapshot.defaultAspectRatio).toBe('16:9')
    expect(snapshot.defaultSize).toBe('1536x1024')
    expect(snapshot.defaultDurationSeconds).toBe(10)
    expect(snapshot.supportsDuration).toBe(true)
    expect(snapshot.supportsAudio).toBe(true)
    expect(snapshot.maxOutputCount).toBe(3)
    expect(snapshot.defaultOutputCount).toBe(2)
  })

  it('returns schema choices from direct resolvers when legacy arrays are empty and keeps legacy precedence', () => {
    const imageItem = model({
      modelType: 'image',
      parameterSchema: [
        field('aspect_ratio', 'string', { choices: ['16:9', '9:16'] }),
        field('area', 'string', { choices: ['1K', '2K', '4K'] })
      ]
    })
    expect(resolveModelSizeOptions(imageItem)).toEqual(['1k', '2k', '4k'])
    expect(resolveModelAspectRatioOptions(imageItem)).toEqual(['16:9', '9:16'])

    const videoItem = model({
      modelType: 'video',
      parameterSchema: [
        field('ratio', 'string', { choices: ['16:9', '9:16'] }),
        field('resolution', 'string', { choices: ['768P', '2K'] })
      ]
    })
    expect(resolveModelSizeOptions(videoItem)).toEqual(['768p', '2k'])
    expect(resolveModelAspectRatioOptions(videoItem)).toEqual(['16:9', '9:16'])

    const legacyPreferred = model({
      capability: { sizeOptions: ['512p'], aspectRatioOptions: ['4:3'] } as UserModelListItem['capability'],
      parameterSchema: videoItem.parameterSchema
    })
    expect(resolveModelSizeOptions(legacyPreferred)).toEqual(['512p'])
    expect(resolveModelAspectRatioOptions(legacyPreferred)).toEqual(['4:3'])
    expect(resolveModelSizeOptions(model({ parameterSchema: [field('size', 'string')] }))).toEqual([])
    expect(resolveModelAspectRatioOptions(model({ parameterSchema: [field('ratio', 'string')] }))).toEqual([])
  })
})
