'use client'

import { useEffect, useState, type ReactNode } from 'react'
import type { UserModelListItem } from '~/types/business-api'
import { AspectRatioShape } from '@/components/common/aspect-ratio-picker/AspectRatioPickerPopover'
import {
  canvasModelDeclaresReferenceInput,
  canvasSchemaFieldAllowsCustomSize,
  canvasSchemaFieldDescription,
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
import './studio-schema-params.css'

type MediaMode = 'image' | 'video' | 'text'

// Fixed media templates: only the role decides the slot, never the model code.
// Image: only shared generation controls; provider-specific schema fields stay out of the panel.
const IMAGE_PRIMARY: CanvasSchemaVisualRole[] = ['count', 'aspect-ratio', 'quality', 'custom-size', 'negative-prompt']
// Video: 生成方式 → 比例 → 时长 → 清晰度 → 音频 → 多镜头
const VIDEO_PRIMARY: CanvasSchemaVisualRole[] = ['model-options', 'aspect-ratio', 'duration', 'duration-default', 'quality', 'audio', 'multi-shot']

function templateRank(mode: MediaMode, role: CanvasSchemaVisualRole): number {
  const order = mode === 'video' ? VIDEO_PRIMARY : IMAGE_PRIMARY
  const index = order.indexOf(role)
  return index < 0 ? order.length : index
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

const TEXT_FORMAT_HINTS: Record<string, string> = {
  aspect_ratio: '比例格式 X:Y，例如 16:9；选“自动”由模型决定',
  ratio: '比例格式 X:Y，例如 16:9；选“自动”由模型决定',
  aspectRatio: '比例格式 X:Y，例如 16:9；选“自动”由模型决定',
  size: '宽x高，例如 1280x720；也可按模型说明选择“自动”',
}

/** Hints are display-only; choices/defaults are never inferred from free-form descriptions. */
function basicTextGuidance(field: CanvasSchemaField, defaultValue: unknown): { placeholder: string; hint?: string } {
  const formatHint = TEXT_FORMAT_HINTS[field.name]
  const description = canvasSchemaFieldDescription(field)
  const combinedHint = formatHint && description && !description.includes(formatHint)
    ? `${description} ${formatHint}`
    : formatHint || description
  if (defaultValue !== undefined) {
    return { placeholder: '默认 ' + String(defaultValue), ...(combinedHint ? { hint: combinedHint } : {}) }
  }
  if (formatHint) return { placeholder: formatHint, ...(combinedHint ? { hint: combinedHint } : {}) }
  return {
    placeholder: field.required ? '请填写' : '请输入' + canvasSchemaFieldTitle(field),
    ...(combinedHint ? { hint: combinedHint } : {}),
  }
}

/** Text/number inputs keep their inline hint; groups must not print the same explanation twice. */
function basicInlineDescription(field: CanvasSchemaField, defaultValue: unknown): string | undefined {
  if (field.kind === 'number') {
    return field.numericConstraintsMissing && !field.forbidden
      ? (canvasSchemaFieldDescription(field) || '留空沿用模型默认值')
      : undefined
  }
  if (field.kind === 'text') return basicTextGuidance(field, defaultValue).hint
  return undefined
}

function basicGroupDescription(model: UserModelListItem, field: CanvasSchemaField): string | undefined {
  const defaultValue = schemaFieldDefault(model, field)
  return basicInlineDescription(field, defaultValue) ? undefined : canvasSchemaFieldDescription(field)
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
  return <ParamGroup title={title} fieldName={field.name} role="subjects" titleAttr={field.description} description={canvasSchemaFieldDescription(field)}>
    <p className="studio-schema-param__hint">主体名称可在提示词中用 @名称 引用；图片/视频引用请填写当前已添加画布素材的名称（多个用逗号分隔），不要填写 URL。留空则沿用普通参考素材模式。</p>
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

function ObjectFieldsEditor({ model, field, rawValue, disabled, errors, errorPath, onChange }: {
  model: UserModelListItem
  field: CanvasSchemaField
  rawValue: unknown
  disabled?: boolean
  errors?: Record<string, string>
  errorPath?: string
  onChange: (value: unknown) => void
}) {
  const children = field.properties ?? []
  const source = rawValue && typeof rawValue === 'object' && !Array.isArray(rawValue) ? rawValue as Record<string, unknown> : {}
  const mode = modeOf(model)
  // Nested provider objects (Kling settings etc.) follow the same media template order.
  const orderedChildren = [...children].sort((left, right) =>
    templateRank(mode, canvasSchemaVisualRole(model, left)) - templateRank(mode, canvasSchemaVisualRole(model, right)))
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
  return <ParamGroup title={title} fieldName={field.name} role="object-fields" titleAttr={field.description} description={canvasSchemaFieldDescription(field)}>
    <div className="studio-schema-object-fields">
      {orderedChildren.map(child => {
        const raw = source[child.name]
        const effective = raw !== undefined ? raw : schemaFieldDefault(model, child)
        const childPath = (errorPath ? errorPath + '.' : '') + child.name
        return <OtherFieldEditor key={child.name} model={nestedModel} field={child} effective={effective} rawValue={raw} disabled={disabled}
          error={errors?.[childPath]} allErrors={errors} errorPath={childPath}
          onChange={(next) => write(child.name, next)} />
      })}
    </div>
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
      {field.numericConstraintsMissing && !field.forbidden
        ? <p className="studio-schema-param__hint">{canvasSchemaFieldDescription(field) || '留空沿用模型默认值'}</p> : null}
    </>
  }
  const guidance = basicTextGuidance(field, defaultValue)
  return <>
    <input id={id} className="studio-schema-input" type="text" aria-label={field.label}
      value={value == null ? '' : String(value)} disabled={disabled}
      placeholder={guidance.placeholder}
      title={field.description}
      onChange={event => onChange(event.target.value || undefined)} />
    {guidance.hint ? <p className="studio-schema-param__hint">{guidance.hint}</p> : null}
  </>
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
      {guidance.hint ? <p className="studio-schema-param__hint">{guidance.hint}</p> : <span />}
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

function RatioGroup({ model, field, effective, disabled, error, onChange }: {
  model: UserModelListItem
  field: CanvasSchemaField
  effective: unknown
  disabled?: boolean
  error?: string
  onChange: (value: unknown) => void
}) {
  return <ParamGroup title={field.required ? '比例 *' : '比例'} variant="ratios" fieldName={field.name} role="aspect-ratio" titleAttr={field.description}
    description={field.choices?.length ? canvasSchemaFieldDescription(field) : basicGroupDescription(model, field)}>
    {field.choices?.length
      ? <ChoiceButtons role="aspect-ratio" field={field} effective={effective} disabled={disabled} onChange={onChange} />
      : <BasicSchemaInput model={model} field={field} value={effective} disabled={disabled} id={parameterId(model, field)} onChange={onChange} />}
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
  const title = canvasSchemaFieldTitle(field)
  const enumChoices = (field.choices ?? []).filter(choice => typeof choice.value === 'string')
  if (enumChoices.length) {
    return <ParamGroup title={field.required ? title + ' *' : title} variant="choices" fieldName={field.name} role="audio" titleAttr={field.description} description={canvasSchemaFieldDescription(field)}>
      <ChoiceButtons role="audio" field={field} effective={effective} disabled={disabled} onChange={onChange} />
      <RequiredHint field={field} effective={effective} />
      <SchemaError field={field} error={error} />
    </ParamGroup>
  }
  const choices = (field.choices ?? []).filter(choice => typeof choice.value === 'boolean')
    .sort((a, b) => Number(a.value) - Number(b.value))
  const displayChoices = choices.length ? choices : field.type === 'boolean'
    ? [{ value: true, label: '生成音频' }, { value: false, label: '无声视频' }]
    : []
  return <ParamGroup title={field.required ? title + ' *' : title} variant="segmented" fieldName={field.name} role="audio" titleAttr={field.description} description={canvasSchemaFieldDescription(field)}>
    {displayChoices.map(choice => {
      const active = effective === choice.value
      return <button key={String(choice.value)} type="button" aria-pressed={active} data-choice-value={String(choice.value)}
        className={active ? 'is-active' : ''} disabled={disabled} onClick={() => onChange(choice.value)}>
        {choice.value ? '生成音频' : '无声视频'}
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
  return <ParamGroup title={field.required ? '多镜头 *' : '多镜头'} variant="choices" fieldName={field.name} role="multi-shot" titleAttr={field.description} description={canvasSchemaFieldDescription(field)}>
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
  const title = '视频时长' + (field.required ? ' *' : '') + (recommended == null ? '' : ' · 推荐 ' + recommended + 's')
  const description = canvasSchemaFieldDescription(field)
  const fixedValue = !supportsAutomatic && manualValues.length === 1 ? manualValues[0] : undefined
  if (fixedValue !== undefined) {
    return <ParamGroup title={title} fieldName={field.name} role="duration" titleAttr={field.description} description={description}>
      <p className="studio-params-panel__fixed-count studio-schema-fixed-duration" role="note" aria-label={`固定 ${fixedValue} 秒`}>
        固定 {fixedValue} 秒 <small>当前模型仅支持该时长</small>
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
  return <ParamGroup title={'视频时长' + (field.required ? ' *' : '')} fieldName={field.name} role="duration" titleAttr={field.description} description={canvasSchemaFieldDescription(field)}>
    <p className="studio-params-panel__fixed-count studio-schema-duration-default">
      {seconds !== undefined ? `${fromDefault ? '默认' : '当前'} ${seconds} 秒` : '由模型决定时长'}
      {seconds !== undefined ? <small> · {fromDefault ? '模型默认' : '当前值'}</small> : null}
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
  const title = (mode === 'video' ? '视频数' : '张数') + (field.required ? ' *' : '')
  if (!values?.length) {
    return <ParamGroup title={title} fieldName={field.name} role="count" titleAttr={field.description} description={basicGroupDescription(model, field)}>
      <BasicSchemaInput model={model} field={field} value={effective} disabled={disabled} id={parameterId(model, field)} onChange={onChange} />
      <SchemaError field={field} error={error} />
    </ParamGroup>
  }
  return <ParamGroup title={title} variant="choices" fieldName={field.name} role="count" titleAttr={field.description} description={canvasSchemaFieldDescription(field)}>
    {values.length === 1
      ? <p className="studio-params-panel__fixed-count">当前模型仅支持 {values[0]} {unit}</p>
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
  const qualityTitle = '清晰度'
  return <ParamGroup title={field.required ? qualityTitle + ' *' : qualityTitle} variant="quality" fieldName={field.name} role="quality" titleAttr={field.description} description={canvasSchemaFieldDescription(field)}>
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
  return <ParamGroup title={field.required ? '自定义尺寸 *' : '自定义尺寸'} fieldName={field.name} role="custom-size" titleAttr={field.description} description={canvasSchemaFieldDescription(field)}>
    {shown ? <>
      <input type="text" className="studio-schema-input studio-schema-custom-size" aria-label="自定义尺寸（宽x高）"
        title={field.description}
        placeholder="宽x高，例如 1280x720；或输入“自动”" value={display} maxLength={30} disabled={disabled}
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
  return <ParamGroup title={'输出压缩率' + (field.required ? ' *' : '')} fieldName={field.name} role="compression" titleAttr={field.description} description={basicGroupDescription(model, field)}>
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
  return <ParamGroup title={title} variant="choices" fieldName={field.name} role={role} titleAttr={field.description} description={canvasSchemaFieldDescription(field)}>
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
    fieldName={field.name} role="choice-tiles" titleAttr={field.description} description={canvasSchemaFieldDescription(field)}>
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
    const title = role === 'quality' ? '清晰度'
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
    return <ParamGroup title={title + (field.required ? ' *' : '')} variant={variant} fieldName={field.name} role={displayRole} titleAttr={field.description} description={canvasSchemaFieldDescription(field)}>
      <ChoiceButtons role={role === 'watermark' ? 'watermark' : role} field={field} effective={effective} disabled={disabled} onChange={onChange} />
      <RequiredHint field={field} effective={effective} />
      <SchemaError field={field} error={error} />
    </ParamGroup>
  }
  if (role === 'count') return <CountGroup model={model} mode={modeOf(model)} field={field} effective={effective} disabled={disabled} error={error} onChange={onChange} />
  const title = canvasSchemaFieldTitle(field) + (field.required ? ' *' : '')
  if (role === 'json') {
    if (field.properties?.length) return <ObjectFieldsEditor model={model} field={field} rawValue={rawValue} disabled={disabled} errors={allErrors} errorPath={errorPath || field.name} onChange={onChange} />
    return <ParamGroup title={title} fieldName={field.name} role="json" titleAttr={field.description} description={canvasSchemaFieldDescription(field)}>
      <JsonSchemaValue field={field} value={rawValue} defaultValue={schemaFieldDefault(model, field)} disabled={disabled} onChange={onChange} />
      <SchemaError field={field} error={error} />
    </ParamGroup>
  }
  return <ParamGroup title={title} fieldName={field.name} role={role} titleAttr={field.description} description={basicGroupDescription(model, field)}>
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
  /** Current Canvas video capability label; rendered as the first fixed template slot. */
  videoModeLabel?: string
  /** Required-empty messages stay hidden until the user interacts (or submit validation runs elsewhere). */
  showValidation?: boolean
  onChange: (name: string, value: unknown) => void
}

/** Visual schema form: image/video fields use the same ParamGroup / AspectRatioShape / duration slider as upstream. */
export function StudioSchemaParamsFields({ model, fields, values, errors, disabled, mediaKind, recommendedDurationSeconds, videoModeLabel, showValidation, onChange }: FieldsProps) {
  const [moreOpen, setMoreOpen] = useState(true)
  const mode = modeOf(model, mediaKind)
  const projectField = (field: CanvasSchemaField, nested = false): CanvasSchemaField | null => {
    if (nested && field.hidden) return null
    const role = canvasSchemaVisualRole(model, field)
    if (field.properties?.length) {
      const properties = field.properties.map(child => projectField(child, true)).filter((child): child is CanvasSchemaField => Boolean(child))
      if (properties.length) return { ...field, properties }
      if (nested) return null
    }
    // Nested provider objects (Kling settings etc.) keep every declared visible child, including
    // result_type/series_amount/length/dynamic_range, instead of applying the top-level slot filter.
    if (nested) return field
    // The media template only keeps its own slots. A required field with no Heart default must
    // still be editable (Kling scene/orientation), while its optional siblings stay hidden.
    if (field.required && field.defaultValue === undefined && !field.hidden && !field.forbidden) return field
    if (mode === 'image') return IMAGE_PRIMARY.includes(role) ? field : null
    if (mode === 'video') return VIDEO_PRIMARY.includes(role) ? field : null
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

  const order = mode === 'video' ? VIDEO_PRIMARY : IMAGE_PRIMARY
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
  const primaryNames = new Set<string>()
  for (const role of order) for (const field of visibleFields) if (roles.get(field.name) === role) primaryNames.add(field.name)
  if (customField) primaryNames.add(customField.name)
  if (qualityWithCustom) primaryNames.add(qualityWithCustom.name)
  const referenceInput = mode === 'image' && canvasModelDeclaresReferenceInput(model)
  // Provider settings are primary slots. A hidden optional container is also kept here when it
  // holds required-no-default controls (for example hy-image-v3.5 implicit_label): only those
  // required leaves survive projection, so the object is shown without its optional siblings.
  const hasRequiredEmptyDescendant = (field: CanvasSchemaField): boolean => Boolean(field.properties?.some(child =>
    (child.required && child.defaultValue === undefined && !child.hidden && !child.forbidden)
    || hasRequiredEmptyDescendant(child)))
  const nestedFields = visibleFields
    .filter(field => field.properties?.length && roles.get(field.name) === 'json'
      && (field.name === 'settings' || hasRequiredEmptyDescendant(field)))
  const nestedMinRank = (field: CanvasSchemaField) => Math.min(...(field.properties ?? []).map(child => templateRank(mode, canvasSchemaVisualRole(model, child))))
  for (const field of nestedFields) primaryNames.add(field.name)
  const others = displayFields.filter(field => !primaryNames.has(field.name))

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
  if (mode === 'video' && videoModeLabel) {
    slots.push(<ParamGroup key="generation-mode" title="生成方式" fieldName="__generation_mode" role="generation-mode"
      description="当前视频生成模式由所选模型的能力决定。">
      <p className="studio-schema-mode-summary">{videoModeLabel}</p>
    </ParamGroup>)
  }
  const emittedNested = new Set<string>()
  const emitNested = (field: CanvasSchemaField) => {
    if (emittedNested.has(field.name)) return
    emittedNested.add(field.name)
    slots.push(<ObjectFieldsEditor key={field.name} model={model} field={field} rawValue={values[field.name]}
      disabled={isDisabled(field)} errors={errors} errorPath={field.name} onChange={write(field)} />)
  }
  // Provider settings groups (Kling settings) participate in the same fixed template: the group
  // is emitted at the earliest slot its nested roles occupy, and children are sorted by role.
  for (const role of order) {
    for (const field of nestedFields) if (nestedMinRank(field) === templateRank(mode, role)) emitNested(field)
    if (role === 'custom-size') {
      if (customSizeElement) slots.push(customSizeElement)
      if (referenceInput) {
        slots.push(<ParamGroup key="reference-input" title="参考图/输入" fieldName="__reference_input" role="reference-input">
          <p className="studio-schema-input-slot__hint">在画布中使用「参考」按钮或连线添加参考图/素材，提交时自动带入当前模型的输入协议。</p>
        </ParamGroup>)
      }
      continue
    }
    if (role === 'count' && fixedSingleCount) continue
    for (const field of visibleFields) if (roles.get(field.name) === role) slots.push(renderPrimary({ role, field }))
  }
  for (const field of nestedFields) emitNested(field)

  return <div className="studio-schema-fields">
    {slots}
    {others.length ? <section className="studio-schema-more-params">
      <button type="button" className="studio-params-panel__group studio-schema-more-params__toggle" aria-expanded={moreOpen}
        onClick={() => setMoreOpen(open => !open)}>
        <h4>更多参数</h4>
        <span aria-hidden="true">{moreOpen ? '收起' : '展开'}</span>
      </button>
      {moreOpen ? <div className="studio-schema-more-params__content">
        {others.map(field => <OtherFieldEditor key={field.name} model={model} field={field} effective={effectiveOf(field)}
          rawValue={values[field.name]} disabled={isDisabled(field)} error={displayError(field)} allErrors={errors} errorPath={field.name} onChange={write(field)} />)}
      </div> : null}
    </section> : null}
  </div>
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
  const role = canvasSchemaVisualRole(model, field)
  const effective = value === undefined && !field.forbidden ? schemaFieldDefault(model, field) : value
  void title
  return <div className="studio-schema-field-single">
    <OtherFieldEditor model={model} field={field} effective={effective} rawValue={value}
      disabled={disabled} error={error} onChange={onChange} />
  </div>
}
