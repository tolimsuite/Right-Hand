'use client'

import { useEffect, useRef, useState } from 'react'
import { ControlOutlined } from '@ant-design/icons'
import type { UserModelListItem } from '~/types/business-api'
import { StudioCanvasPopover } from '@/components/studio/canvas/StudioCanvasPopover'
import { StudioCanvasTooltip } from '@/components/studio/canvas/StudioCanvasTooltip'
import { getStudioComposerPopupContainer } from '~/utils/studio/studioComposerPopupContainer'
import { StudioChromeIcon } from '../theme/StudioChromeIcon'
import { StudioComposerChip } from './StudioComposerChip'
import { StudioSchemaParamsFields } from './StudioSchemaVideoField'
import { formatQualityLabel } from './studioParamsPrimitives'
import { canvasVideoCapabilityCode, canvasVideoCapabilityLabel } from '~/utils/studio/canvasGenerationModels'
import {
  canvasModelParameterErrors,
  canvasModelParameterFields,
  canvasModelParameterValues,
  canvasSchemaVisualRole,
  describeSchemaFieldValue,
  formatAreaTierLabel,
  schemaFieldDefault,
  videoAspectRatioDisplayLabel,
} from '~/utils/studio/modelParameterSchema'
import { subscribeStudioSchemaFocus } from '~/utils/studio/studioSchemaFocus'
import './studio-schema-params.css'

type GenerationOptions = Record<string, unknown> & { modelParameters?: Record<string, unknown> }
type MediaMode = 'image' | 'video' | 'text'

function modeOf(model: UserModelListItem, mediaKind?: 'image' | 'video' | 'text'): MediaMode {
  if (mediaKind) return mediaKind
  return model.modelType === 'video' ? 'video' : model.modelType === 'image' ? 'image' : 'text'
}

function qualityLabel(field: ReturnType<typeof canvasModelParameterFields>[number] | undefined, value: unknown): string {
  const explicit = field?.choices?.find(option => option.value === value || String(option.value) === String(value))
  if (explicit?.label && explicit.label !== String(explicit.value)) return explicit.label
  const areaTier = formatAreaTierLabel(value)
  if (areaTier) return areaTier
  const raw = String(value ?? '')
  if (/^\d+(?:\.\d+)?[kp]$/i.test(raw.trim())) return raw.trim().toUpperCase()
  return formatQualityLabel(raw)
}

function effectiveValue(model: UserModelListItem, field: ReturnType<typeof canvasModelParameterFields>[number], values: Record<string, unknown>) {
  const explicit = values[field.name]
  if (explicit !== undefined && explicit !== null) return explicit
  if (field.forbidden) return undefined
  return schemaFieldDefault(model, field)
}

