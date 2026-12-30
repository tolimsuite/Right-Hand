/**
 * Display-only Chinese guidance for canvas model parameters.
 * Schema descriptions that are already Chinese stay authoritative; this dictionary only fills
 * empty/English descriptions and adds short constraint reminders where useful.
 */
const CHINESE = /[\u4e00-\u9fff]/

export const PARAMETER_FALLBACK_DESCRIPTIONS: Record<string, string> = {
  seed: '随机种子：用于复现生成结果，请输入整数；取值范围以模型为准（常见上限 2147483647）。留空或填 0 通常表示由模型随机生成，以模型说明为准。',
  footnote: '水印文字：添加在生成画面上的自定义文字水印（位置以模型为准），最多 16 个 Unicode 字符；留空表示不添加。',
  duration: '视频时长（单位：秒）：可选秒数或允许范围以当前模型为准；若模型仅提供一个时长则固定该时长，留空时沿用模型默认值。',
  durationSeconds: '视频时长（单位：秒）：可选秒数或允许范围以当前模型为准；若模型仅提供一个时长则固定该时长，留空时沿用模型默认值。',
  aspect_ratio: '画面比例（宽:高），例如 16:9、9:16、1:1；部分模型支持 auto/adaptive 由模型自动决定。',
  ratio: '画面比例（宽:高），例如 16:9、9:16、1:1；部分模型支持 auto/adaptive 由模型自动决定。',
  aspectRatio: '画面比例（宽:高），例如 16:9、9:16、1:1；部分模型支持 auto/adaptive 由模型自动决定。',
  resolution: '清晰度/分辨率档位：可选档位与默认值以当前模型为准，档位越高通常耗时和费用越高。',
  quality: '清晰度/分辨率档位：可选档位与默认值以当前模型为准，档位越高通常耗时和费用越高。',
  size: '输出尺寸：可选预设尺寸或按“宽x高”填写自定义尺寸（例如 1280x720）；部分模型支持 auto 自动选择。',
  n: '生成数量：一次生成的图片、视频或音频结果数量；可选范围与上限以当前模型为准。',
  expectedImageCount: '生成数量：一次生成的图片、视频或音频结果数量；可选范围与上限以当前模型为准。',
  audio: '音频开关：控制生成结果是否包含音频；开启为带声音输出，关闭为无声输出，可用性以当前模型为准。',
  generate_audio: '音频开关：控制生成结果是否包含音频；开启为带声音输出，关闭为无声输出，可用性以当前模型为准。',
  generate_audio_switch: '音频开关：控制生成结果是否包含音频；开启为带声音输出，关闭为无声输出，可用性以当前模型为准。',
  audioEnabled: '音频开关：控制生成结果是否包含音频；开启为带声音输出，关闭为无声输出，可用性以当前模型为准。',
  multi_shot: '多镜头：控制单次生成使用单镜头还是多镜头叙事；可选模式以当前模型为准。',
  multiShot: '多镜头：控制单次生成使用单镜头还是多镜头叙事；可选模式以当前模型为准。',
  generate_multi_clip_switch: '多镜头/多片段开关：控制是否一次生成多个镜头片段；具体效果以模型能力为准。',
  generation_mode: '生成模式：选择写实、非写实、参考生成、组图或局部编辑等模式；不同模式会影响可用参数与计费。',
  negative_prompt: '反向提示词：描述不希望出现在生成结果中的内容（物体、风格、文字等）；留空表示不限制。',
  negativePrompt: '反向提示词：描述不希望出现在生成结果中的内容（物体、风格、文字等）；留空表示不限制。',
  watermark: '水印：控制是否添加水印标识；具体水印类型、位置与默认状态以模型说明为准。',
  aigc_watermark: 'AIGC 水印：控制是否在生成结果中添加 AIGC 标识或音频末尾标记；具体形式以模型说明为准。',
  revise: '智能改写：开启后由模型自动润色或改写提示词，关闭则按原始提示词生成；默认状态以模型为准。',
  moderation: '内容审核：控制是否启用生成内容安全审核；开启/关闭效果以模型与平台约定为准。',
  input_moderation: '输入审核：控制是否对输入提示词或参考素材进行安全审核。',
  enable_implicit_label: 'AIGC 隐式标识：控制是否写入隐式 AIGC 元数据标识；具体字段由服务端与模型要求决定。',
  implicit_label: '自定义 AIGC 标识：配置隐式标识中的服务提供者编号（producer_id）与业务追踪标识（produce_id）等信息，字段结构以模型要求为准。',
  background: '背景：选择透明、不透明或自动背景；透明背景通常需要配合支持透明的输出格式。',
  output_format: '输出格式：生成结果的文件封装格式（如 png、jpeg、mp4 等）；可用格式以当前模型为准。',
  output_compression: '输出压缩率：控制输出图片或视频的压缩程度，数值范围以当前模型声明为准。',
  result_type: '生成类型：选择单张或系列组图（single/series）；系列模式会启用组图张数等设置。',
  series_amount: '组图张数：系列模式下生成的图片数量（2–10 或 auto）；可选值与默认值以当前模型为准。',
  length: '页面/内容长度：长图或长文场景的长度档位（如 short、medium、long）；可选档位以模型为准。',
  dynamic_range: '动态范围：选择 SDR 或 HDR 输出；HDR 可提供更高明暗层次，可能与部分分辨率或能力互斥。',
  skill: '生成场景：选择长图等模型的场景类型（例如电商详情页、网页设计）；不同场景会影响可用参考图与输出结构。',
  settings: '输出设置：该模型的高级输出选项集合（如生成类型、张数、清晰度、比例等），按字段分别设置即可。',
  options: '高级选项：模型提供的可选技术配置；如已由适配器按默认值处理可保持默认。',
  styles: '音乐风格列表：填写 JSON 字符串数组，例如 ["pop", "rock"]；留空由模型自动决定或按默认风格生成。',
  voice_setting: '音色与语音合成设置：常用字段包括 voice_id（音色 ID，必填）、speed（语速）、vol（音量）、pitch（音调）、emotion（情绪）等；请填写合法的 JSON 对象。',
  voice_id: '音色 ID：指定当前语音合成使用的音色标识，具体可选值以模型或账号音色库为准。',
  speed: '语速：控制语音合成速度，取值范围以当前模型声明为准。',
  vol: '音量：控制音频输出音量，取值范围以当前模型声明为准。',
  pitch: '音调/音高：控制音频音高偏移，取值范围以当前模型声明为准。',
  emotion: '情绪：指定语音合成或演唱的情绪风格，可选值以当前模型为准。',
  camera_movement: '镜头运动：描述或设置镜头运动方式，例如推、拉、摇、移等；具体格式与可选值以模型说明为准。',
  payload: '扩展参数：透传给上游模型的可选参数集合；请按模型文档填写合法 JSON。',
  watermark_info: '水印设置：配置水印开关及相关位置、样式参数；具体字段以模型要求为准。',
  logo_param: '标识设置：配置模型标识或水印的位置与尺寸参数；具体字段以模型要求为准。',
  extra: '扩展参数：模型提供的附加配置对象，按需填写。',
  use_search_tool: '联网搜索：控制是否启用模型联网搜索能力及调用参数。',
  voice_modify: '声音修饰：音效与声音修饰配置对象；已由适配器处理时无需手动填写。',
  audio_setting: '音频输出设置：采样率、格式、码率等参数对象；已由适配器按默认值处理时无需手动填写。',
  pronunciation_dict: '发音词典：自定义词语发音规则对象；已由适配器处理时无需手动填写。',
}

