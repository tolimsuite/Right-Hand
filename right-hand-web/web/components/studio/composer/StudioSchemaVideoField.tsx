'use client'

import { useEffect, useState, type ReactNode } from 'react'
import type { UserModelListItem } from '~/types/business-api'
import { AspectRatioShape } from '@/components/common/aspect-ratio-picker/AspectRatioPickerPopover'
import {
  canvasSchemaFieldAllowsCustomSize,
  canvasSchemaFieldTitle,
  canvasSchemaRequiredFieldMessage,
  canvasSchemaVisualRole,
  canvasVideoDurationControl,
  formatAreaTierLabel,
  schemaFieldDefault,
  videoAspectRatioDisplayLabel,
  type CanvasSchemaChoice,
  type CanvasSchemaField,
  type CanvasSchemaVisualRole,
} from '~/utils/studio/modelParameterSchema'
import { ParamGroup, StudioVideoDurationSlider, formatQualityLabel } from './studioParamsPrimitives'
import { qualityOptionLabel } from '~/utils/studio/parameterChoiceLabels'
import './studio-schema-params.css'

type MediaMode = 'image' | 'video' | 'text'

// Fixed media templates: only the role decides the slot, never the model code.
// Image: 比例 → 生成品质 → 自定义尺寸 → 生成数量（主参数最下方）。
// Video: 比例 → 视频时长 → 生成品质（与 WAND-Vega-Video 标准面板一致）。
const IMAGE_PRIMARY: CanvasSchemaVisualRole[] = ['aspect-ratio', 'quality', 'custom-size', 'count']
const VIDEO_PRIMARY: CanvasSchemaVisualRole[] = ['aspect-ratio', 'duration', 'duration-default', 'quality']

/** Fixed unified one-line descriptions for the standard template groups; model schema text is never shown. */
const STANDARD_DESCRIPTIONS: Partial<Record<CanvasSchemaVisualRole, string>> = {
  'aspect-ratio': '输出画面的宽高比例。',
  duration: '生成内容的时长。',
  'duration-default': '生成内容的时长。',
  quality: '生成结果的清晰度或分辨率。',
}

const FREE_FORM_RATIO_PRESETS = ['1:1', '16:9', '9:16', '4:3', '3:4']

function templateRank(mode: MediaMode, role: CanvasSchemaVisualRole): number {
  const order = mode === 'video' ? VIDEO_PRIMARY : IMAGE_PRIMARY
  const index = order.indexOf(role)
  return index < 0 ? order.length : index
}

/** Nested provider settings keep the image generation count as the final control in the group. */
function nestedFieldRank(mode: MediaMode, role: CanvasSchemaVisualRole): number {
  if (mode === 'image' && role === 'count') return IMAGE_PRIMARY.length + 1
  return templateRank(mode, role)
}

const FIELD_CHOICE_LABELS: Record<string, Record<string, string>> = {
  generation_mode: {
    single_realistic: '写实单图', single_non_realistic: '非写实单图',
    single_non_local_edit: '参考生成', single_local_edit: '局部编辑',
    multi: '组图', transparent_normal: '透明素材', transparent_local_edit: '透明抠取主体',
  },
  enable_ir: { '0': '关闭', '1': '标准', '2': '高级' },
  frame_rate: { '25': '25 fps', '50': '50 fps' },
  logo_add: { '0': '不添加标识', '1': '添加标识' },
  audio_type: { all: '全部音频', speech_only: '仅语音', sound_effect_only: '仅音效' },
  multi_shot: { single: '单镜头', multi: '多镜头', 'true': '多镜头', 'false': '单镜头' },
  generate_multi_clip_switch: { 'true': '多镜头', 'false': '单镜头' },
  result_type: { single: '单张', series: '组图' },
  length: { short: '短', medium: '中', long: '长' },
  dynamic_range: { sdr: 'SDR', hdr: 'HDR' },
  skill: { ecommerce: '电商详情页', webpage: '网页设计' },
  series_amount: { auto: '自动' },
}

/** Display-only placeholder; no explanatory hint paragraphs are ever rendered in the panel. */
function basicTextGuidance(field: CanvasSchemaField, defaultValue: unknown): { placeholder: string } {
  if (defaultValue !== undefined) return { placeholder: '默认 ' + String(defaultValue) }
  return { placeholder: field.required ? '请填写' : '请输入' + canvasSchemaFieldTitle(field) }
}

function modeOf(model: UserModelListItem, mediaKind?: MediaMode): MediaMode {
  if (mediaKind) return mediaKind
  return model.modelType === 'video' ? 'video' : model.modelType === 'image' ? 'image' : 'text'
}

function numericValue(value: unknown): number | undefined {
  if (typeof value === 'number' && Number.isFinite(value)) return value
  if (typeof value === 'string' && value.trim() && Number.isFinite(Number(value))) return Number(value)
  return undefined
}

function isBlank(value: unknown) {
  return value === undefined || value === null || (typeof value === 'string' && !value.trim())
}

/** Explicit modelParameters first, then the schema defaultValue. Forbidden defaults are never shown. */
function effectiveValue(model: UserModelListItem, field: CanvasSchemaField, values: Record<string, unknown>): unknown {
  const explicit = values[field.name]
  if (explicit !== undefined && explicit !== null) return explicit
  if (field.forbidden) return undefined
  return schemaFieldDefault(model, field)
}

function parameterId(model: UserModelListItem, field: CanvasSchemaField) {
  return 'studio-schema-' + model.modelCode + '-' + field.name
}

function SchemaError({ field, error }: { field: CanvasSchemaField; error?: string }) {
  if (field.forbidden) return <p role="alert" className="studio-schema-param__error">当前参数组合不支持此项，请恢复模型默认后重新选择</p>
  if (!error) return null
  return <p role="alert" className="studio-schema-param__error">{error}</p>
}

function RequiredHint({ field, effective, text = '请选择' }: { field: CanvasSchemaField; effective: unknown; text?: string }) {
  if (!field.required || field.forbidden || effective !== undefined) return null
  return <span className="studio-schema-required-hint">{text}</span>
}

function defaultDisplayText(defaultValue: unknown) {
  return typeof defaultValue === 'string' ? defaultValue : JSON.stringify(defaultValue)
}

