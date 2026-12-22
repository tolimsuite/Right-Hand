'use client'

import { useEffect, useState } from 'react'
import type { UserModelListItem } from '~/types/business-api'
import { AspectRatioShape } from '@/components/common/aspect-ratio-picker/AspectRatioPickerPopover'
import {
  canvasSchemaFieldAllowsCustomSize,
  canvasSchemaVisualRole,
  canvasVideoDurationControl,
  schemaFieldDefault,
  videoAspectRatioDisplayLabel,
  type CanvasSchemaChoice,
  type CanvasSchemaField,
  type CanvasSchemaVisualRole,
} from '~/utils/studio/modelParameterSchema'
import { ParamGroup, StudioVideoDurationSlider, formatQualityLabel } from './studioParamsPrimitives'
import './studio-schema-params.css'

type MediaMode = 'image' | 'video' | 'text'

const IMAGE_PRIMARY: CanvasSchemaVisualRole[] = ['aspect-ratio', 'count', 'quality', 'custom-size', 'background', 'output-format', 'watermark']
const VIDEO_PRIMARY: CanvasSchemaVisualRole[] = ['aspect-ratio', 'duration', 'audio', 'count', 'quality', 'custom-size']

const FIELD_TITLES: Record<string, string> = {
  size: '尺寸', resolution: '清晰度', quality: '清晰度', area: '清晰度',
  aspect_ratio: '比例', ratio: '比例', aspectRatio: '比例',
  n: '张数', expectedImageCount: '张数', duration: '视频时长', durationSeconds: '视频时长',
  audio: '音频', generate_audio: '音频', generate_audio_switch: '音频',
  background: '背景', output_format: '输出格式', watermark: '水印', aigc_watermark: '水印',
  negative_prompt: '反向提示词', negativePrompt: '反向提示词', seed: '随机种子',
  camera_movement: '镜头运动', response_format: '返回格式', output_compression: '输出压缩率',
  disable_prompt_enhanced: '关闭提示词增强', layer_decomposition: '图层拆分',
  optimize_prompt_options: '提示词优化选项', prompt_optimizer: '提示词优化',
  fast_pretreatment: '快速预处理', generate_multi_clip_switch: '多片段生成',
  motion: '运动强度', shootingTechnique: '拍摄手法', extra: '扩展参数',
  generate_max_pixels: '目标面积档位', resize_max_pixels: '参考图最大像素',
  result_type: '生成类型', series_amount: '组图张数',
  footnote: '水印文字', session: '会话 ID', use_search_tool: '联网搜索增强',
  gender: '音色性别', lyrics: '歌词',
}

const TEXT_FORMAT_HINTS: Record<string, string> = {
  aspect_ratio: '比例格式 X:Y，例如 16:9；auto 表示自适应',
  ratio: '比例格式 X:Y，例如 16:9；auto 表示自适应',
  aspectRatio: '比例格式 X:Y，例如 16:9；auto 表示自适应',
  size: '宽x高，例如 1280x720；也可以按模型说明填写 auto',
}

function fieldTitle(field: CanvasSchemaField): string {
  return FIELD_TITLES[field.name] || field.label || field.name
}

