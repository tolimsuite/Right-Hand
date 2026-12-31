import type { UserModelListItem } from '~/types/business-api'
import { qualityOptionLabel } from './parameterChoiceLabels'
import {
  canvasSchemaFieldTitle,
  canvasSchemaVisualRole,
  canvasVideoDurationControl,
  describeSchemaFieldValue,
  formatAreaTierLabel,
  schemaFieldDefault,
  videoAspectRatioDisplayLabel,
  type CanvasSchemaField,
} from './modelParameterSchema'

type MediaMode = 'image' | 'video' | 'text'

const CJK = /[\u3400-\u9fff]/

function sameChoice(left: unknown, right: unknown): boolean {
  return left === right || (left != null && right != null && typeof left !== 'object' && typeof right !== 'object' && String(left) === String(right))
}

function formatPixelSize(label: string): string {
  return label.replace(/^(\d+)\s*[x×*]\s*(\d+)$/i, '$1 × $2')
}

/** Human-readable Chinese/unit label for a quality, resolution or size value. */
export function canvasQualityValueLabel(value: unknown, explicitLabel?: string | null): string {
  const raw = String(value ?? '').trim()
  if (!raw) return ''
  const explicit = String(explicitLabel ?? '').trim()
  if (explicit && CJK.test(explicit)) return explicit
  if (/^auto$/i.test(raw)) return '自动'
  const mapped = qualityOptionLabel(raw)
  if (mapped) return mapped
  if (explicit && explicit !== raw) return explicit
  const areaTier = formatAreaTierLabel(raw)
  if (areaTier) return areaTier
  if (/^\d+(?:\.\d+)?[kp]$/i.test(raw)) return raw.toUpperCase()
  return formatPixelSize(raw)
}

/** Human-readable label for an aspect ratio value. */
export function canvasAspectRatioValueLabel(value: unknown, explicitLabel?: string | null): string {
  const text = String(value ?? '').trim()
  const label = String(explicitLabel ?? '').trim()
  if (label && CJK.test(label)) return label
  const normalized = text.toLowerCase()
  if (normalized === 'adaptive') return '自适应'
  if (normalized === 'auto') return '自动'
  if (label && label !== text) return label
  return videoAspectRatioDisplayLabel(value)
}

/** Compact Chinese duration label shared by chips (fixed durations stay short: "5s"). */
export function canvasDurationValueLabel(value: unknown, supportsAutomatic = false): string {
  if (value === undefined || value === null || value === '') return ''
  const numeric = Number(value)
  if (numeric === -1) return supportsAutomatic ? '自动时长' : '-1 秒'
  if (Number.isFinite(numeric)) {
    const rounded = Number.isInteger(numeric) ? String(numeric) : String(Number(numeric.toFixed(2)))
    return `${rounded}s`
  }
  return String(value)
}

function qualityLabel(field: CanvasSchemaField | undefined, value: unknown): string {
  const explicit = field?.choices?.find(option => sameChoice(option.value, value))?.label
  return canvasQualityValueLabel(value, explicit)
}

function aspectRatioLabel(field: CanvasSchemaField | undefined, value: unknown): string {
  const explicit = field?.choices?.find(option => sameChoice(option.value, value))?.label
  return canvasAspectRatioValueLabel(value, explicit)
}

function durationLabel(field: CanvasSchemaField | undefined, value: unknown): string {
  return canvasDurationValueLabel(value, Boolean(field && canvasVideoDurationControl(field).supportsAutomatic))
}

function countLabel(value: unknown, mode: MediaMode): string {
  return `${String(value)}${mode === 'video' ? '个' : '张'}`
}

function audioLabel(field: CanvasSchemaField | undefined, value: unknown): string {
  // Audio off is omitted entirely: chips never surface a bare "关闭" state.
  if (typeof value === 'boolean') return value ? '含音频' : ''
  if (value === undefined || value === null || value === '') return ''
  const normalized = String(value).trim().toLowerCase()
  if (normalized === 'false' || normalized === '0' || normalized === '关闭' || normalized === 'off' || normalized === 'none') return ''
  if (field && typeof value === 'string') {
    const choice = field.choices?.find(option => sameChoice(option.value, value))
    if (choice && /^(关闭|关|否|不开启)$/.test(String(choice.label ?? '').trim())) return ''
  }
  if (field) {
    const rendered = describeSchemaFieldValue(field, value)
    return /^(关闭|关|否|off)$/i.test(rendered.trim()) ? '' : rendered
  }
  return String(value)
}