function JsonSchemaValue({ field, value, defaultValue, disabled, onChange }: { field: CanvasSchemaField; value: unknown; defaultValue?: unknown; disabled?: boolean; onChange: (value: unknown) => void }) {
  const serialized = value === undefined ? '' : JSON.stringify(value, null, 2)
  const [draft, setDraft] = useState(serialized)
  const [error, setError] = useState('')
  useEffect(() => { setDraft(serialized); setError('') }, [serialized])
  const commit = () => {
    if (!draft.trim()) { setError(''); onChange(undefined); return }
    try {
      const parsed: unknown = JSON.parse(draft)
      if ((field.type === 'array' && !Array.isArray(parsed)) || (field.type === 'object' && (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)))) {
        setError(field.type === 'array' ? '请输入 JSON 数组' : '请输入 JSON 对象')
        return
      }
      setError('')
      onChange(parsed)
    } catch { setError('JSON 格式有误，未保存') }
  }
  return <>
    <textarea className="studio-schema-textarea" rows={3} aria-label={field.label} value={draft} disabled={disabled}
      placeholder={value !== undefined ? '' : defaultValue !== undefined ? '默认 ' + defaultDisplayText(defaultValue) : field.required ? '请填写 JSON' : ''} title={field.description}
      onChange={event => setDraft(event.target.value)} onBlur={commit} />
    {error ? <p role="alert" className="studio-schema-param__error">{error}</p> : null}
  </>
}

function splitSubjectAliases(text: string): string[] | undefined {
  const aliases = [...new Set(text.split(/[,，\\s]+/).map(value => value.trim().replace(/^@/, '')).filter(Boolean))]
  return aliases.length ? aliases : undefined
}

/** Structured named-reference editor. Values are canvas aliases, never raw URLs; the server resolves them to trusted URLs. */
function SubjectsEditor({ field, rawValue, disabled, error, onChange }: {
  field: CanvasSchemaField
  rawValue: unknown
  disabled?: boolean
  error?: string
  onChange: (value: unknown) => void
}) {
  const rows = Array.isArray(rawValue)
    ? rawValue.filter(value => value && typeof value === 'object' && !Array.isArray(value)) as Record<string, unknown>[]
    : []
  const replace = (next: Record<string, unknown>[]) => onChange(next.length ? next : undefined)
  const update = (index: number, key: string, value: unknown) => replace(rows.map((row, rowIndex) => {
    if (rowIndex !== index) return row
    const next = { ...row }
    if (value === undefined) delete next[key]
    else next[key] = value
    return next
  }))
  const title = canvasSchemaFieldTitle(field) + (field.required ? ' *' : '')
  return <ParamGroup title={title} fieldName={field.name} role="subjects" titleAttr={field.description}>
    <div className="studio-schema-subjects">
      {rows.map((row, index) => <div key={index} className="studio-schema-subject" data-subject-index={index}>
        <div className="studio-schema-subject__head"><strong>主体 {index + 1}</strong>
          <button type="button" aria-label={'移除主体 ' + (index + 1)} disabled={disabled}
            onClick={() => replace(rows.filter((_, rowIndex) => rowIndex !== index))}>移除</button></div>
        <label>主体名称<input className="studio-schema-input" type="text" aria-label={'主体 ' + (index + 1) + ' 名称'} disabled={disabled}
          placeholder="例如 girl" value={row.name == null ? '' : String(row.name)}
          onChange={event => update(index, 'name', event.target.value)} /></label>
        <label>图片引用名称<input className="studio-schema-input" type="text" aria-label={'主体 ' + (index + 1) + ' 图片引用名称'} disabled={disabled}
          placeholder="例如 girl_img（多个用逗号分隔）" value={Array.isArray(row.images) ? row.images.join(', ') : ''}
          onChange={event => update(index, 'images', splitSubjectAliases(event.target.value))} /></label>
        <label>视频引用名称<input className="studio-schema-input" type="text" aria-label={'主体 ' + (index + 1) + ' 视频引用名称'} disabled={disabled}
          placeholder="例如 girl_move（多个用逗号分隔）" value={Array.isArray(row.videos) ? row.videos.join(', ') : ''}
          onChange={event => update(index, 'videos', splitSubjectAliases(event.target.value))} /></label>
        <label>音色 ID（可选）<input className="studio-schema-input" type="text" aria-label={'主体 ' + (index + 1) + ' 音色 ID'} disabled={disabled}
          placeholder="例如 voice-1" value={row.voice_id == null ? '' : String(row.voice_id)}
          onChange={event => update(index, 'voice_id', event.target.value || undefined)} /></label>
      </div>)}
      <button type="button" className="studio-schema-subjects__add" disabled={disabled}
        onClick={() => replace([...rows, { name: '' }])}>添加主体</button>
    </div>
    <SchemaError field={field} error={error} />
  </ParamGroup>
}

function ObjectFieldsEditor({ model, field, rawValue, disabled, errors, errorPath, bare = false, onChange }: {
  model: UserModelListItem
  field: CanvasSchemaField
  rawValue: unknown
  disabled?: boolean
  errors?: Record<string, string>
  errorPath?: string
  /** Provider settings containers are flattened into the media template without an extra group title. */
  bare?: boolean
  onChange: (value: unknown) => void
}) {
  const children = field.properties ?? []
  const source = rawValue && typeof rawValue === 'object' && !Array.isArray(rawValue) ? rawValue as Record<string, unknown> : {}
  const mode = modeOf(model)
  const order = mode === 'video' ? VIDEO_PRIMARY : IMAGE_PRIMARY
  // Provider settings containers keep only media-template controls or genuinely required fields.
  const templateChildren = children.filter(child => !child.hidden && !child.forbidden && (
    order.includes(canvasSchemaVisualRole(model, child))
    || (child.required && child.defaultValue === undefined)))
  const orderedChildren = [...templateChildren].sort((left, right) =>
    nestedFieldRank(mode, canvasSchemaVisualRole(model, left)) - nestedFieldRank(mode, canvasSchemaVisualRole(model, right)))
  // Nested count fields (for example Kling image settings.n) declare their own 1–9 range;
  // the top-level single-image maxOutputCount must not narrow them.
  const nestedModel = { ...model, maxOutputCount: undefined, defaultOutputCount: undefined }
  const title = canvasSchemaFieldTitle(field) + (field.required ? ' *' : '')
  const write = (name: string, next: unknown) => {
    const merged: Record<string, unknown> = { ...source }
    for (const child of children) {
      if (merged[child.name] !== undefined) continue
      const defaultValue = schemaFieldDefault(model, child)
      if (defaultValue !== undefined && defaultValue !== null && defaultValue !== '') merged[child.name] = defaultValue
    }
    if (next === undefined) delete merged[name]
    else merged[name] = next
    onChange(Object.keys(merged).length ? merged : undefined)
  }
  if (!orderedChildren.length) return null
  const body = <div className="studio-schema-object-fields">
    {orderedChildren.map(child => {
      const raw = source[child.name]
      const effective = raw !== undefined ? raw : schemaFieldDefault(model, child)
      const childPath = (errorPath ? errorPath + '.' : '') + child.name
      return <OtherFieldEditor key={child.name} model={nestedModel} field={child} effective={effective} rawValue={raw} disabled={disabled}
        error={errors?.[childPath]} allErrors={errors} errorPath={childPath}
        onChange={(next) => write(child.name, next)} />
    })}
  </div>
  if (bare) return <div className="studio-schema-object-fields-wrap" data-studio-model-param={field.name} data-schema-role="object-fields">{body}</div>
  return <ParamGroup title={title} fieldName={field.name} role="object-fields" titleAttr={field.description}>
    {body}
    <SchemaError field={field} />
  </ParamGroup>
}

