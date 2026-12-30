import { describe, expect, it } from 'vitest'
import {
  audioJsonPlaceholder,
  audioParameterDescription,
  canvasParameterDescription,
  PARAMETER_FALLBACK_DESCRIPTIONS,
} from './canvasParameterDescriptions'

describe('canvas model parameter description fallback dictionary', () => {
  it('covers the required special parameter names with Chinese explanations', () => {
    const required = [
      'seed', 'footnote', 'duration', 'durationSeconds', 'aspect_ratio', 'ratio', 'resolution', 'quality', 'size',
      'n', 'expectedImageCount', 'audio', 'generate_audio', 'generate_audio_switch', 'audioEnabled', 'multi_shot',
      'generation_mode', 'negative_prompt', 'watermark', 'aigc_watermark', 'revise', 'moderation',
      'enable_implicit_label', 'implicit_label',
    ]
    for (const name of required) {
      const text = PARAMETER_FALLBACK_DESCRIPTIONS[name]
      expect(text, name).toBeTruthy()
      expect(text, name).toMatch(/[\u4e00-\u9fff]/)
    }
    expect(PARAMETER_FALLBACK_DESCRIPTIONS.seed).toContain('随机种子')
    expect(PARAMETER_FALLBACK_DESCRIPTIONS.seed).toContain('2147483647')
    expect(PARAMETER_FALLBACK_DESCRIPTIONS.seed).toContain('0')
    expect(PARAMETER_FALLBACK_DESCRIPTIONS.footnote).toContain('16 个 Unicode 字符')
    expect(PARAMETER_FALLBACK_DESCRIPTIONS.footnote).toContain('水印')
  })

  it('uses the dictionary when description is empty or English', () => {
    expect(canvasParameterDescription('seed', undefined)).toContain('随机种子')
    expect(canvasParameterDescription('seed', '   ')).toContain('随机种子')
    expect(canvasParameterDescription('seed', 'Random seed; leave empty for random')).toContain('随机种子')
    expect(canvasParameterDescription('footnote', 'Watermark text at the bottom')).toContain('16 个 Unicode 字符')
    expect(canvasParameterDescription('duration', 'Video duration in seconds')).toContain('视频时长')
    expect(canvasParameterDescription('aspect_ratio', 'Aspect ratio')).toContain('画面比例')
    expect(canvasParameterDescription('resolution', 'Resolution')).toContain('清晰度')
    expect(canvasParameterDescription('generate_audio_switch', 'Generate audio')).toContain('音频开关')
    expect(canvasParameterDescription('revise', 'Revise prompt')).toContain('智能改写')
    expect(canvasParameterDescription('moderation', 'Moderation')).toContain('内容审核')
  })

  it('keeps non-empty Chinese schema descriptions authoritative and adds short reminders', () => {
    expect(canvasParameterDescription('duration', '固定为 5 秒的视频时长。')).toBe('固定为 5 秒的视频时长。')
    expect(canvasParameterDescription('aspect_ratio', '官方中文比例说明。')).toBe('官方中文比例说明。')
    const footnote = canvasParameterDescription('footnote', '图片底部的自定义水印文字。')
    expect(footnote).toContain('图片底部的自定义水印文字。')
    expect(footnote).toContain('16 个 Unicode 字符')
    const seed = canvasParameterDescription('seed', '随机种子；留空或按模型默认随机。')
    expect(seed).toContain('随机种子；留空或按模型默认随机。')
    expect(seed).toContain('0')
    // Already-complete Chinese text is not duplicated.
    expect(canvasParameterDescription('footnote', '右下角水印，最多 16 个 Unicode 字符；默认不添加。')).toBe('右下角水印，最多 16 个 Unicode 字符；默认不添加。')
  })

  it('provides structured voice_setting guidance and JSON examples for narrow raw audio fields', () => {
    const voice = audioParameterDescription('voice_setting', '音色与语音输出相关设置。')
    expect(voice).toContain('音色与语音输出相关设置。')
    expect(voice).toContain('voice_id')
    expect(voice).toContain('speed')
    expect(voice).toContain('vol')
    expect(voice).toContain('pitch')
    expect(voice).toContain('emotion')
    expect(voice).toContain('JSON 对象')
    const styles = audioParameterDescription('styles', '音乐曲风列表。')
    expect(styles).toContain('音乐曲风列表。')
    expect(styles).toContain('JSON 字符串数组')
    expect(styles).toContain('["pop", "rock"]')
    expect(audioJsonPlaceholder('voice_setting', 'object')).toContain('"voice_id"')
    expect(audioJsonPlaceholder('styles', 'array')).toBe('例如：["pop", "rock"]')
    expect(audioParameterDescription('voice_setting.speed', undefined)).toContain('语速')
  })
})
