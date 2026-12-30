import { describe, expect, it } from 'vitest'
import type { UserModelListItem } from '@/types/business-api'
import type { ModelParameter, ModelParameterRule } from '@/types/modelParameters'
import { audioInitialParameters, audioParameterErrors, audioParametersWithFiles, audioParametersWithPrompt } from '@/utils/audioModelContract'
import {
  canvasAudioCapabilities, canvasAudioCapabilityFor, canvasAudioClientContract, canvasAudioModels, canvasAudioModeKind,
  canvasAudioCapabilityDisplayLabel,
} from './canvasAudioSchema'

type Capability = NonNullable<UserModelListItem['availableCapabilities']>[number]
const capability = (code: string, generateMode: string, parameterSchema: ModelParameter[], extra: Partial<Capability> = {}): Capability => ({
  code, generateMode, label: code, parameterSchema, parameterRules: [], ...extra,
})
const audio = (overrides: Partial<UserModelListItem>): UserModelListItem => ({
  id: 1, modelCode: 'audio-model', modelName: 'Audio model', modelType: 'audio', ...overrides,
})

const speechModel = audio({
  modelCode: 'minimax-speech-02-hd',
  capabilityCode: 'wand_minimax_tts_sync_tts',
  availableCapabilities: [
    capability('wand_minimax_tts_sync_tts', 'text_to_speech', [
      { name: 'text', label: 'Text', type: 'string', required: true },
      { name: 'voice_setting', label: 'Voice setting', type: 'object', required: true },
      { name: 'subtitle_enable', label: 'Subtitle enable', type: 'boolean', choices: ['true', 'false'] },
      { name: 'output_format', label: 'Output format', type: 'string', choices: ['hex', 'url'] },
      { name: 'stream', label: 'Stream', type: 'boolean', choices: ['true', 'false'] },
      { name: 'audio_data', label: 'Audio data', type: 'string', widget: 'media' },
    ]),
  ],
})

const musicModel = audio({
  modelCode: 'minimax-music-v3.0',
  capabilityCode: 'wand_minimax_music_generation',
  availableCapabilities: [capability('wand_minimax_music_generation', 'text_to_music', [
    { name: 'prompt', label: 'Prompt', type: 'string' },
    { name: 'lyrics', label: 'Lyrics', type: 'string' },
    { name: 'is_instrumental', label: 'Is instrumental', type: 'boolean', choices: ['true', 'false'] },
    { name: 'audio_setting', label: 'Audio setting', type: 'object' },
  ])],
})

const dubbingModel = audio({
  modelCode: 'wand-dubbing-clone-v1',
  capabilityCode: 'wand_dubbing_async_generation',
  availableCapabilities: [capability('wand_dubbing_async_generation', 'dubbing', [
    { name: 'input_url', label: 'Input url', type: 'string', required: true, widget: 'media', description: 'Video to be dubbed (mp4/mov)' },
    { name: 'src_language', label: 'Src language', type: 'string', choices: ['zh', 'en'] },
    { name: 'dst_language', label: 'Dst language', type: 'string', choices: ['zh', 'en'] },
  ])],
})