function BasicSchemaInput({ model, field, value, disabled, id, onChange }: {
  model: UserModelListItem
  field: CanvasSchemaField
  value: unknown
  disabled?: boolean
  id: string
  onChange: (value: unknown) => void
}) {
  const defaultValue = schemaFieldDefault(model, field)
  if (canvasSchemaVisualRole(model, field) === 'negative-prompt') {
    return <NegativePromptInput model={model} field={field} value={value} disabled={disabled} id={id} onChange={onChange} />
  }
  if (field.kind === 'json') return <JsonSchemaValue field={field} value={value} defaultValue={defaultValue} disabled={disabled} onChange={onChange} />
  if (field.kind === 'number') {
    return <>
      <input id={id} className="studio-schema-input" type="number" aria-label={field.label}
        value={typeof value === 'number' || typeof value === 'string' ? value : ''}
        min={field.minimum} max={field.maximum} step={field.step ?? 'any'} disabled={disabled}
        placeholder={defaultValue === undefined ? (field.required ? '请填写' : '可留空') : '默认 ' + String(defaultValue)}
        onChange={event => {
          const raw = event.target.value
          if (raw === '') onChange(undefined)
          else {
            const numeric = Number(raw)
            onChange(Number.isFinite(numeric) ? numeric : raw)
          }
        }} />
    </>
  }
  const guidance = basicTextGuidance(field, defaultValue)
  return <input id={id} className="studio-schema-input" type="text" aria-label={field.label}
    value={value == null ? '' : String(value)} disabled={disabled}
    placeholder={guidance.placeholder}
    title={field.description}
    onChange={event => onChange(event.target.value || undefined)} />
}

function NegativePromptInput({ model, field, value, disabled, id, onChange }: {
  model: UserModelListItem
  field: CanvasSchemaField
  value: unknown
  disabled?: boolean
  id: string
  onChange: (value: unknown) => void
}) {
  const [expanded, setExpanded] = useState(false)
  const guidance = basicTextGuidance(field, schemaFieldDefault(model, field))
  return <div className="studio-schema-negative-prompt">
    <textarea id={id} className={'studio-schema-textarea' + (expanded ? ' studio-schema-textarea--expanded' : '')}
      rows={expanded ? 8 : 3} aria-label={canvasSchemaFieldTitle(field)} value={value == null ? '' : String(value)} disabled={disabled}
      placeholder={guidance.placeholder} title={field.description}
      onChange={event => onChange(event.target.value || undefined)} />
    <div className="studio-schema-negative-prompt__footer">
      <span />
      <button type="button" className="studio-schema-negative-prompt__toggle" aria-expanded={expanded} aria-controls={id}
        onClick={() => setExpanded(open => !open)}>{expanded ? '收起' : '拉高输入框'}</button>
    </div>
  </div>
}

function NegativePromptGroup({ model, field, effective, disabled, error, onChange }: {
  model: UserModelListItem
  field: CanvasSchemaField
  effective: unknown
  disabled?: boolean
  error?: string
  onChange: (value: unknown) => void
}) {
  return <ParamGroup title={'反向提示词' + (field.required ? ' *' : '')} fieldName={field.name} role="negative-prompt" titleAttr={field.description}>
    <NegativePromptInput model={model} field={field} value={effective} disabled={disabled} id={parameterId(model, field)} onChange={onChange} />
    <SchemaError field={field} error={error} />
  </ParamGroup>
}

function qualityDisplayLabel(value: unknown): string {
  const mapped = qualityOptionLabel(value)
  if (mapped) return mapped
  const areaTier = formatAreaTierLabel(value)
  if (areaTier) return areaTier
  const raw = String(value ?? '')
  if (/^\d+(?:\.\d+)?[kp]$/i.test(raw.trim())) return formatQualityLabel(raw.trim().toUpperCase())
  return formatQualityLabel(raw)
}

function choiceLabel(role: CanvasSchemaVisualRole | 'watermark', field: CanvasSchemaField, choice: CanvasSchemaChoice): string {
  const explicit = choice.label && !(typeof choice.value === 'boolean' && (choice.label === '开启' || choice.label === '关闭'))
    && choice.label !== String(choice.value)
  if (explicit) return choice.label
  const localized = FIELD_CHOICE_LABELS[field.name]?.[String(choice.value)]
  if (localized) return localized
  if (field.name === 'series_amount' && /^\d+$/.test(String(choice.value))) return `${choice.value} 张`
  if (typeof choice.value === 'boolean') return choice.value ? '开启' : '关闭'
  if (role === 'aspect-ratio') return videoAspectRatioDisplayLabel(choice.value)
  if (role === 'background') {
    const v = String(choice.value)
    if (v === 'auto') return '自动'
    if (v === 'transparent') return '透明'
    if (v === 'opaque') return '不透明'
    return v
  }
  if (role === 'output-format') return String(choice.value).toUpperCase()
  if (role === 'quality') return qualityDisplayLabel(choice.value)
  return String(choice.label || choice.value).toUpperCase()
}