/** Hints are display-only; choices/defaults are never inferred from free-form descriptions. */
function basicTextGuidance(field: CanvasSchemaField, defaultValue: unknown): { placeholder: string; hint?: string } {
  const formatHint = TEXT_FORMAT_HINTS[field.name]
  if (defaultValue !== undefined) {
    return { placeholder: '默认 ' + String(defaultValue), hint: formatHint }
  }
  if (formatHint) return { placeholder: formatHint, hint: formatHint }
  const description = field.description?.trim()
  return {
    placeholder: field.required ? '请填写' : '请输入' + fieldTitle(field),
    ...(description ? { hint: description } : {}),
  }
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

function BasicSchemaInput({ model, field, value, disabled, id, onChange }: {
  model: UserModelListItem
  field: CanvasSchemaField
  value: unknown
  disabled?: boolean
  id: string
  onChange: (value: unknown) => void
}) {
  const defaultValue = schemaFieldDefault(model, field)
  if (field.kind === 'json') return <JsonSchemaValue field={field} value={value} defaultValue={defaultValue} disabled={disabled} onChange={onChange} />
  if (field.kind === 'number') {
    return <>
      <input id={id} className="studio-schema-input" type="number" aria-label={field.label}
        value={typeof value === 'number' || typeof value === 'string' ? value : ''}
        min={field.minimum} max={field.maximum} step={field.step ?? 'any'} disabled={disabled}
        placeholder={defaultValue === undefined ? (field.required ? '请填写' : '') : '默认 ' + String(defaultValue)}
        onChange={event => {
          const raw = event.target.value
          if (raw === '') onChange(undefined)
          else {
            const numeric = Number(raw)
            onChange(Number.isFinite(numeric) ? numeric : raw)
          }
        }} />
      {field.numericConstraintsMissing && !field.forbidden
        ? <p className="studio-schema-param__hint">缺少取值范围或步长配置，请联系管理员补全；补全前可留空由模型处理。</p> : null}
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

function qualityDisplayLabel(value: unknown): string {
  const raw = String(value ?? '')
  if (/^\d+(?:\.\d+)?[kp]$/i.test(raw.trim())) return formatQualityLabel(raw.trim().toUpperCase())
  return formatQualityLabel(raw)
}

function choiceLabel(role: CanvasSchemaVisualRole | 'watermark', choice: CanvasSchemaChoice): string {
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
    return <button key={String(choice.value)} type="button" aria-pressed={active} aria-label={choiceLabel(role, choice)}
      title={String(choice.value)} data-choice-value={String(choice.value)} className={active ? 'is-active' : ''} disabled={disabled}
      onClick={() => onChange(choice.value)}>
      {role === 'aspect-ratio' ? <AspectRatioShape value={String(choice.value)} /> : null}
      <span>{choiceLabel(role, choice)}</span>
    </button>
  })}</>
}