/** Same summary semantics as the upstream StudioParamsPopover chip, computed from Heart schema fields. */
function schemaChipLabel(model: UserModelListItem, fields: ReturnType<typeof canvasModelParameterFields>, values: Record<string, unknown>, mode: MediaMode): string {
  const visibleFields = fields.filter(field => !field.hidden)
  type Entry = { field: ReturnType<typeof canvasModelParameterFields>[number]; value: unknown }
  const topEntries: Entry[] = visibleFields.map(field => ({ field, value: effectiveValue(model, field, values) }))
  // Provider settings objects (for example Kling settings) keep their own child schema; summarize
  // those children with the same role-based rules as top-level fields, without model-name branches.
  const nestedEntries: Entry[] = []
  for (const parent of visibleFields) {
    if (!parent.properties?.length) continue
    const parentValue = effectiveValue(model, parent, values)
    const object = parentValue && typeof parentValue === 'object' && !Array.isArray(parentValue) ? parentValue as Record<string, unknown> : {}
    for (const child of parent.properties) {
      if (child.hidden || child.forbidden) continue
      const value = object[child.name] !== undefined ? object[child.name] : schemaFieldDefault(model, child)
      if (value === undefined || value === null || value === '') continue
      nestedEntries.push({ field: child, value })
    }
  }
  const pick = (role: ReturnType<typeof canvasSchemaVisualRole>): Entry | undefined =>
    topEntries.find(entry => canvasSchemaVisualRole(model, entry.field) === role)
    ?? nestedEntries.find(entry => canvasSchemaVisualRole(model, entry.field) === role)
  const valueOf = (entry: Entry | undefined) => entry?.value === undefined || entry?.value === null || entry?.value === '' ? undefined : entry.value
  if (mode === 'text') {
    const parts: string[] = []
    for (const field of visibleFields) {
      const value = valueOf(topEntries.find(entry => entry.field === field))
      if (value === undefined) continue
      if (Array.isArray(value) || typeof value === 'object') continue
      parts.push(describeSchemaFieldValue(field, value))
      if (parts.length === 3) break
    }
    return parts.join(' · ') || '模型参数'
  }
  const parts: string[] = []
  const ratio = pick('aspect-ratio'); const ratioValue = valueOf(ratio)
  if (ratioValue !== undefined) parts.push(videoAspectRatioDisplayLabel(ratioValue))
  const quality = pick('quality'); const qualityValue = valueOf(quality)
  if (qualityValue !== undefined) parts.push(qualityLabel(quality?.field, qualityValue))
  if (mode === 'video') {
    const duration = pick('duration'); const durationValue = valueOf(duration)
    if (durationValue !== undefined) parts.push(Number(durationValue) === -1 ? '自动时长' : String(durationValue) + 's')
  }
  const count = pick('count'); const countValue = valueOf(count)
  if (countValue !== undefined) parts.push(String(countValue) + (mode === 'video' ? '个' : '张'))
  if (mode === 'video') {
    const audio = pick('audio'); const audioValue = valueOf(audio)
    if (audioValue !== undefined) parts.push(audioValue === true ? '含音频' : '无声')
  }
  if (!parts.length) {
    // Never surface technical/advanced fields (seed, pixel limits, session...) in the chip summary.
    const primaryRoles: ReturnType<typeof canvasSchemaVisualRole>[] = mode === 'video'
      ? ['aspect-ratio', 'duration', 'duration-default', 'quality', 'audio', 'multi-shot']
      : ['count', 'aspect-ratio', 'quality', 'custom-size', 'negative-prompt']
    for (const role of primaryRoles) {
      const entry = pick(role)
      const field = entry?.field
      const value = valueOf(entry)
      if (!entry || !field || field.name === 'settings') continue
      if (value === undefined || value === null || value === '') continue
      if (typeof value === 'object') continue
      const formatted = typeof value === 'boolean' ? (value ? '开启' : '关闭')
        : role === 'quality' || role === 'custom-size' ? qualityLabel(field, value)
        : role === 'aspect-ratio' ? videoAspectRatioDisplayLabel(value)
        : String(value) + (role === 'count' ? (mode === 'video' ? '个' : '张') : '')
      parts.push(formatted)
      if (parts.length === 3) break
    }
  }
  if (parts.length < 3) {
    const subjects = topEntries.find(entry => entry.field.name === 'subjects')?.value
    if (Array.isArray(subjects) && subjects.length) parts.push(subjects.length + '个主体')
  }
  if (parts.length < 3) {
    const logoParam = topEntries.find(entry => entry.field.name === 'logo_param')?.value
    const rect = logoParam && typeof logoParam === 'object' && !Array.isArray(logoParam)
      ? (logoParam as Record<string, unknown>).logo_rect : undefined
    if (rect && typeof rect === 'object' && !Array.isArray(rect)) {
      const values = rect as Record<string, unknown>
      if (['x', 'y', 'width', 'height'].every(key => typeof values[key] === 'number')) {
        parts.push('标识位置 ' + String(values.x) + ',' + String(values.y) + ' · ' + String(values.width) + '×' + String(values.height))
      }
    }
  }
  return parts.join(' · ') || '模型参数'
}