const SUPPLEMENTAL_NOTES: Record<string, string> = {
  footnote: '最多 16 个 Unicode 字符。',
  seed: '请输入整数；范围以模型为准，留空或填 0 通常表示随机。',
  voice_setting: '常用字段：voice_id（音色 ID，必填）、speed（语速）、vol（音量）、pitch（音调）、emotion（情绪）等；请填写合法的 JSON 对象。',
  styles: '请填写 JSON 字符串数组，例如 ["pop", "rock"]。',
}

function nameFromPath(path?: string): string {
  return String(path ?? '').split('.').filter(part => part && !/^\d+$/.test(part)).at(-1) ?? ''
}

function needsSupplement(name: string, raw: string): boolean {
  if (name === 'footnote') return !/16/.test(raw)
  if (name === 'seed') return !/请输入整数/.test(raw)
  if (name === 'voice_setting') return !raw.includes('voice_id')
  if (name === 'styles') return !/JSON/.test(raw)
  return false
}

/** Resolve the visible Chinese description for a model parameter field. */
export function canvasParameterDescription(name: string, description?: string | null): string | undefined {
  const raw = typeof description === 'string' ? description.trim() : ''
  const fallback = PARAMETER_FALLBACK_DESCRIPTIONS[name]
  if (raw && CHINESE.test(raw)) {
    const note = SUPPLEMENTAL_NOTES[name]
    if (note && needsSupplement(name, raw)) return `${raw} ${note}`
    return raw
  }
  if (fallback) return fallback
  if (raw) return raw
  return undefined
}

/** Audio fields can be addressed by dotted path; resolve using the leaf field name. */
export function audioParameterDescription(pathOrName: string, description?: string | null): string | undefined {
  const name = pathOrName.includes('.') ? nameFromPath(pathOrName) : pathOrName
  return canvasParameterDescription(name || pathOrName, description)
}

/** Helpful placeholder examples for raw JSON audio fields instead of a blank textarea. */
export function audioJsonPlaceholder(pathOrName: string, type: string): string {
  const name = pathOrName.includes('.') ? nameFromPath(pathOrName) : pathOrName
  if (name === 'voice_setting' || name === 'voice_modify') {
    return '例如：{"voice_id":"your-voice-id","speed":1.0,"vol":1.0,"pitch":0,"emotion":"neutral"}'
  }
  if (name === 'styles') return '例如：["pop", "rock"]'
  if (name === 'audio_setting') return '例如：{"sample_rate":24000,"format":"mp3"}'
  if (name === 'pronunciation_dict') return '例如：{"word":[{"tone":1}]}'
  return type === 'array' ? '例如：["value1", "value2"]' : '例如：{"key":"value"}'
}
