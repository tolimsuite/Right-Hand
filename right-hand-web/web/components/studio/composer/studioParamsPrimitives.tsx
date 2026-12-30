'use client'

import { useState } from 'react'
import { Slider } from 'antd'

/** Shared upstream parameter-panel primitives (extracted verbatim from StudioParamsPopover). */
export function ParamGroup({ title, children, variant, fieldName, role, titleAttr, description }: {
  title: string
  children: React.ReactNode
  variant?: 'ratios' | 'segmented' | 'choices' | 'quality'
  fieldName?: string
  role?: string
  titleAttr?: string
  /** Persistent Chinese explanation shown inside the group, not only as a hover title. */
  description?: string
}) {
  return <section
    className={`studio-params-panel__group${variant ? ` studio-params-panel__group--${variant}` : ''}`}
    data-studio-model-param={fieldName}
    data-schema-role={role}
    title={titleAttr ?? description}
  ><h4>{title}</h4><div>
    {description ? <p className="studio-schema-param__hint studio-schema-param__description" data-studio-param-description={fieldName || 'general'}>{description}</p> : null}
    {children}
  </div></section>
}

export function StudioVideoDurationSlider({ values, value, disabled, auto = false, discrete = false, selected = true, onCommit }: {
  values: number[]
  value: number
  disabled: boolean
  /** The selected value is the model's automatic-duration sentinel; the slider stays visible but locked. */
  auto?: boolean
  /** Discrete schemas expose their exact allowed seconds as clickable marks. */
  discrete?: boolean
  /** False when the model has no default and the user has not chosen a duration yet. */
  selected?: boolean
  onCommit: (duration: number) => void
}) {
  const [draft, setDraft] = useState<number | null>(null)
  const preview = draft ?? value
  const first = values[0]
  const last = values[values.length - 1]
  // Keep the model's exact selectable seconds, including gaps between valid durations.
  const marks = Object.fromEntries(values.map(duration => [duration, `${duration}s`]))

  return (
    <div className="studio-video-duration">
      {first !== last ? (
        <Slider
          min={first}
          max={last}
          step={null}
          marks={marks}
          value={preview}
          disabled={disabled || auto}
          tooltip={{ open: false }}
          ariaLabelForHandle="视频时长"
          ariaValueTextFormatterForHandle={(seconds) => `${seconds} 秒`}
          onChange={setDraft}
          onChangeComplete={(duration) => {
            setDraft(null)
            if (duration !== value) onCommit(duration)
          }}
        />
      ) : null}
      <span className="studio-video-duration__value" aria-hidden={first !== last || undefined}>
        {auto ? '自动' : `${preview} 秒`}
      </span>
      {discrete && values.length > 1 ? <div className="studio-schema-video-duration__ticks" role="group" aria-label="可选时长">
        {values.map(seconds => {
          const active = selected && !auto && preview === seconds
          return <button key={seconds} type="button" aria-pressed={active} className={active ? 'is-active' : ''}
            disabled={disabled || auto} onClick={() => { if (seconds !== value) onCommit(seconds) }}>{seconds}s</button>
        })}
      </div> : null}
    </div>
  )
}

export function formatQualityLabel(label: string): string {
  if (/^auto$/i.test(label)) return '自动'
  return label.replace(/^(\d+)\s*[x×*]\s*(\d+)$/i, '$1 × $2')
}
