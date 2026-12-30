// @vitest-environment jsdom
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, it } from 'vitest'
import type { UserModelListItem } from '@/types/business-api'
import type { ModelParameter } from '@/types/modelParameters'
import { canvasAudioCapabilities, canvasAudioClientContract } from '@/utils/studio/canvasAudioSchema'
import { StudioAudioCapabilityFields } from './StudioAudioCapabilityPanel'

type Capability = NonNullable<UserModelListItem['availableCapabilities']>[number]
const capability = (code: string, generateMode: string, parameterSchema: ModelParameter[]): Capability => ({
  code, generateMode, label: code, parameterSchema, parameterRules: [],
})
const audio = (overrides: Partial<UserModelListItem>): UserModelListItem => ({
  id: 1, modelCode: 'audio-model', modelName: 'Audio model', modelType: 'audio', ...overrides,
})

function renderAudio(model: UserModelListItem) {
  const contract = canvasAudioClientContract(model, canvasAudioCapabilities(model)[0])!
  const html = renderToStaticMarkup(createElement(StudioAudioCapabilityFields, {
    contract,
    value: {},
    errors: {},
    onChange: () => undefined,
    onUpload: async () => undefined,
  }))
  const host = document.createElement('div')
  host.innerHTML = html
  return host
}

describe('StudioAudioCapabilityFields raw audio guidance', () => {
  it('renders voice_setting with structured visible guidance and a JSON example placeholder', () => {
    const model = audio({
      modelCode: 'minimax-speech-02-hd',
      capabilityCode: 'wand_minimax_tts_sync_tts',
      availableCapabilities: [capability('wand_minimax_tts_sync_tts', 'text_to_speech', [
        { name: 'text', label: '文本', type: 'string', required: true },
        { name: 'voice_setting', label: 'Voice setting', type: 'object', required: true, description: '音色与语音输出相关设置。' },
        { name: 'audio_setting', label: 'Audio setting', type: 'object', widget: 'hidden' },
        { name: 'pronunciation_dict', label: 'Pronunciation dict', type: 'object', widget: 'hidden' },
        { name: 'voice_modify', label: 'Voice modify', type: 'object', widget: 'hidden' },
        { name: 'subtitle_enable', label: 'Subtitle enable', type: 'boolean', choices: ['true', 'false'], description: '是否生成字幕。' },
        { name: 'aigc_watermark', label: 'AIGC 水印', type: 'boolean', choices: ['true', 'false'], description: '是否添加 AIGC 可见水印。' },
      ])],
    })
    const host = renderAudio(model)
    const voice = host.querySelector('[data-audio-field="voice_setting"]')
    expect(voice).not.toBeNull()
    const textarea = voice!.querySelector('textarea')!
    expect(textarea).not.toBeNull()
    expect(textarea.getAttribute('placeholder')).toContain('"voice_id"')
    expect(textarea.getAttribute('placeholder')).toContain('"speed"')
    expect(textarea.getAttribute('aria-describedby')).toBeTruthy()
    const hint = voice!.querySelector('[data-audio-param-description="voice_setting"]')
    expect(hint?.textContent).toContain('音色与语音输出相关设置。')
    expect(hint?.textContent).toContain('voice_id')
    expect(hint?.textContent).toContain('speed')
    expect(hint?.textContent).toContain('vol')
    expect(hint?.textContent).toContain('pitch')
    expect(hint?.textContent).toContain('emotion')
    for (const hidden of ['audio_setting', 'pronunciation_dict', 'voice_modify']) {
      expect(host.querySelector(`[data-audio-field="${hidden}"]`), hidden).toBeNull()
    }
    expect(host.querySelectorAll('textarea')).toHaveLength(1)
    expect(host.querySelector('[data-audio-param-description="subtitle_enable"]')?.textContent).toContain('是否生成字幕。')
    expect(host.querySelector('[data-audio-param-description="aigc_watermark"]')?.textContent).toContain('是否添加 AIGC 可见水印。')
  })

  it('renders styles as editable JSON with a concrete array example and Chinese format guidance', () => {
    const model = audio({
      modelCode: 'mureka-music-v9',
      capabilityCode: 'wand_mureka_music_easy_generation',
      availableCapabilities: [capability('wand_mureka_music_easy_generation', 'text_to_music', [
        { name: 'prompt', label: '提示词', type: 'string', required: true },
        { name: 'styles', label: '曲风', type: 'array', description: '音乐曲风列表。' },
      ])],
    })
    const host = renderAudio(model)
    const styles = host.querySelector('[data-audio-field="styles"]')
    expect(styles).not.toBeNull()
    const textarea = styles!.querySelector('textarea') as HTMLTextAreaElement
    expect(textarea).not.toBeNull()
    expect(textarea.disabled).toBe(false)
    expect(textarea.getAttribute('placeholder')).toBe('例如：["pop", "rock"]')
    const hint = styles!.querySelector('[data-audio-param-description="styles"]')
    expect(hint?.textContent).toContain('音乐曲风列表。')
    expect(hint?.textContent).toContain('JSON 字符串数组')
    expect(hint?.textContent).toContain('["pop", "rock"]')
  })
})