function RatioGroup({ field, effective, disabled, error, onChange }: {
  field: CanvasSchemaField
  effective: unknown
  disabled?: boolean
  error?: string
  onChange: (value: unknown) => void
}) {
  return <ParamGroup title={field.required ? '比例 *' : '比例'} variant="ratios" fieldName={field.name} role="aspect-ratio" titleAttr={field.description}>
    <ChoiceButtons role="aspect-ratio" field={field} effective={effective} disabled={disabled} onChange={onChange} />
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
  const choices = (field.choices ?? []).filter(choice => typeof choice.value === 'boolean')
    .sort((a, b) => Number(a.value) - Number(b.value))
  return <ParamGroup title={field.required ? '音频 *' : '音频'} variant="segmented" fieldName={field.name} role="audio" titleAttr={field.description}>
    {choices.map(choice => {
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
  return <ParamGroup title={title} fieldName={field.name} role="duration" titleAttr={field.description}>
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
      disabled={Boolean(disabled) || isAuto}
      onCommit={(duration) => { if (duration !== selectedManual) onChange(duration) }}
    /> : null}
    {!selectedManual && supportsAutomatic ? <span className="studio-schema-default">自动时长</span> : null}
    <RequiredHint field={field} effective={effective} />
    {effective === -1 && !supportsAutomatic ? <span className="studio-schema-default">-1 秒</span> : null}
    {effective !== undefined && effective !== -1 && !isManual(effective) ? <span className="studio-schema-default">{valueLabel}</span> : null}
    <SchemaError field={field} error={error} />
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
    return <ParamGroup title={title} fieldName={field.name} role="count" titleAttr={field.description}>
      <BasicSchemaInput model={model} field={field} value={effective} disabled={disabled} id={parameterId(model, field)} onChange={onChange} />
      <SchemaError field={field} error={error} />
    </ParamGroup>
  }
  return <ParamGroup title={title} variant="choices" fieldName={field.name} role="count" titleAttr={field.description}>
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
  return <ParamGroup title={field.required ? '清晰度 *' : '清晰度'} variant="quality" fieldName={field.name} role="quality" titleAttr={field.description}>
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
  return <ParamGroup title={field.required ? '自定义尺寸 *' : '自定义尺寸'} fieldName={field.name} role="custom-size" titleAttr={field.description}>
    <input type="text" className="studio-schema-input studio-schema-custom-size" aria-label="自定义尺寸（宽x高）"
      placeholder="宽x高，例如 1280x720；或 auto" value={value == null ? '' : String(value)} maxLength={30} disabled={disabled}
      onChange={event => onChange(event.target.value || undefined)} />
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
  return <ParamGroup title={(FIELD_TITLES[field.name] || field.label) + (field.required ? ' *' : '')} variant="choices"
    fieldName={field.name} role="choice-tiles" titleAttr={field.description}>
    <ChoiceButtons role="choice-tiles" field={field} effective={effective} disabled={disabled} onChange={onChange} />
    <RequiredHint field={field} effective={effective} />
    <SchemaError field={field} error={error} />
  </ParamGroup>
}

function OtherFieldEditor({ model, field, effective, rawValue, disabled, error, onChange }: {
  model: UserModelListItem
  field: CanvasSchemaField
  effective: unknown
  rawValue: unknown
  disabled?: boolean
  error?: string
  onChange: (value: unknown) => void
}) {
  if (field.hidden) return null
  const role = canvasSchemaVisualRole(model, field)
  if (role === 'choice-tiles' || role === 'quality' || role === 'aspect-ratio' || role === 'background' || role === 'output-format' || role === 'watermark' || role === 'audio') {
    const title = role === 'quality' ? '清晰度'
      : role === 'aspect-ratio' ? '比例'
      : role === 'background' ? '背景'
      : role === 'output-format' ? '输出格式'
      : role === 'watermark' || field.name.includes('watermark') ? '水印'
      : role === 'audio' ? '音频'
      : (FIELD_TITLES[field.name] || field.label)
    const variant = role === 'quality' ? 'quality' : role === 'audio' ? 'segmented' : role === 'aspect-ratio' ? 'ratios' : 'choices'
    const displayRole = role === 'audio' ? 'audio' : role
    if (role === 'aspect-ratio') return <RatioGroup field={field} effective={effective} disabled={disabled} error={error} onChange={onChange} />
    if (role === 'audio') return <AudioGroup field={field} effective={effective} disabled={disabled} error={error} onChange={onChange} />
    return <ParamGroup title={title + (field.required ? ' *' : '')} variant={variant} fieldName={field.name} role={displayRole} titleAttr={field.description}>
      <ChoiceButtons role={role === 'watermark' ? 'watermark' : role} field={field} effective={effective} disabled={disabled} onChange={onChange} />
      <RequiredHint field={field} effective={effective} />
      <SchemaError field={field} error={error} />
    </ParamGroup>
  }
  if (role === 'count') return <CountGroup model={model} mode={modeOf(model)} field={field} effective={effective} disabled={disabled} error={error} onChange={onChange} />
  const title = (FIELD_TITLES[field.name] || field.label) + (field.required ? ' *' : '')
  if (role === 'json') {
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
  const [moreOpen, setMoreOpen] = useState(true)
  const mode = modeOf(model, mediaKind)
  const visibleFields = fields.filter(field => !field.hidden)
  const roles = new Map(visibleFields.map(field => [field.name, canvasSchemaVisualRole(model, field)]))
  const effectiveOf = (field: CanvasSchemaField) => effectiveValue(model, field, values)
  const write = (field: CanvasSchemaField) => (next: unknown) => onChange(field.name, next)
  const isDisabled = (field: CanvasSchemaField) => Boolean(disabled) || Boolean(field.forbidden)
  const displayError = (field: CanvasSchemaField) => {
    const error = errors[field.name]
    if (!error) return undefined
    if (!showValidation && error === '请填写此项') return undefined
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
  const hasCountField = visibleFields.some(field => roles.get(field.name) === 'count')
  // Upstream shows the fixed count hint for single-image models; only trust explicit model limits.
  const fixedSingleCount = mode === 'image' && !hasCountField && (maxOutput === 1 || (maxOutput === undefined && defaultOutput === 1))
  const primary: Array<{ role: CanvasSchemaVisualRole; field?: CanvasSchemaField }> = []
  for (const role of order) {
    if (role === 'custom-size') continue
    if (role === 'count' && fixedSingleCount) { primary.push({ role }); continue }
    for (const field of visibleFields) if (roles.get(field.name) === role) primary.push({ role, field })
  }
  const customField = visibleFields.find(field => roles.get(field.name) === 'custom-size')
  const qualityWithCustom = mode === 'image'
    ? visibleFields.find(field => roles.get(field.name) === 'quality' && canvasSchemaFieldAllowsCustomSize(model, field))
    : undefined
  const primaryNames = new Set(primary.flatMap(item => item.field ? [item.field.name] : []))
  if (customField) primaryNames.add(customField.name)
  if (qualityWithCustom) primaryNames.add(qualityWithCustom.name)
  const others = visibleFields.filter(field => !primaryNames.has(field.name))

  const renderPrimary = ({ role, field }: { role: CanvasSchemaVisualRole; field?: CanvasSchemaField }) => {
    if (!field) {
      if (role !== 'count') return null
      return <ParamGroup key="fixed-single-count" title="张数" variant="choices" role="count">
        <p className="studio-params-panel__fixed-count">当前模型仅支持 {maxOutput ?? defaultOutput ?? 1} 张</p>
      </ParamGroup>
    }
    const effective = effectiveOf(field)
    const common = { field, effective, disabled: isDisabled(field), error: displayError(field), onChange: write(field) }
    switch (role) {
      case 'aspect-ratio': return <RatioGroup key={field.name} {...common} />
      case 'audio': return <AudioGroup key={field.name} {...common} />
      case 'duration': return <DurationEditor key={field.name} field={field} rawValue={effective} disabled={common.disabled} error={common.error} recommendedDurationSeconds={recommendedDurationSeconds} onChange={common.onChange} />
      case 'count': return <CountGroup key={field.name} model={model} mode={mode} {...common} />
      case 'quality': return <QualityGroup key={field.name} {...common} />
      case 'background':
      case 'output-format':
      case 'watermark': return <ImageOutputGroup key={field.name} role={role} {...common} />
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

  const beforeCustom = primary.filter(item => order.indexOf(item.role) < order.indexOf('custom-size'))
  const afterCustom = primary.filter(item => order.indexOf(item.role) > order.indexOf('custom-size'))

  return <div className="studio-schema-fields">
    {beforeCustom.map(renderPrimary)}
    {customSizeElement}
    {afterCustom.map(renderPrimary)}
    {others.length ? <section className="studio-schema-more-params">
      <button type="button" className="studio-params-panel__group studio-schema-more-params__toggle" aria-expanded={moreOpen}
        onClick={() => setMoreOpen(open => !open)}>
        <h4>更多参数</h4>
        <span aria-hidden="true">{moreOpen ? '收起' : '展开'}</span>
      </button>
      {moreOpen ? <div className="studio-schema-more-params__content">
        {others.map(field => <OtherFieldEditor key={field.name} model={model} field={field} effective={effectiveOf(field)}
          rawValue={values[field.name]} disabled={isDisabled(field)} error={displayError(field)} onChange={write(field)} />)}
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