/** Renders only the parameter definitions declared by the selected Heart model, in the upstream visual language. */
export function StudioSchemaParamsPopover({ model, value, onChange, disabled, mediaKind, recommendedDurationSeconds, videoModeLabel, materials }: {
  model: UserModelListItem
  value: GenerationOptions
  onChange: (next: GenerationOptions) => void
  disabled?: boolean
  /** Only free-canvas video nodes opt into the visual video controls. */
  mediaKind?: 'image' | 'video' | 'text'
  recommendedDurationSeconds?: number | null
  /** Label of the currently resolved video generation mode (first template slot). */
  videoModeLabel?: string
  /** The real input materials this node will submit, for generic parameterRules conditions. */
  materials?: Record<string, number>
}) {
  const [open, setOpen] = useState(false)
  const [validated, setValidated] = useState(false)
  const [focusRequest, setFocusRequest] = useState<{ nonce: number; fieldKey: string } | null>(null)
  const panelRef = useRef<HTMLDivElement>(null)
  const mode = modeOf(model, mediaKind)
  const schemaScope = `${model.modelCode}\u0000${model.capabilityCode ?? ''}`
  useEffect(() => { setValidated(false) }, [schemaScope])
  const ruleContext = materials ? { materials } : undefined
  const materialKey = JSON.stringify(materials ?? {})
  const values = canvasModelParameterValues(model, value.modelParameters, ruleContext)
  const fields = canvasModelParameterFields(model, values, ruleContext)
  const visibleFields = fields.filter(field => !field.hidden)
  const errors = canvasModelParameterErrors(model, value.modelParameters, ruleContext)
  const errorsRef = useRef(errors)
  errorsRef.current = errors
  useEffect(() => subscribeStudioSchemaFocus(detail => {
    if (detail.key !== schemaScope || disabled) return
    const firstKey = Object.keys(errorsRef.current).find(key => key !== '__unknown__')
    if (!firstKey) return
    setValidated(true)
    setOpen(true)
    setFocusRequest({ nonce: detail.nonce, fieldKey: firstKey })
  }), [schemaScope, disabled])
  useEffect(() => {
    if (!open || !focusRequest) return
    let cancelled = false
    let timer = 0
    let attempts = 0
    // The portal can mount (or remount after closing) a frame later than the open state.
    // Keep retrying for a short bounded window instead of racing the first paint.
    const focusTarget = () => {
      if (cancelled) return
      const panel = panelRef.current
      const leaf = focusRequest.fieldKey.split('.').pop() || focusRequest.fieldKey
      const target = panel
        ? Array.from(panel.querySelectorAll<HTMLElement>('[data-studio-model-param]'))
          .find(element => element.getAttribute('data-studio-model-param') === leaf)
        : undefined
      const control = target?.querySelector<HTMLElement>('button:not([disabled]), [role="slider"], input:not([disabled]), textarea:not([disabled]), select:not([disabled])')
      if (target && control && control.getClientRects().length > 0) {
        target.scrollIntoView({ block: 'center', inline: 'nearest' })
        control.focus({ preventScroll: true })
        if (document.activeElement === control) return
      }
      if (target && target.getClientRects().length > 0) {
        target.scrollIntoView({ block: 'center', inline: 'nearest' })
        target.tabIndex = -1
        target.focus({ preventScroll: true })
        if (document.activeElement === target) return
      }
      attempts += 1
      if (attempts < 40) timer = window.setTimeout(focusTarget, 50)
    }
    timer = window.setTimeout(focusTarget, 50)
    return () => { cancelled = true; window.clearTimeout(timer) }
  }, [open, focusRequest])
  const declaredNames = new Set(canvasModelParameterFields(model, value.modelParameters).map(field => field.name))
  const staleKeys = Object.keys(value.modelParameters ?? {}).filter(key => !declaredNames.has(key))
  const label = schemaChipLabel(model, visibleFields, values, mode)
  // When a legal option disappears because real inputs changed (for example auto after removing",
  // all reference images, or negative_prompt after attaching one), persist the cleaned values.
  // Unknown keys stay untouched so the explicit unsupported-parameter error is never hidden.
  useEffect(() => {
    if (!materials) return
    const raw = value.modelParameters ?? {}
    const known = canvasModelParameterValues(model, raw, ruleContext)
    const unknown = Object.fromEntries(Object.entries(raw).filter(([key]) => !declaredNames.has(key)))
    const cleaned = { ...unknown, ...known }
    if (JSON.stringify(cleaned) !== JSON.stringify(raw)) onChange({ ...value, modelParameters: Object.keys(cleaned).length ? cleaned : undefined })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [schemaScope, materialKey])
  const resolvedModeLabel = mode === 'video'
    ? (videoModeLabel || canvasVideoCapabilityLabel(canvasVideoCapabilityCode(model.capabilityCode, model.generateMode, (model.capability as { label?: string } | undefined)?.label)))
    : undefined
  const write = (name: string, nextValue: unknown) => {
    setValidated(true)
    // Keep stale unknown keys so the explicit error remains until the user restores defaults.
    const next: Record<string, unknown> = Object.fromEntries(Object.entries(value.modelParameters ?? {}).filter(([key]) => !declaredNames.has(key)))
    Object.assign(next, values)
    if (nextValue === undefined) delete next[name]
    else next[name] = nextValue
    // Rules can narrow another field after the user changes this one (for example quality=1080p
    // narrows duration to [5,8], or a custom size forbids area/aspect_ratio). Reset now-invalid
    // dependent selections to the model default instead of leaving an unfixable stale value.
    if (nextValue !== undefined) {
      const nextFields = canvasModelParameterFields(model, next, ruleContext)
      for (const key of Object.keys(next)) {
        if (key === name) continue
        const field = nextFields.find(item => item.name === key)
        if (!field || field.forbidden) { delete next[key]; continue }
        const value = next[key]
        if (field.choices?.length && !field.choices.some(choice => choice.value === value)) { delete next[key]; continue }
        if ((field.type === 'number' || field.type === 'integer') && typeof value === 'number') {
          if ((field.type === 'integer' || key === 'n' || key === 'expectedImageCount') && !Number.isInteger(value)) delete next[key]
          else if (field.minimum !== undefined && value < field.minimum) delete next[key]
          else if (field.maximum !== undefined && value > field.maximum) delete next[key]
          else if (field.step !== undefined && field.step > 0 && Math.abs((value - (field.minimum ?? 0)) / field.step - Math.round((value - (field.minimum ?? 0)) / field.step)) > 1e-9) delete next[key]
        }
      }
    }
    // Persist the same rule-cleaned values the user actually sees (for example nested
    // dynamic_range=hdr after switching to 720p must be stored as sdr immediately, not only
    // after the next mount). Unknown keys are preserved so their explicit error is not hidden.
    const unknownEntries = Object.fromEntries(Object.entries(next).filter(([key]) => !declaredNames.has(key)))
    const cleaned = { ...unknownEntries, ...canvasModelParameterValues(model, next, ruleContext) }
    onChange({ ...value, modelParameters: Object.keys(cleaned).length ? cleaned : undefined })
  }
  if (!visibleFields.length) return null
  const ariaLabel = mode === 'image' ? '图片生成参数' : mode === 'video' ? '视频生成参数' : '模型参数'
  return <StudioCanvasPopover
    trigger="click"
    nodePlacement
    arrow={false}
    open={!disabled && open}
    onOpenChange={next => { if (!disabled) setOpen(next) }}
    getPopupContainer={getStudioComposerPopupContainer}
    classNames={{ root: 'studio-composer-popover studio-composer-popover--canvas' }}
    content={<div ref={panelRef} className="studio-params-panel studio-params-panel--generation studio-schema-params" role="dialog" aria-label={ariaLabel}
      data-studio-schema-model={model.modelCode} data-studio-schema-capability={model.capabilityCode ?? ''}>
      {staleKeys.length ? <p role="alert" className="studio-schema-param__error">当前模型不支持参数：{staleKeys.join('、')}。请恢复模型默认后重新选择。</p> : null}
      <StudioSchemaParamsFields model={model} fields={visibleFields} values={values} errors={errors} disabled={disabled} mediaKind={mode} recommendedDurationSeconds={recommendedDurationSeconds} videoModeLabel={resolvedModeLabel} showValidation={validated} onChange={write} />
      {Object.keys(values).length || staleKeys.length ? <button type="button" className="studio-schema-params__reset" disabled={disabled}
        onClick={() => { setValidated(false); onChange({ ...value, modelParameters: undefined }) }}>恢复模型默认</button> : null}
    </div>}
  >
    <StudioCanvasTooltip title={label} open={open ? false : undefined}>
      <span className={'studio-composer-chip-trigger studio-composer-chip-trigger--params-' + (mode === 'text' ? 'image' : mode)}>
        <StudioComposerChip
          className={'studio-composer-chip--params studio-composer-chip--params-' + (mode === 'text' ? 'image' : mode)}
          icon={<StudioChromeIcon name="generationParams" fallback={<ControlOutlined />} />}
          label={label}
          aria-label={'生成参数：' + label}
          aria-haspopup="dialog"
          aria-expanded={open}
          disabled={disabled}
        />
      </span>
    </StudioCanvasTooltip>
  </StudioCanvasPopover>
}
