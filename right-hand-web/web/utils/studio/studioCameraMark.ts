export type StudioCameraMarkKind = 'motion' | 'technique' | 'shot_size' | 'camera_angle'

export interface StudioCameraMark {
  id: string
  kind: StudioCameraMarkKind
  optionKey: string
  label: string
  description?: string
}

export interface StudioCameraMarkDraft {
  kind: StudioCameraMarkKind
  optionKey: string
  label: string
  description?: string
}

const CAMERA_MARK_PATTERN = /^\{\{camera:([^|{}]+)\|(motion|technique|shot_size|camera_angle)\|([^|{}]*)\|([^|{}]*)(?:\|([^{}]*))?\}\}/

const CAMERA_MARK_DISPLAY_PREFIX = '{{camera'
const CAMERA_MARK_DISPLAY_FALLBACK = '镜头'

let cameraMarkSerial = 0

export function createStudioCameraMarkId(): string {
  cameraMarkSerial += 1
  return `camera_${Date.now().toString(36)}_${cameraMarkSerial.toString(36)}`
}

export function studioCameraMarkToken(mark: StudioCameraMark): string {
  const description = mark.description ? `|${encodeURIComponent(mark.description)}` : ''
  return `{{camera:${encodeURIComponent(mark.id)}|${mark.kind}|${encodeURIComponent(mark.optionKey)}|${encodeURIComponent(mark.label)}${description}}}`
}

export function readStudioCameraMarkAt(
  prompt: string,
  index: number
): { mark: StudioCameraMark; length: number } | { raw: string } | null {
  if (!prompt.startsWith('{{camera:', index)) return null
  const match = CAMERA_MARK_PATTERN.exec(prompt.slice(index))
  if (!match) return null
  try {
    const mark: StudioCameraMark = {
      id: decodeURIComponent(match[1]),
      kind: match[2] as StudioCameraMarkKind,
      optionKey: decodeURIComponent(match[3]),
      label: decodeURIComponent(match[4]),
      ...(match[5] ? { description: decodeURIComponent(match[5]) } : {})
    }
    if (!mark.id || !mark.label) return { raw: match[0] }
    return { mark, length: match[0].length }
  } catch {
    return { raw: match[0] }
  }
}

export function listStudioCameraMarks(prompt: string): StudioCameraMark[] {
  const marks: StudioCameraMark[] = []
  let index = 0
  while (index < prompt.length) {
    const token = readStudioCameraMarkAt(prompt, index)
    if (token && 'mark' in token) {
      marks.push(token.mark)
      index += token.length
      continue
    }
    index += 1
  }
  return marks
}

function decodeCameraMarkText(value: string | undefined): string | undefined {
  if (!value) return undefined
  try {
    return decodeURIComponent(value)
  } catch {
    return undefined
  }
}

function damagedCameraMarkDisplayText(raw: string): string {
  const inner = raw.replace(/^\{\{/, '').replace(/\}\}$/, '')
  const payload = inner.startsWith('camera:') ? inner.slice('camera:'.length) : ''
  const fields = payload.split('|')
  const description = fields.length >= 5 ? decodeCameraMarkText(fields.slice(4).join('|'))?.trim() : undefined
  if (description) return description
  const label = decodeCameraMarkText(fields[3])?.trim()
  return label || CAMERA_MARK_DISPLAY_FALLBACK
}

// Display-only projection; never write the result back to the stored prompt.
export function formatStudioPromptForDisplay(prompt: string | null | undefined): string {
  if (typeof prompt !== 'string' || !prompt.includes(CAMERA_MARK_DISPLAY_PREFIX)) return prompt || ''
  let result = ''
  let index = 0
  while (index < prompt.length) {
    const start = prompt.indexOf(CAMERA_MARK_DISPLAY_PREFIX, index)
    if (start < 0) {
      result += prompt.slice(index)
      break
    }
    result += prompt.slice(index, start)
    const token = readStudioCameraMarkAt(prompt, start)
    if (token && 'mark' in token) {
      result += token.mark.description?.trim() || token.mark.label.trim() || CAMERA_MARK_DISPLAY_FALLBACK
      index = start + token.length
      continue
    }
    const close = prompt.indexOf('}}', start + 2)
    const end = close < 0 ? prompt.length : close + 2
    result += damagedCameraMarkDisplayText(prompt.slice(start, end))
    index = end
  }
  return result
}

/** 画布只使用后台中文提示词；旧标记需重新选择以补齐描述。 */
export function studioPromptForModel(prompt: string): string {
  let result = ''
  let index = 0
  while (index < prompt.length) {
    const token = readStudioCameraMarkAt(prompt, index)
    if (token && 'mark' in token) {
      const description = token.mark.description?.trim()
      if (!description) throw new Error(`请重新选择“${token.mark.label}”，补齐后台中文提示词`)
      result += description
      index += token.length
      continue
    }
    if (token && 'raw' in token) throw new Error('镜头标记已损坏，请删除损坏标记或重新选择镜头后再提交')
    result += prompt[index]
    index += 1
  }
  if (result.includes(CAMERA_MARK_DISPLAY_PREFIX)) throw new Error('镜头标记不完整，请删除损坏标记或重新选择镜头后再提交')
  return result
}

export function studioCameraMarkParameters(prompt: string): { motion?: string; shootingTechnique?: string } {
  const marks = listStudioCameraMarks(prompt)
  const motion = marks.filter((mark) => mark.kind === 'motion').map((mark) => mark.label).join('、')
  const shootingTechnique = marks.filter((mark) => mark.kind === 'technique').map((mark) => mark.label).join('、')
  return {
    ...(motion ? { motion } : {}),
    ...(shootingTechnique ? { shootingTechnique } : {})
  }
}