function sortedChoices(role: CanvasSchemaVisualRole, field: CanvasSchemaField): CanvasSchemaChoice[] {
  const choices = field.choices ?? []
  if (role === 'background') {
    const order = ['auto', 'transparent', 'opaque']
    return [...choices].sort((a, b) => {
      const left = order.indexOf(String(a.value)); const right = order.indexOf(String(b.value))
      return (left < 0 ? order.length : left) - (right < 0 ? order.length : right)
    })
  }
  return choices
}

function ChoiceButtons({ role, field, effective, disabled, onChange }: {
  role: CanvasSchemaVisualRole
  field: CanvasSchemaField
  effective: unknown
  disabled?: boolean
  onChange: (value: unknown) => void
}) {
  return <>{sortedChoices(role, field).map(choice => {
    const active = effective === choice.value
    const label = choiceLabel(role, field, choice)
    return <button key={String(choice.value)} type="button" aria-pressed={active} aria-label={label}
      title={label} data-choice-value={String(choice.value)} className={active ? 'is-active' : ''} disabled={disabled}
      onClick={() => onChange(choice.value)}>
      {role === 'aspect-ratio' ? <AspectRatioShape value={String(choice.value)} /> : null}
      <span>{label}</span>
    </button>
  })}</>
}

/** Free-form ratio fields still present the standard ratio tiles plus an explicit custom fallback. */
function freeFormRatioChoices(field: CanvasSchemaField): CanvasSchemaChoice[] {
  const defaultText = String(field.defaultValue ?? '').trim().toLowerCase()
  const description = String(field.description ?? '').toLowerCase()
  const choices: CanvasSchemaChoice[] = []
  if (defaultText === 'adaptive' || /adaptive/.test(description)) choices.push({ value: 'adaptive', label: '自适应' })
  else if (defaultText === 'auto' || /\bauto\b/.test(description)) choices.push({ value: 'auto', label: '自动' })
  for (const preset of FREE_FORM_RATIO_PRESETS) choices.push({ value: preset, label: preset })
  return choices
}

function RatioGroup({ model, field, effective, disabled, error, onChange }: {
  model: UserModelListItem
  field: CanvasSchemaField
  effective: unknown
  disabled?: boolean
  error?: string
  onChange: (value: unknown) => void
}) {
  const hasChoices = Boolean(field.choices?.length)
  const presets = hasChoices ? null : freeFormRatioChoices(field)
  const presetField = presets ? { ...field, choices: presets } : field
  const presetValues = presets?.map(choice => String(choice.value)) ?? []
  const currentText = effective === undefined || effective === null ? '' : String(effective)
  const isCustomValue = !hasChoices && currentText !== '' && !presetValues.includes(currentText)
  const [customRequested, setCustomRequested] = useState(false)
  const customOpen = customRequested || isCustomValue
  return <ParamGroup title="比例" variant="ratios" fieldName={field.name} role="aspect-ratio" titleAttr={field.description}
    description={STANDARD_DESCRIPTIONS['aspect-ratio']}>
    <ChoiceButtons role="aspect-ratio" field={presetField} effective={hasChoices || presetValues.includes(currentText) ? effective : undefined}
      disabled={disabled} onChange={(next) => { setCustomRequested(false); onChange(next) }} />
    {hasChoices ? null : <>
      <button type="button" aria-pressed={customOpen} className={customOpen ? 'is-active' : ''} disabled={disabled}
        onClick={() => setCustomRequested(true)}>自定义</button>
      {customOpen ? <div className="studio-schema-ratio-custom">
        <BasicSchemaInput model={model} field={{ ...field, defaultValue: undefined }} value={isCustomValue ? effective : undefined}
          disabled={disabled} id={parameterId(model, field)} onChange={onChange} />
      </div> : null}
    </>}
    <RequiredHint field={field} effective={effective} />
    <SchemaError field={field} error={error} />
  </ParamGroup>
}

function AudioGroup({ field, effective, disabled, error, onChange }: {
  field: CanvasSchemaField
  effective: unknown
  disabled?: boolean
  error?: string
  onChange: (value: unknown) => void
}) {
  const title = field.name === 'audio_type' ? canvasSchemaFieldTitle(field) : '生成音频'
  const enumChoices = (field.choices ?? []).filter(choice => typeof choice.value === 'string')
  if (enumChoices.length) {
    return <ParamGroup title={field.required ? title + ' *' : title} variant="choices" fieldName={field.name} role="audio" titleAttr={field.description}>
      <ChoiceButtons role="audio" field={field} effective={effective} disabled={disabled} onChange={onChange} />
      <RequiredHint field={field} effective={effective} />
      <SchemaError field={field} error={error} />
    </ParamGroup>
  }
  const choices = (field.choices ?? []).filter(choice => typeof choice.value === 'boolean')
    .sort((a, b) => Number(b.value) - Number(a.value))
  const displayChoices = choices.length ? choices : field.type === 'boolean'
    ? [{ value: true, label: '开启' }, { value: false, label: '关闭' }]
    : []
  return <ParamGroup title={field.required ? title + ' *' : title} variant="segmented" fieldName={field.name} role="audio" titleAttr={field.description}>
    {displayChoices.map(choice => {
      const active = effective === choice.value
      return <button key={String(choice.value)} type="button" aria-pressed={active} data-choice-value={String(choice.value)}
        className={active ? 'is-active' : ''} disabled={disabled} onClick={() => onChange(choice.value)}>
        {choice.value ? '开启' : '关闭'}
      </button>
    })}
    <RequiredHint field={field} effective={effective} />
    <SchemaError field={field} error={error} />
  </ParamGroup>
}

function MultiShotGroup({ field, effective, disabled, error, onChange }: {
  field: CanvasSchemaField
  effective: unknown
  disabled?: boolean
  error?: string
  onChange: (value: unknown) => void
}) {
  const synthetic: CanvasSchemaChoice[] = [{ value: true, label: '多镜头' }, { value: false, label: '单镜头' }]
  const choiceField = field.choices?.length ? field : field.type === 'boolean' ? { ...field, choices: synthetic } : field
  return <ParamGroup title={field.required ? '多镜头 *' : '多镜头'} variant="choices" fieldName={field.name} role="multi-shot" titleAttr={field.description}>
    <ChoiceButtons role="multi-shot" field={choiceField} effective={effective} disabled={disabled} onChange={onChange} />
    <RequiredHint field={field} effective={effective} />
    <SchemaError field={field} error={error} />
  </ParamGroup>
}