describe('canvas audio schema adaptation', () => {
  it('derives user-readable capability labels instead of exposing vendor API labels', () => {
    const mureka = audio({
      availableCapabilities: [
        capability('wand_mureka_music_generation', 'text_to_music', [], { label: 'Audio API: wand/mureka-music/generation' }),
        capability('wand_mureka_music_easy_generation', 'text_to_music', [], { label: 'Audio API: wand/mureka-music/easy-generation' }),
        capability('wand_mureka_music_instrumental_generation', 'text_to_music', [], { label: 'Audio API: wand/mureka-music/instrumental-generation' }),
      ],
    })
    const labels = canvasAudioCapabilities(mureka).map(canvasAudioCapabilityDisplayLabel)
    expect(labels).toEqual(['音乐生成', '简易音乐生成', '纯音乐生成'])
    for (const label of labels) expect(label).not.toMatch(/API|wand\/|Audio API/)
    expect(canvasAudioCapabilityDisplayLabel(capability('wand_dubbing_async_generation', 'dubbing', [], { label: 'Audio API: wand/dubbing/async_generation' }))).toBe('配音')
    expect(canvasAudioCapabilityDisplayLabel(capability('tts', 'text_to_speech', [], { label: 'Text to speech' }))).toBe('语音合成')
    expect(canvasAudioCapabilityDisplayLabel(capability('wand_minimax_tts_sync_clone', 'text_to_speech', [], { label: 'Audio API: wand/minimax-tts/sync_clone' }))).toBe('音色克隆')
  })
  it('keeps only generative audio modes in the ordinary audio node', () => {
    const asr = audio({ availableCapabilities: [capability('asr', 'speech_to_text', [])] })
    const realtime = audio({ availableCapabilities: [capability('realtime', 'voice_chat', [])] })
    const interpretation = audio({ availableCapabilities: [capability('interpret', 'simultaneous_interpretation', [])] })
    const mixed = audio({
      availableCapabilities: [capability('asr', 'speech_to_text', []), capability('tts', 'text_to_speech', [{ name: 'text', type: 'string', required: true }])],
    })
    expect(canvasAudioCapabilities(asr)).toEqual([])
    expect(canvasAudioCapabilities(realtime)).toEqual([])
    expect(canvasAudioCapabilities(interpretation)).toEqual([])
    expect(canvasAudioModels([asr, realtime, interpretation, mixed]).map((item) => item.modelCode)).toEqual(['audio-model'])
    expect(canvasAudioCapabilities(mixed).map((item) => item.code)).toEqual(['tts'])
    expect(canvasAudioModeKind('text_to_speech')).toBe('speech')
    expect(canvasAudioModeKind('text_to_music')).toBe('music')
    expect(canvasAudioModeKind('dubbing')).toBe('dubbing')
    expect(canvasAudioModeKind('speech_to_text')).toBeNull()
  })

  it('uses the stored capability when valid, otherwise the model default or first eligible mode', () => {
    const mureka = audio({
      capabilityCode: 'wand_mureka_music_instrumental_generation',
      availableCapabilities: [
        capability('wand_mureka_music_generation', 'text_to_music', []),
        capability('wand_mureka_music_instrumental_generation', 'text_to_music', []),
      ],
    })
    expect(canvasAudioCapabilityFor(mureka)?.code).toBe('wand_mureka_music_instrumental_generation')
    expect(canvasAudioCapabilityFor(mureka, 'wand_mureka_music_generation')?.code).toBe('wand_mureka_music_generation')
    // A stale stored value must stay invalid instead of silently switching capability.
    expect(canvasAudioCapabilityFor(mureka, 'from-an-old-model')).toBeUndefined()
    const noDefaultMatch = audio({
      capabilityCode: 'not-installed',
      availableCapabilities: [capability('only-eligible', 'text_to_speech', [{ name: 'text', type: 'string' }])],
    })
    expect(canvasAudioCapabilityFor(noDefaultMatch)?.code).toBe('only-eligible')
  })

  it('projects raw speech parameters without inventing required defaults', () => {
    const cap = canvasAudioCapabilities(speechModel)[0]
    const contract = canvasAudioClientContract(speechModel, cap)!
    expect(contract.rawSchema).toBe(true)
    expect(contract.promptPath).toBe('text')
    expect(contract.schema.required).toEqual(['text', 'voice_setting'])
    expect(contract.schema.properties?.text?.title).toBe('Text')
    expect(contract.schema.properties?.voice_setting?.type).toBe('object')
    expect(contract.schema.properties?.voice_setting?.properties).toBeUndefined()
    // Boolean choices from Heart are strings; the boolean switch must not treat them as real enum values.
    expect(contract.schema.properties?.subtitle_enable?.enum).toBeUndefined()
    expect(contract.schema.properties?.output_format?.enum).toEqual(['hex', 'url'])
    expect(contract.schema.properties?.audio_data).toBeUndefined()
    expect(contract.managedFields).toEqual(expect.arrayContaining(['stream', 'audio_data']))
    expect(contract.rules).toBeUndefined()
    expect(audioInitialParameters(contract)).toEqual({})
    const params = audioParametersWithPrompt(contract, { voice_setting: { voice_id: 'v1' }, subtitle_enable: true, stale: 1, stream: true }, '你好')
    expect(params).toEqual({ text: '你好', voice_setting: { voice_id: 'v1' }, subtitle_enable: true })
    expect(audioParameterErrors(contract, params)).toEqual({})
    expect(audioParameterErrors(contract, audioParametersWithPrompt(contract, {}, '你好')).voice_setting).toBe('请填写此项')
    expect(audioParameterErrors(contract, audioParametersWithPrompt(contract, { voice_setting: {} }, '')).text).toBe('请填写此项')
    expect(audioParameterErrors(contract, audioParametersWithPrompt(contract, { voice_setting: 'not-an-object' }, '你好')).voice_setting).toBe('参数类型不正确')
  })

  it('keeps lyrics in the schema form while the composer prompt maps to prompt', () => {
    const contract = canvasAudioClientContract(musicModel, canvasAudioCapabilities(musicModel)[0])!
    expect(contract.promptPath).toBe('prompt')
    expect(contract.schema.properties?.lyrics).toBeDefined()
    expect(contract.schema.properties?.is_instrumental?.enum).toBeUndefined()
    const params = audioParametersWithPrompt(contract, { lyrics: '[Verse] hello', is_instrumental: false }, '轻快的钢琴曲')
    expect(params).toEqual({ prompt: '轻快的钢琴曲', lyrics: '[Verse] hello', is_instrumental: false })
    expect(audioParameterErrors(contract, params)).toEqual({})
  })

  it('maps media schema fields to attachments and accepts the resolved workspace URL', () => {
    const contract = canvasAudioClientContract(dubbingModel, canvasAudioCapabilities(dubbingModel)[0])!
    expect(contract.promptPath).toBe('')
    expect(contract.files.input_url?.mediaType).toBe('VIDEO')
    expect(contract.schema.required).toEqual(['input_url'])
    const uploaded = audioParametersWithFiles({}, [{ field: 'input_url', resourceId: '9' }], (id) => `/signed/${id}`)
    expect(uploaded).toEqual({ input_url: '/signed/9' })
    expect(audioParameterErrors(contract, audioParametersWithPrompt(contract, uploaded, ''))).toEqual({})
    expect(audioParameterErrors(contract, audioParametersWithPrompt(contract, {}, '')).input_url).toBe('请填写此项')
    // A required attachment cannot be stripped or kept stale: raw schema values are constrained to declared fields.
    expect(audioParametersWithPrompt(contract, { ...uploaded, unknown: 'x' }, '')).toEqual({ input_url: '/signed/9' })
  })

  it('coerces enum numbers and defaults from the raw speech schema', () => {
    const indextts = audio({
      capabilityCode: 'text_to_speech',
      availableCapabilities: [capability('text_to_speech', 'text_to_speech', [
        { name: 'ttsText', label: 'Text to synthesize', type: 'string', required: true, widget: 'textarea' },
        { name: 'speechRate', label: 'Speech rate', type: 'integer', required: false, defaultValue: 0, minimum: -50, maximum: 100 },
        { name: 'sampleRate', label: 'Sample rate', type: 'integer', choices: ['8000', '16000', '24000'] },
        { name: 'enableTimestamp', label: 'Enable timeline', type: 'boolean', defaultValue: false },
      ])],
    })
    const contract = canvasAudioClientContract(indextts, canvasAudioCapabilities(indextts)[0])!
    expect(contract.promptPath).toBe('ttsText')
    expect(contract.schema.properties?.speechRate?.default).toBe(0)
    expect(contract.schema.properties?.enableTimestamp?.default).toBe(false)
    expect(contract.schema.properties?.sampleRate?.enum).toEqual([8000, 16000, 24000])
    const params = audioParametersWithPrompt(contract, { sampleRate: 24000 }, '你好')
    expect(audioParameterErrors(contract, params)).toEqual({})
  })

  it('applies raw audio parameterRules regardless of whether fields use bare or options.* paths', () => {
    const rules: ModelParameterRule[] = [{
      match: 'all',
      conditions: [{ field: 'mode', operator: 'eq', value: 'series' }],
      actions: [
        { field: 'detail', operator: 'required' },
        { field: 'extra', operator: 'forbidden' },
        { field: 'format', operator: 'choices', value: ['png'] },
      ],
    }]
    const model = audio({
      capabilityCode: 'image_series',
      availableCapabilities: [capability('image_series', 'text_to_speech', [
        { name: 'text', type: 'string', required: true },
        { name: 'mode', type: 'string', choices: ['single', 'series'] },
        { name: 'detail', type: 'string' },
        { name: 'extra', type: 'string' },
        { name: 'format', type: 'string', choices: ['png', 'jpg'] },
      ], { parameterRules: rules })],
    })
    const contract = canvasAudioClientContract(model, canvasAudioCapabilities(model)[0])!
    expect(contract.rules?.[0]?.conditions[0].field).toBe('options.mode')
    expect(contract.rules?.[0]?.actions.map((action) => action.field)).toEqual(['options.detail', 'options.extra', 'options.format'])
    expect(audioParameterErrors(contract, audioParametersWithPrompt(contract, { mode: 'single' }, '你好'))).toEqual({})
    const series = audioParameterErrors(contract, audioParametersWithPrompt(contract, { mode: 'series', format: 'jpg' }, '你好'))
    expect(series.detail).toBe('请填写此项')
    expect(series.format).toBe('请按当前参数组合重新选择') // jpg is now outside the narrowed choices
    const withExtra = audioParameterErrors(contract, audioParametersWithPrompt(contract, { mode: 'series', detail: 'x', extra: 'y', format: 'png' }, '你好'))
    expect(withExtra).toEqual({ extra: '当前参数组合不支持此项' })
    expect(audioParameterErrors(contract, audioParametersWithPrompt(contract, { mode: 'series', detail: 'x', format: 'png' }, '你好'))).toEqual({})
  })

  it('respects widget=hidden on raw audio technical objects while keeping voice_setting and styles editable', () => {
    const model = audio({
      modelCode: 'minimax-speech-02-hd',
      capabilityCode: 'wand_minimax_tts_sync_tts',
      availableCapabilities: [capability('wand_minimax_tts_sync_tts', 'text_to_speech', [
        { name: 'text', label: '文本', type: 'string', required: true },
        { name: 'voice_setting', label: '音色设置', type: 'object', required: true, description: '音色与语音输出相关设置。' },
        { name: 'audio_setting', label: '音频设置', type: 'object', widget: 'hidden', description: '音频输出相关设置。' },
        { name: 'pronunciation_dict', label: '发音词典', type: 'object', widget: 'hidden' },
        { name: 'voice_modify', label: '声音修饰', type: 'object', widget: 'HIDDEN' },
        { name: 'styles', label: '曲风', type: 'array', description: '音乐曲风列表。' },
        { name: 'subtitle_enable', label: '生成字幕', type: 'boolean', choices: ['true', 'false'], description: '是否生成字幕。' },
      ])],
    })
    const contract = canvasAudioClientContract(model, canvasAudioCapabilities(model)[0])!
    expect(contract.schema.required).toEqual(['text', 'voice_setting'])
    expect(contract.schema.properties?.voice_setting).toBeDefined()
    expect(contract.schema.properties?.styles).toBeDefined()
    for (const hidden of ['audio_setting', 'pronunciation_dict', 'voice_modify']) {
      expect(contract.schema.properties?.[hidden], hidden).toBeUndefined()
      expect(contract.managedFields, hidden).toContain(hidden)
    }
    const params = audioParametersWithPrompt(contract, {
      voice_setting: { voice_id: 'v1' }, audio_setting: { sample_rate: 24000 }, pronunciation_dict: {}, voice_modify: {}, styles: ['pop'],
    }, '你好')
    expect(params).toEqual({ text: '你好', voice_setting: { voice_id: 'v1' }, styles: ['pop'] })
    expect(audioParameterErrors(contract, params)).toEqual({})
  })
})
