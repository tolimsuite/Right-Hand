'use client'

import { useState } from 'react'
import { Slider } from 'antd'

/** Shared upstream parameter-panel primitives (extracted verbatim from StudioParamsPopover). */
export function ParamGroup({ title, children, variant, fieldName, role, titleAttr }: {
  title: string
  children: React.ReactNode
  variant?: 'ratios' | 'segmented' | 'choices' | 'quality'
  fieldName?: string
  role?: string
  titleAttr?: string
}) {
  return <section
    className={`studio-params-panel__group${variant ? ` studio-params-panel__group--${variant}` : ''}`}
    data-studio-model-param={fieldName}
    data-schema-role={role}
    title={titleAttr}
  ><h4>{title}</h4><div>{children}</div></section>
}

export function StudioVideoDurationSlider({ values, value, disabled, onCommit }: {
  values: number[]
  value: number
  disabled: boolean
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
          disabled={disabled}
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
        {disabled ? '自动' : `${preview} 秒`}
      </span>
    </div>
  )
}

export function formatQualityLabel(label: string): string {
  if (/^auto$/i.test(label)) return '自动'
  return label.replace(/^(\d+)\s*[x×*]\s*(\d+)$/i, '$1 × $2')
}