function DurationEditor({ field, rawValue, disabled, error, recommendedDurationSeconds, onChange }: {
  field: CanvasSchemaField
  rawValue: unknown
  disabled?: boolean
  error?: string
  recommendedDurationSeconds?: number | null
  onChange: (value: unknown) => void
}) {
  const control = canvasVideoDurationControl(field)
  const supportsAutomatic = control.supportsAutomatic
  let manualValues = control.values
  if (control.kind === 'range' && control.minimum !== undefined && control.maximum !== undefined && control.step !== undefined && control.step > 0) {
    const enumerated: number[] = []
    for (let value = control.minimum; value <= control.maximum + 1e-9 && enumerated.length < 200; value += control.step) {
      enumerated.push(Number(Number(value).toFixed(6)))
    }
    manualValues = enumerated
  }
  const isManual = (candidate: number | undefined): candidate is number => candidate !== undefined && manualValues.includes(candidate)
  const effective = numericValue(rawValue)
  const isAuto = supportsAutomatic && effective === -1
  const hasValue = effective !== undefined
  const isManualMode = supportsAutomatic && hasValue && !isAuto
  const manualFallback = manualValues[0]
  const selectedManual = isManual(effective) ? effective : manualFallback
  const valueLabel = effective === undefined ? '' : effective === -1 ? (supportsAutomatic ? '自动' : '-1 秒') : effective + ' 秒'
  const recommended = typeof recommendedDurationSeconds === 'number' && Number.isFinite(recommendedDurationSeconds) && recommendedDurationSeconds > 0
    ? Math.floor(recommendedDurationSeconds) : null
  void recommended
  const title = '视频时长'
  const description = STANDARD_DESCRIPTIONS.duration
  const fixedValue = !supportsAutomatic && manualValues.length === 1 ? manualValues[0] : undefined
  if (fixedValue !== undefined) {
    return <ParamGroup title={title} fieldName={field.name} role="duration" titleAttr={field.description} description={description}>
      <p className="studio-params-panel__fixed-count studio-schema-fixed-duration" role="note" aria-label={`固定 ${fixedValue} 秒`}>
        {fixedValue} 秒
      </p>
      <RequiredHint field={field} effective={effective} />
      <SchemaError field={field} error={error} />
    </ParamGroup>
  }
  return <ParamGroup title={title} fieldName={field.name} role="duration" titleAttr={field.description} description={description}>
    {supportsAutomatic && manualValues.length > 0 ? <>
      <button type="button" aria-pressed={isAuto} className={isAuto ? 'is-active' : ''} data-choice-value="-1"
        disabled={disabled} onClick={() => { if (!isAuto) onChange(-1) }}>自动时长</button>
      <button type="button" aria-pressed={isManualMode} className={isManualMode ? 'is-active' : ''} data-choice-value="manual"
        disabled={disabled} onClick={() => { if (!isManualMode && manualFallback !== undefined) onChange(manualFallback) }}>指定秒数</button>
    </> : null}
    {selectedManual !== undefined ? <StudioVideoDurationSlider
      key={JSON.stringify([field.name, manualValues, isAuto])}
      values={manualValues}
      value={selectedManual}
      disabled={Boolean(disabled)}
      auto={isAuto}
      discrete={control.kind === 'discrete'}
      selected={hasValue}
      onCommit={(duration) => { if (duration !== selectedManual) onChange(duration) }}
    /> : null}
    {!selectedManual && supportsAutomatic ? <span className="studio-schema-default">自动时长</span> : null}
    <RequiredHint field={field} effective={effective} />
    {effective === -1 && !supportsAutomatic ? <span className="studio-schema-default">-1 秒</span> : null}
    {effective !== undefined && effective !== -1 && !isManual(effective) ? <span className="studio-schema-default">{valueLabel}</span> : null}
    <SchemaError field={field} error={error} />
  </ParamGroup>
}

/** No schema-provided choices or range: show the model default as a consistent read-only row. */
function DurationDefaultGroup({ field, value, fromDefault }: {
  field: CanvasSchemaField
  value: unknown
  fromDefault: boolean
}) {
  const seconds = numericValue(value)
  void fromDefault
  return <ParamGroup title="视频时长" fieldName={field.name} role="duration" titleAttr={field.description} description={STANDARD_DESCRIPTIONS['duration-default']}>
    <p className="studio-params-panel__fixed-count studio-schema-duration-default">
      {seconds !== undefined ? `${seconds} 秒` : '自动时长'}
    </p>
  </ParamGroup>
}

function countValuesFor(model: UserModelListItem, field: CanvasSchemaField): number[] | undefined {
  if (field.choices?.length) {
    const values = field.choices.map(choice => Number(choice.value)).filter(value => Number.isFinite(value) && Number.isInteger(value) && value > 0)
    return values.length ? [...new Set(values)] : undefined
  }
  if (field.type !== 'number' && field.type !== 'integer') return undefined
  const min = Math.max(1, Math.ceil(field.minimum ?? 1))
  const declaredMax = field.maximum
  const modelMax = typeof model.maxOutputCount === 'number' && Number.isFinite(model.maxOutputCount) && model.maxOutputCount > 0
    ? Math.floor(model.maxOutputCount) : undefined
  const candidates = [declaredMax, modelMax].filter((value): value is number => typeof value === 'number' && Number.isFinite(value))
  if (!candidates.length) return undefined
  const max = Math.floor(Math.min(...candidates))
  if (max < min || max - min > 100) return undefined
  const values: number[] = []
  for (let value = min; value <= max; value += 1) values.push(value)
  return values
}

function CountGroup({ model, mode, field, effective, disabled, error, onChange }: {
  model: UserModelListItem
  mode: MediaMode
  field: CanvasSchemaField
  effective: unknown
  disabled?: boolean
  error?: string
  onChange: (value: unknown) => void
}) {
  const values = countValuesFor(model, field)
  const unit = mode === 'video' ? '个' : '张'
  const title = '生成数量'
  if (!values?.length) {
    return <ParamGroup title={title} fieldName={field.name} role="count" titleAttr={field.description}>
      <BasicSchemaInput model={model} field={field} value={effective} disabled={disabled} id={parameterId(model, field)} onChange={onChange} />
      <SchemaError field={field} error={error} />
    </ParamGroup>
  }
  return <ParamGroup title={title} variant="choices" fieldName={field.name} role="count" titleAttr={field.description}>
    {values.length === 1
      ? <p className="studio-params-panel__fixed-count">{values[0]} {unit}</p>
      : values.map(value => {
        const active = effective === value
        return <button key={value} type="button" aria-pressed={active} className={active ? 'is-active' : ''}
          data-choice-value={String(value)} disabled={disabled} onClick={() => onChange(value)}>{value}{unit}</button>
      })}
    {values.length > 1 ? <RequiredHint field={field} effective={effective} /> : null}
    <SchemaError field={field} error={error} />
  </ParamGroup>
}

