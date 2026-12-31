/** Field-level Chinese display labels. Wire values are never changed; only user-visible text is localized. */
type LabelMap = Record<string, string>

const LANGUAGE_LABELS: LabelMap = {
  zh: '中文', en: '英语', ja: '日语', de: '德语', fr: '法语', ko: '韩语', ru: '俄语', uk: '乌克兰语',
  pt: '葡萄牙语', it: '意大利语', es: '西班牙语', id: '印度尼西亚语', nl: '荷兰语', tr: '土耳其语',
  fil: '菲律宾语', ms: '马来语', el: '希腊语', fi: '芬兰语', hr: '克罗地亚语', sk: '斯洛伐克语',
  pl: '波兰语', sv: '瑞典语', hi: '印地语', bg: '保加利亚语', ro: '罗马尼亚语', ar: '阿拉伯语',
  cs: '捷克语', da: '丹麦语', ta: '泰米尔语', hun: '匈牙利语', vi: '越南语', th: '泰语', yue: '粤语',
}

const FIELD_LABELS: Record<string, LabelMap> = {
  aspect_ratio: { auto: '自动' },
  aspectRatio: { auto: '自动' },
  ratio: { auto: '自动', adaptive: '自适应' },
  audio: { original: '保留原声', off: '关闭', native: '原生音频' },
  dynamic_range: { sdr: '标准动态范围', hdr: '高动态范围' },
  character_orientation: { image: '与参考图一致', video: '与参考视频一致' },
  length: { short: '短', medium: '中', long: '长' },
  skill: { ecommerce: '电商详情页', webpage: '网页设计' },
  result_type: { single: '单图', series: '组图' },
  series_amount: { auto: '自动' },
  movement_amplitude: { auto: '自动', small: '小幅', medium: '中幅', large: '大幅' },
  audio_type: { all: '全部', speech_only: '仅人声', sound_effect_only: '仅音效' },
  background: { transparent: '透明', opaque: '不透明', auto: '自动' },
  gender: { female: '女声', male: '男声' },
  output_format: { jpeg: 'JPEG 图片', png: 'PNG 图片', webp: 'WebP 图片', avif: 'AVIF 图片', hex: '十六进制', url: '链接地址' },
  response_format: { url: 'URL 链接', b64_json: 'Base64 JSON', hex: '十六进制' },
  audioFormat: { mp3: 'MP3', wav: 'WAV', pcm: 'PCM', ogg_opus: 'OGG Opus' },
  voice_encode_format: { auto: '自动', pcm: 'PCM', wav: 'WAV', ogg: 'OGG', mp3: 'MP3' },
  style: { general: '通用', anime: '动漫' },
  subtitle_type: { sentence: '按句', word: '按词' },
  src_language: LANGUAGE_LABELS,
  dst_language: LANGUAGE_LABELS,
  enable_ir: { '0': '关闭', '1': '标准', '2': '高级' },
  frame_rate: { '25': '25 fps', '50': '50 fps' },
  logo_add: { '0': '不添加标识', '1': '添加标识' },
  generation_mode: {
    single_realistic: '写实单图', single_non_realistic: '非写实单图', single_non_local_edit: '参考生成', single_local_edit: '局部编辑',
    multi: '组图', transparent_normal: '透明素材', transparent_local_edit: '透明抠取主体',
  },
}

/** Fallback only for values whose meaning is unambiguous across fields. */
const COMMON_LABELS: LabelMap = {
  auto: '自动', adaptive: '自适应', single: '单图', series: '组图',
  native: '原生音频', original: '保留原声', off: '关闭',
  sdr: '标准动态范围', hdr: '高动态范围',
  ecommerce: '电商详情页', webpage: '网页设计',
  short: '短', medium: '中', long: '长',
  transparent: '透明', opaque: '不透明',
  general: '通用', anime: '动漫', sentence: '按句', word: '按词',
  all: '全部', speech_only: '仅人声', sound_effect_only: '仅音效',
  female: '女声', male: '男声',
}

const CJK = /[\u3400-\u9fff]/

/** Canonical Chinese wording for quality preset wire values (only display; wire value is unchanged). */
export const QUALITY_VALUE_LABELS: LabelMap = {
  standard: '标准',
  basic: '基础',
  normal: '标准',
  default: '标准',
  high: '高品质模式',
  high_quality: '高品质模式',
  'high-quality': '高品质模式',
  premium: '高品质模式',
}

const QUALITY_FIELDS = new Set(['quality', 'resolution', 'size', 'area'])

export function qualityOptionLabel(value: unknown): string | undefined {
  const key = wireKey(value).toLowerCase()
  return QUALITY_VALUE_LABELS[key]
}

function wireKey(value: unknown): string {
  if (typeof value === 'boolean') return value ? 'true' : 'false'
  return String(value ?? '').trim()
}

/**
 * 字段级 {value,label} 中文显示。Heart/override 已提供中文 label 时优先保留；
 * 否则使用字段语义映射；布尔固定用开启/关闭。提交始终使用原始 value。
 */
export function parameterChoiceLabel(fieldName: string, value: string | number | boolean, explicitLabel?: string): string {
  if (typeof value === 'boolean') return value ? '开启' : '关闭'
  const explicit = explicitLabel?.trim()
  if (explicit && CJK.test(explicit)) return explicit
  const key = wireKey(value)
  if (QUALITY_FIELDS.has(fieldName)) {
    const quality = qualityOptionLabel(value)
    if (quality) return quality
  }
  const field = FIELD_LABELS[fieldName]
  if (field && field[key]) return field[key]
  if (COMMON_LABELS[key]) return COMMON_LABELS[key]
  // 已带中文的 override label 即使不含 CJK（如数字+单位）也应保留其非 wire 文本。
  if (explicit && explicit !== key && explicit.toUpperCase() !== key.toUpperCase()) return explicit
  return key
}

/** Chinese labels for values that are not represented by a {value,label} choice list. */
export function parameterNamedValueLabel(fieldName: string, value: unknown): string | undefined {
  if (value === undefined || value === null) return undefined
  const key = wireKey(value)
  if (QUALITY_FIELDS.has(fieldName)) {
    const quality = qualityOptionLabel(value)
    if (quality) return quality
  }
  return FIELD_LABELS[fieldName]?.[key] ?? COMMON_LABELS[key] ?? key
}