/** Order shared by every schema-driven summary chip: ratio → quality/size → duration → count → audio. */
export function canvasSchemaSummaryLabel(
  model: UserModelListItem,
  fields: CanvasSchemaField[],
  values: Record<string, unknown>,
  mode: MediaMode,
): string {
  const visibleFields = fields.filter(field => !field.hidden && !field.forbidden)
  type Entry = { field: CanvasSchemaField; value: unknown }
  const effective = (field: CanvasSchemaField): unknown => {
    const explicit = values[field.name]
    if (explicit !== undefined && explicit !== null) return explicit
    if (field.forbidden) return undefined
    return schemaFieldDefault(model, field)
  }
  const topEntries: Entry[] = visibleFields.map(field => ({ field, value: effective(field) }))
  const nestedEntries: Entry[] = []
  for (const parent of visibleFields) {
    if (!parent.properties?.length) continue
    const parentValue = effective(parent)
    const object = parentValue && typeof parentValue === 'object' && !Array.isArray(parentValue) ? parentValue as Record<string, unknown> : {}
    for (const child of parent.properties) {
      if (child.hidden || child.forbidden) continue
      const value = object[child.name] !== undefined ? object[child.name] : schemaFieldDefault(model, child)
      if (value === undefined || value === null || value === '') continue
      nestedEntries.push({ field: child, value })
    }
  }
  const roleOf = (field: CanvasSchemaField) => canvasSchemaVisualRole(model, field)
  const valueOf = (entry: Entry | undefined) => entry?.value === undefined || entry?.value === null || entry?.value === '' ? undefined : entry?.value
  const pick = (...roles: string[]): Entry | undefined => {
    for (const role of roles) {
      const found = topEntries.find(entry => roleOf(entry.field) === role)
        ?? nestedEntries.find(entry => roleOf(entry.field) === role)
      if (found && valueOf(found) !== undefined) return found
    }
    return undefined
  }
  if (mode === 'text') {
    const parts: string[] = []
    for (const entry of topEntries) {
      const value = valueOf(entry)
      if (value === undefined || Array.isArray(value) || typeof value === 'object') continue
      // Text models expose several boolean switches with the same default. Never repeat a bare
      // "关闭" twice: show only values changed from the schema default, with the field label.
      if (sameChoice(value, schemaFieldDefault(model, entry.field))) continue
      const title = canvasSchemaFieldTitle(entry.field)
      const rendered = describeSchemaFieldValue(entry.field, value)
      const text = title && title !== rendered ? `${title} ${rendered}` : rendered
      if (!parts.includes(text)) parts.push(text)
      if (parts.length === 3) break
    }
    return parts.join(' ') || '默认'
  }
  const parts: string[] = []
  const push = (label: string | undefined) => {
    if (label && !parts.includes(label)) parts.push(label)
  }
  const ratio = pick('aspect-ratio')
  if (ratio) push(aspectRatioLabel(ratio.field, ratio.value))
  const quality = pick('quality')
  if (quality) push(qualityLabel(quality.field, quality.value))
  if (mode === 'video') {
    const duration = pick('duration', 'duration-default')
    if (duration) push(durationLabel(duration.field, duration.value))
  }
  const count = pick('count')
  if (count) push(countLabel(count.value, mode))
  if (mode === 'video') {
    const audio = pick('audio')
    if (audio) push(audioLabel(audio.field, audio.value))
  }
  if (!parts.length) {
    // Never surface technical/advanced fields (seed, pixel limits, session...) in the chip summary.
    const primaryRoles = mode === 'video'
      ? ['aspect-ratio', 'quality', 'duration', 'duration-default', 'count', 'audio', 'multi-shot']
      : ['aspect-ratio', 'quality', 'custom-size', 'negative-prompt', 'count']
    for (const role of primaryRoles) {
      const entry = topEntries.find(item => roleOf(item.field) === role) ?? nestedEntries.find(item => roleOf(item.field) === role)
      const field = entry?.field
      const value = valueOf(entry)
      if (!entry || !field || field.name === 'settings') continue
      if (value === undefined || value === null || value === '' || typeof value === 'object') continue
      if (role === 'aspect-ratio') push(aspectRatioLabel(field, value))
      else if (role === 'quality' || role === 'custom-size') push(qualityLabel(field, value))
      else if (role === 'duration' || role === 'duration-default') push(durationLabel(field, value))
      else if (role === 'count') push(countLabel(value, mode))
      else if (role === 'audio') push(audioLabel(field, value))
      else if (typeof value === 'boolean') push(value ? '开启' : '关闭')
      else push(String(value))
      if (parts.length === 3) break
    }
  }
  if (parts.length < 3) {
    const subjects = topEntries.find(entry => entry.field.name === 'subjects')?.value
    if (Array.isArray(subjects) && subjects.length) push(`${subjects.length}个主体`)
  }
  if (parts.length < 3) {
    const logoParam = topEntries.find(entry => entry.field.name === 'logo_param')?.value
    const rect = logoParam && typeof logoParam === 'object' && !Array.isArray(logoParam)
      ? (logoParam as Record<string, unknown>).logo_rect : undefined
    if (rect && typeof rect === 'object' && !Array.isArray(rect)) {
      const r = rect as Record<string, unknown>
      if (['x', 'y', 'width', 'height'].every(key => typeof r[key] === 'number')) {
        push(`标识位置 ${String(r.x)},${String(r.y)} · ${String(r.width)}×${String(r.height)}`)
      }
    }
  }
  return parts.join(' ') || '模型参数'
}