function QualityGroup({ field, effective, disabled, error, onChange }: {
  field: CanvasSchemaField
  effective: unknown
  disabled?: boolean
  error?: string
  onChange: (value: unknown) => void
}) {
  const activeIsChoice = field.choices?.some(choice => choice.value === effective)
  const qualityTitle = '生成品质'
  return <ParamGroup title={qualityTitle} variant="quality" fieldName={field.name} role="quality" titleAttr={field.description} description={STANDARD_DESCRIPTIONS.quality}>
    <ChoiceButtons role="quality" field={field} effective={effective} disabled={disabled} onChange={onChange} />
    {typeof effective === 'string' && effective && !activeIsChoice ? <span className="studio-schema-default">{qualityDisplayLabel(effective)}</span> : null}
    <RequiredHint field={field} effective={effective} />
    <SchemaError field={field} error={error} />
  </ParamGroup>
}

function CustomSizeInput({ model, field, value, disabled, error, onChange }: {
  model: UserModelListItem
  field: CanvasSchemaField
  value: unknown
  disabled?: boolean
  error?: string
  onChange: (value: unknown) => void
}) {
  const [expanded, setExpanded] = useState(() => String(value ?? '').trim() !== '')
  const wire = value == null ? '' : String(value)
  // Display-only Chinese for the automatic sentinel; the stored/submitted wire value stays "auto".
  const display = /^auto$/i.test(wire.trim()) ? '自动' : wire
  const shown = expanded || wire.trim() !== ''
  void model
  return <ParamGroup title={field.required ? '自定义尺寸 *' : '自定义尺寸'} fieldName={field.name} role="custom-size" titleAttr={field.description}>
    {shown ? <>
      <input type="text" className="studio-schema-input studio-schema-custom-size" aria-label="自定义尺寸（宽x高）"
        title={field.description}
        placeholder="宽x高，例如 1280x720" value={display} maxLength={30} disabled={disabled}
        onChange={event => {
          const raw = event.target.value
          onChange(raw.trim() === '自动' ? 'auto' : raw || undefined)
        }} />
      <button type="button" className="studio-schema-custom-size__toggle" disabled={disabled}
        onClick={() => { if (!wire.trim()) setExpanded(false) }}>收起</button>
    </> : <button type="button" className="studio-schema-custom-size__toggle" disabled={disabled}
      onClick={() => setExpanded(true)}>自定义尺寸</button>}
    <SchemaError field={field} error={error} />
  </ParamGroup>
}

function CompressionGroup({ model, field, effective, disabled, error, onChange }: {
  model: UserModelListItem
  field: CanvasSchemaField
  effective: unknown
  disabled?: boolean
  error?: string
  onChange: (value: unknown) => void
}) {
  return <ParamGroup title={'输出压缩率' + (field.required ? ' *' : '')} fieldName={field.name} role="compression" titleAttr={field.description}>
    <BasicSchemaInput model={model} field={field} value={effective} disabled={disabled} id={parameterId(model, field)} onChange={onChange} />
    <RequiredHint field={field} effective={effective} text="请填写" />
    <SchemaError field={field} error={error} />
  </ParamGroup>
}

function ImageOutputGroup({ role, field, effective, disabled, error, onChange }: {
  role: 'background' | 'output-format' | 'watermark'
  field: CanvasSchemaField
  effective: unknown
  disabled?: boolean
  error?: string
  onChange: (value: unknown) => void
}) {
  const title = (role === 'background' ? '背景' : role === 'output-format' ? '输出格式' : '水印') + (field.required ? ' *' : '')
  return <ParamGroup title={title} variant="choices" fieldName={field.name} role={role} titleAttr={field.description}>
    <ChoiceButtons role={role} field={field} effective={effective} disabled={disabled} onChange={onChange} />
    <RequiredHint field={field} effective={effective} />
    <SchemaError field={field} error={error} />
  </ParamGroup>
}

function GenericChoiceGroup({ field, effective, disabled, error, onChange }: {
  field: CanvasSchemaField
  effective: unknown
  disabled?: boolean
  error?: string
  onChange: (value: unknown) => void
}) {
  return <ParamGroup title={canvasSchemaFieldTitle(field) + (field.required ? ' *' : '')} variant="choices"
    fieldName={field.name} role="choice-tiles" titleAttr={field.description}>
    <ChoiceButtons role="choice-tiles" field={field} effective={effective} disabled={disabled} onChange={onChange} />
    <RequiredHint field={field} effective={effective} />
    <SchemaError field={field} error={error} />
  </ParamGroup>
}

