import { describe, expect, it } from 'vitest'
import { parameterChoiceLabel, parameterNamedValueLabel } from './parameterChoiceLabels'

describe('parameterChoiceLabel', () => {
  it.each([
    ['result_type', 'single', '单图'], ['result_type', 'series', '组图'],
    ['audio', 'native', '原生音频'], ['audio', 'original', '保留原声'], ['audio', 'off', '关闭'],
    ['dynamic_range', 'sdr', '标准动态范围'], ['dynamic_range', 'hdr', '高动态范围'],
    ['character_orientation', 'image', '与参考图一致'], ['character_orientation', 'video', '与参考视频一致'],
    ['skill', 'ecommerce', '电商详情页'], ['skill', 'webpage', '网页设计'],
    ['length', 'short', '短'], ['length', 'medium', '中'], ['length', 'long', '长'],
    ['movement_amplitude', 'auto', '自动'], ['movement_amplitude', 'medium', '中幅'],
    ['audio_type', 'speech_only', '仅人声'], ['audio_type', 'sound_effect_only', '仅音效'],
    ['gender', 'female', '女声'], ['gender', 'male', '男声'], ['style', 'anime', '动漫'],
    ['subtitle_type', 'sentence', '按句'], ['subtitle_type', 'word', '按词'],
    ['background', 'transparent', '透明'], ['background', 'opaque', '不透明'], ['background', 'auto', '自动'],
    ['dst_language', 'zh', '中文'], ['src_language', 'yue', '粤语'], ['dst_language', 'fil', '菲律宾语'],
    ['output_format', 'png', 'PNG 图片'], ['response_format', 'b64_json', 'Base64 JSON'], ['response_format', 'hex', '十六进制'],
    ['audioFormat', 'ogg_opus', 'OGG Opus'], ['voice_encode_format', 'auto', '自动'],
    ['aspect_ratio', 'auto', '自动'], ['ratio', 'adaptive', '自适应'],
    ['area', '2K', '2K'], ['resolution', '1080p', '1080p'], ['aspect_ratio', '16:9', '16:9'],
    ['quality', 'standard', '标准'], ['quality', 'high', '高品质模式'], ['resolution', 'high_quality', '高品质模式'],
  ])('%s=%s -> %s', (field, value, label) => {
    expect(parameterChoiceLabel(field, value)).toBe(label)
    expect(parameterNamedValueLabel(field, value)).toBe(label)
  })
  it('maps raw and coerced booleans to Chinese', () => {
    expect(parameterChoiceLabel('watermark', true)).toBe('开启')
    expect(parameterChoiceLabel('watermark', false)).toBe('关闭')
  })
  it('keeps explicit Heart-provided Chinese labels over generated ones', () => {
    expect(parameterChoiceLabel('generation_mode', 'multi', '多图组')).toBe('多图组')
    expect(parameterChoiceLabel('quality', '2K', '2K')).toBe('2K')
  })
})
