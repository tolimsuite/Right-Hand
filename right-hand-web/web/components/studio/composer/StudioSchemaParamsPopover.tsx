'use client'

import { useEffect, useState } from 'react'
import { ControlOutlined } from '@ant-design/icons'
import type { UserModelListItem } from '~/types/business-api'
import { StudioCanvasPopover } from '@/components/studio/canvas/StudioCanvasPopover'
import { StudioCanvasTooltip } from '@/components/studio/canvas/StudioCanvasTooltip'
import { getStudioComposerPopupContainer } from '~/utils/studio/studioComposerPopupContainer'
import { StudioChromeIcon } from '../theme/StudioChromeIcon'
import { StudioComposerChip } from './StudioComposerChip'
import { StudioSchemaParamsFields } from './StudioSchemaVideoField'
import { formatQualityLabel } from './studioParamsPrimitives'
import {
  canvasModelParameterErrors,
  canvasModelParameterFields,
  canvasModelParameterValues,
  canvasSchemaVisualRole,
  schemaFieldDefault,
  videoAspectRatioDisplayLabel,
} from '~/utils/studio/modelParameterSchema'
import './studio-schema-params.css'

type GenerationOptions = Record<string, unknown> & { modelParameters?: Record<string, unknown> }
type MediaMode = 'image' | 'video' | 'text'

function modeOf(model: UserModelListItem, mediaKind?: 'image' | 'video' | 'text'): MediaMode {
  if (mediaKind) return mediaKind
  return model.modelType === 'video' ? 'video' : model.modelType === 'image' ? 'image' : 'text'
}

function qualityLabel(value: unknown): string {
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
  const byRole = (role: ReturnType<typeof canvasSchemaVisualRole>) => visibleFields.find(field => canvasSchemaVisualRole(model, field) === role)
  const valueOf = (field: ReturnType<typeof canvasModelParameterFields>[number] | undefined) => {
    if (!field) return undefined
    const value = effectiveValue(model, field, values)
    return value === undefined || value === null || value === '' ? undefined : value
  }
  if (mode === 'text') {
    const parts: string[] = []
    for (const field of visibleFields) {
      const value = valueOf(field)
      if (value === undefined) continue
      if (Array.isArray(value) || typeof value === 'object') continue
      parts.push(typeof value === 'boolean' ? (value ? '开启' : '关闭') : String(value))
      if (parts.length === 3) break
    }
    return parts.join(' · ') || '模型参数'
  }
  const parts: string[] = []
  const ratioField = byRole('aspect-ratio')
  const ratioValue = valueOf(ratioField)
  if (ratioValue !== undefined) parts.push(videoAspectRatioDisplayLabel(ratioValue))
  const qualityValue = valueOf(byRole('quality'))
  if (qualityValue !== undefined) parts.push(qualityLabel(qualityValue))
  if (mode === 'video') {
    const durationValue = valueOf(byRole('duration'))
    if (durationValue !== undefined) parts.push(Number(durationValue) === -1 ? '自动时长' : String(durationValue) + 's')
  }
  const countValue = valueOf(byRole('count'))
  if (countValue !== undefined) parts.push(String(countValue) + (mode === 'video' ? '个' : '张'))
  if (mode === 'video') {
    const audioValue = valueOf(byRole('audio'))
    if (audioValue !== undefined) parts.push(audioValue === true ? '含音频' : '无声')
  }
  if (!parts.length) {
    for (const field of visibleFields) {
      const value = valueOf(field)
      if (value === undefined || typeof value === 'object') continue
      parts.push(typeof value === 'boolean' ? (value ? '开启' : '关闭') : String(value))
      if (parts.length === 3) break
    }
  }
  return parts.join(' · ') || '模型参数'
}

/** Renders only the parameter definitions declared by the selected Heart model, in the upstream visual language. */
export function StudioSchemaParamsPopover({ model, value, onChange, disabled, mediaKind, recommendedDurationSeconds }: {
  model: UserModelListItem
  value: GenerationOptions
  onChange: (next: GenerationOptions) => void
  disabled?: boolean
  /** Only free-canvas video nodes opt into the visual video controls. */
  mediaKind?: 'image' | 'video' | 'text'
  recommendedDurationSeconds?: number | null
}) {
  const [open, setOpen] = useState(false)
  const [validated, setValidated] = useState(false)
  const mode = modeOf(model, mediaKind)
  const schemaScope = `${model.modelCode}\u0000${model.capabilityCode ?? ''}`
  useEffect(() => { setValidated(false) }, [schemaScope])
  const values = canvasModelParameterValues(model, value.modelParameters)
  const fields = canvasModelParameterFields(model, values)
  const visibleFields = fields.filter(field => !field.hidden)
  const errors = canvasModelParameterErrors(model, value.modelParameters)
  const label = schemaChipLabel(model, visibleFields, values, mode)
  const write = (name: string, nextValue: unknown) => {
    setValidated(true)
    const next = { ...values }
    if (nextValue === undefined) delete next[name]
    else next[name] = nextValue
    // Rules can narrow another field after the user changes this one (for example quality=1080p
    // narrows duration to [5,8], or a custom size forbids area/aspect_ratio). Reset now-invalid
    // dependent selections to the model default instead of leaving an unfixable stale value.
    if (nextValue !== undefined) {
      const nextFields = canvasModelParameterFields(model, next)
      for (const key of Object.keys(next)) {
        if (key === name) continue
        const field = nextFields.find(item => item.name === key)
        if (!field || field.forbidden) { delete next[key]; continue }
        const value = next[key]
        if (field.choices?.length && !field.choices.some(choice => choice.value === value)) { delete next[key]; continue }
        if ((field.type === 'number' || field.type === 'integer') && typeof value === 'number') {
          if (field.minimum !== undefined && value < field.minimum) delete next[key]
          else if (field.maximum !== undefined && value > field.maximum) delete next[key]
        }
      }
    }
    onChange({ ...value, modelParameters: Object.keys(next).length ? next : undefined })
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
    content={<div className="studio-params-panel studio-params-panel--generation studio-schema-params" role="dialog" aria-label={ariaLabel}
      data-studio-schema-model={model.modelCode} data-studio-schema-capability={model.capabilityCode ?? ''}>
      <StudioSchemaParamsFields model={model} fields={visibleFields} values={values} errors={errors} disabled={disabled} mediaKind={mode} recommendedDurationSeconds={recommendedDurationSeconds} showValidation={validated} onChange={write} />
      {Object.keys(values).length ? <button type="button" className="studio-schema-params__reset" disabled={disabled}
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