function OtherFieldEditor({ model, field, effective, rawValue, disabled, error, allErrors, errorPath, onChange }: {
  model: UserModelListItem
  field: CanvasSchemaField
  effective: unknown
  rawValue: unknown
  disabled?: boolean
  error?: string
  allErrors?: Record<string, string>
  errorPath?: string
  onChange: (value: unknown) => void
}) {
  if (field.hidden) return null
  const role = canvasSchemaVisualRole(model, field)
  if (role === 'subjects') return <SubjectsEditor field={field} rawValue={rawValue} disabled={disabled} error={error} onChange={onChange} />
  if (role === 'duration') return <DurationEditor field={field} rawValue={effective} disabled={disabled} error={error} onChange={onChange} />
  if (role === 'duration-default') return <DurationDefaultGroup field={field} value={effective} fromDefault={rawValue === undefined} />
  if (role === 'compression') return <CompressionGroup model={model} field={field} effective={effective} disabled={disabled} error={error} onChange={onChange} />
  if (role === 'choice-tiles' || role === 'model-options' || role === 'quality' || role === 'aspect-ratio' || role === 'background' || role === 'output-format' || role === 'watermark' || role === 'audio' || role === 'multi-shot') {
    const title = role === 'quality' ? '生成品质'
      : role === 'aspect-ratio' ? '比例'
      : role === 'background' ? '背景'
      : role === 'output-format' ? '输出格式'
      : role === 'watermark' ? canvasSchemaFieldTitle(field)
      : role === 'audio' ? '音频'
      : role === 'multi-shot' ? '多镜头'
      : canvasSchemaFieldTitle(field)
    const variant = role === 'quality' ? 'quality' : role === 'audio' ? 'segmented' : role === 'aspect-ratio' ? 'ratios' : 'choices'
    const displayRole = role === 'audio' ? 'audio' : role === 'model-options' ? 'choice-tiles' : role
    if (role === 'aspect-ratio') return <RatioGroup model={model} field={field} effective={effective} disabled={disabled} error={error} onChange={onChange} />
    if (role === 'audio') return <AudioGroup field={field} effective={effective} disabled={disabled} error={error} onChange={onChange} />
    if (role === 'multi-shot') return <MultiShotGroup field={field} effective={effective} disabled={disabled} error={error} onChange={onChange} />
    return <ParamGroup title={title + (field.required ? ' *' : '')} variant={variant} fieldName={field.name} role={displayRole} titleAttr={field.description}>
      <ChoiceButtons role={role === 'watermark' ? 'watermark' : role} field={field} effective={effective} disabled={disabled} onChange={onChange} />
      <RequiredHint field={field} effective={effective} />
      <SchemaError field={field} error={error} />
    </ParamGroup>
  }
  if (role === 'count') return <CountGroup model={model} mode={modeOf(model)} field={field} effective={effective} disabled={disabled} error={error} onChange={onChange} />
  const title = canvasSchemaFieldTitle(field) + (field.required ? ' *' : '')
  if (role === 'json') {
    if (field.properties?.length) return <ObjectFieldsEditor model={model} field={field} rawValue={rawValue} disabled={disabled} errors={allErrors} errorPath={errorPath || field.name} onChange={onChange} />
    return <ParamGroup title={title} fieldName={field.name} role="json" titleAttr={field.description}>
      <JsonSchemaValue field={field} value={rawValue} defaultValue={schemaFieldDefault(model, field)} disabled={disabled} onChange={onChange} />
      <SchemaError field={field} error={error} />
    </ParamGroup>
  }
  return <ParamGroup title={title} fieldName={field.name} role={role} titleAttr={field.description}>
    <BasicSchemaInput model={model} field={field} value={rawValue} disabled={disabled} id={parameterId(model, field)} onChange={onChange} />
    <SchemaError field={field} error={error} />
  </ParamGroup>
}

type FieldsProps = {
  model: UserModelListItem
  fields: CanvasSchemaField[]
  values: Record<string, unknown>
  errors: Record<string, string>
  disabled?: boolean
  mediaKind?: MediaMode
  recommendedDurationSeconds?: number | null
  /** Required-empty messages stay hidden until the user interacts (or submit validation runs elsewhere). */
  showValidation?: boolean
  onChange: (name: string, value: unknown) => void
}

/** Visual schema form: image/video fields use the same ParamGroup / AspectRatioShape / duration slider as upstream. */
export function StudioSchemaParamsFields({ model, fields, values, errors, disabled, mediaKind, recommendedDurationSeconds, showValidation, onChange }: FieldsProps) {
  const mode = modeOf(model, mediaKind)
  const order = mode === 'video' ? VIDEO_PRIMARY : IMAGE_PRIMARY
  const isMediaTemplate = mode === 'image' || mode === 'video'
  const hasTemplateDescendant = (field: CanvasSchemaField): boolean => Boolean(field.properties?.some(child => {
    if (child.hidden || child.forbidden) return false
    return order.includes(canvasSchemaVisualRole(model, child))
      || (child.required && child.defaultValue === undefined)
      || hasTemplateDescendant(child)
  }))
  const projectField = (field: CanvasSchemaField, nested = false): CanvasSchemaField | null => {
    if (nested && field.hidden) return null
    const role = canvasSchemaVisualRole(model, field)
    if (field.properties?.length) {
      const properties = field.properties.map(child => projectField(child, true)).filter((child): child is CanvasSchemaField => Boolean(child))
      if (nested) return properties.length ? { ...field, properties } : null
      if (isMediaTemplate) return hasTemplateDescendant(field) ? { ...field, properties } : null
      if (properties.length) return { ...field, properties }
    }
    if (nested) return field
    if (isMediaTemplate) {
      if (field.properties?.length) return null
      // A required field with no schema default must stay editable; everything outside the
      // standard media template is intentionally not rendered (no "更多参数" dump).
      if (field.required && field.defaultValue === undefined && !field.hidden && !field.forbidden) {
        // Raw JSON objects/arrays have no editable controls in the standard panel.
        if ((field.type === 'object' || field.type === 'array') && !field.properties?.length) return null
        return field
      }
      return order.includes(role) ? field : null
    }
    return field
  }
  const isEmptyParameterValue = (value: unknown) => isBlank(value) || (Array.isArray(value) && value.length === 0)
  const displayFields = fields.filter(field => !field.hidden && !(field.forbidden && isEmptyParameterValue(values[field.name])))
  const visibleFields = displayFields.map(field => projectField(field)).filter((field): field is CanvasSchemaField => Boolean(field))
  const roles = new Map(visibleFields.map(field => [field.name, canvasSchemaVisualRole(model, field)]))
  const effectiveOf = (field: CanvasSchemaField) => effectiveValue(model, field, values)
  const write = (field: CanvasSchemaField) => (next: unknown) => onChange(field.name, next)
  const isDisabled = (field: CanvasSchemaField) => Boolean(disabled) || Boolean(field.forbidden)
  const displayError = (field: CanvasSchemaField) => {
    const error = errors[field.name]
    if (!error) return undefined
    if (!showValidation && error === canvasSchemaRequiredFieldMessage(field)) return undefined
    return error
  }

  if (mode === 'text') {
    return <div className="studio-schema-fields">
      {visibleFields.map(field => <OtherFieldEditor key={field.name} model={model} field={field} effective={effectiveOf(field)} rawValue={values[field.name]}
        disabled={isDisabled(field)} error={displayError(field)} onChange={write(field)} />)}
    </div>
  }

  const maxOutput = typeof model.maxOutputCount === 'number' && Number.isFinite(model.maxOutputCount) && model.maxOutputCount > 0
    ? Math.floor(model.maxOutputCount) : undefined
  const defaultOutput = typeof model.defaultOutputCount === 'number' && Number.isFinite(model.defaultOutputCount) && model.defaultOutputCount > 0
    ? Math.floor(model.defaultOutputCount) : undefined
  // Single-image models never render a count block, even when the provider schema declares n.
  const fixedSingleCount = mode === 'image' && (maxOutput === 1 || (maxOutput === undefined && defaultOutput === 1))
  const customField = visibleFields.find(field => roles.get(field.name) === 'custom-size')
  const qualityWithCustom = mode === 'image'
    ? visibleFields.find(field => roles.get(field.name) === 'quality' && canvasSchemaFieldAllowsCustomSize(model, field))
    : undefined
  const nestedFields = visibleFields.filter(field => field.properties?.length && roles.get(field.name) === 'json' && hasTemplateDescendant(field))
  const primaryNames = new Set<string>()
  for (const role of order) for (const field of visibleFields) if (roles.get(field.name) === role) primaryNames.add(field.name)
  for (const field of nestedFields) primaryNames.add(field.name)
  // Required fields with no schema default that are outside the standard template stay editable,
  // placed right before the final count slot (filtered by projectField above).
  const extraFields = visibleFields.filter(field => !primaryNames.has(field.name))
  const nestedMinRank = (field: CanvasSchemaField) => {
    const ranks = (field.properties ?? [])
      .filter(child => !child.hidden && !child.forbidden)
      .map(child => canvasSchemaVisualRole(model, child))
      .filter(role => order.includes(role))
      .map(role => templateRank(mode, role))
    return ranks.length ? Math.min(...ranks) : order.length
  }

  const renderPrimary = ({ role, field }: { role: CanvasSchemaVisualRole; field?: CanvasSchemaField }) => {
    if (!field) return null
    const effective = effectiveOf(field)
    const common = { field, effective, disabled: isDisabled(field), error: displayError(field), onChange: write(field) }
    switch (role) {
      case 'aspect-ratio': return <RatioGroup key={field.name} model={model} {...common} />
      case 'audio': return <AudioGroup key={field.name} {...common} />
      case 'multi-shot': return <MultiShotGroup key={field.name} {...common} />
      case 'duration': return <DurationEditor key={field.name} field={field} rawValue={effective} disabled={common.disabled} error={common.error} recommendedDurationSeconds={recommendedDurationSeconds} onChange={common.onChange} />
      case 'duration-default': return <DurationDefaultGroup key={field.name} field={field} value={effective} fromDefault={values[field.name] === undefined} />
      case 'count': return <CountGroup key={field.name} model={model} mode={mode} {...common} />
      case 'quality': return <QualityGroup key={field.name} {...common} />
      case 'background':
      case 'output-format':
      case 'watermark': return <ImageOutputGroup key={field.name} role={role} {...common} />
      case 'compression': return <CompressionGroup key={field.name} model={model} {...common} />
      case 'negative-prompt': return <NegativePromptGroup key={field.name} model={model} {...common} />
      case 'model-options': return <GenericChoiceGroup key={field.name} {...common} />
      default: return null
    }
  }

  const customSizeElement = (() => {
    if (customField) {
      return <CustomSizeInput key={'custom-' + customField.name} model={model} field={customField}
        value={values[customField.name]} disabled={isDisabled(customField)} error={displayError(customField)} onChange={write(customField)} />
    }
    if (qualityWithCustom) {
      const preset = qualityWithCustom.choices?.some(choice => choice.value === values[qualityWithCustom.name])
      const customValue = values[qualityWithCustom.name] === undefined || preset ? '' : values[qualityWithCustom.name]
      return <CustomSizeInput key={'custom-' + qualityWithCustom.name} model={model} field={qualityWithCustom}
        value={customValue} disabled={isDisabled(qualityWithCustom)} error={displayError(qualityWithCustom)}
        onChange={next => onChange(qualityWithCustom.name, next)} />
    }
    return null
  })()

  // Fixed media-template order: each role owns its slot; missing fields simply skip the role.
  const slots: ReactNode[] = []
  let extrasEmitted = false
  const emitExtras = () => {
    if (extrasEmitted) return
    extrasEmitted = true
    for (const field of extraFields) {
      slots.push(<OtherFieldEditor key={field.name} model={model} field={field} effective={effectiveOf(field)}
        rawValue={values[field.name]} disabled={isDisabled(field)} error={displayError(field)} allErrors={errors} errorPath={field.name} onChange={write(field)} />)
    }
  }
  const emittedNested = new Set<string>()
  const emitNested = (field: CanvasSchemaField) => {
    if (emittedNested.has(field.name)) return
    emittedNested.add(field.name)
    slots.push(<ObjectFieldsEditor key={field.name} model={model} field={field} rawValue={values[field.name]} bare
      disabled={isDisabled(field)} errors={errors} errorPath={field.name} onChange={write(field)} />)
  }
  // Provider settings containers participate in the same fixed template: emitted at the earliest
  // slot its template children occupy, without an extra group title.
  for (const role of order) {
    for (const field of nestedFields) if (nestedMinRank(field) === templateRank(mode, role)) emitNested(field)
    if (role === 'custom-size') {
      if (customSizeElement) slots.push(customSizeElement)
      continue
    }
    if (role === 'count') {
      if (fixedSingleCount) continue
      emitExtras()
    }
    for (const field of visibleFields) if (roles.get(field.name) === role) slots.push(renderPrimary({ role, field }))
  }
  for (const field of nestedFields) emitNested(field)
  emitExtras()

  return <div className="studio-schema-fields">{slots}</div>
}

/** Backwards-compatible alias used by video-only tests/importers. */
export function StudioSchemaVideoFields(props: FieldsProps) {
  return <StudioSchemaParamsFields {...props} mediaKind={props.mediaKind ?? 'video'} />
}

export function StudioSchemaVideoField({ model, field, title, value, disabled, error, onChange }: {
  model: UserModelListItem
  field: CanvasSchemaField
  title?: string
  value: unknown
  disabled?: boolean
  error?: string
  onChange: (value: unknown) => void
}) {
  const effective = value === undefined && !field.forbidden ? schemaFieldDefault(model, field) : value
  void title
  return <div className="studio-schema-field-single">
    <OtherFieldEditor model={model} field={field} effective={effective} rawValue={value}
      disabled={disabled} error={error} onChange={onChange} />
  </div>
}
