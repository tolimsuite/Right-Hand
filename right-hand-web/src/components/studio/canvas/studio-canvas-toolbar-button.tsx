'use client'

import type { ReactNode } from 'react'
import { DownOutlined } from '@ant-design/icons'
import { StudioCanvasTooltip } from './studio-canvas-tooltip'
import { StudioChromeIcon, type StudioChromeIconName } from '../theme/studio-chrome-icon'

export interface StudioCanvasToolbarButtonProps {
  label: string
  icon: ReactNode
  iconName?: StudioChromeIconName
  active?: boolean
  disabled?: boolean
  showLabel?: boolean
  caret?: boolean
  expanded?: boolean
  onClick?: () => void
}

export function StudioCanvasToolbarButton({
  label,
  icon,
  iconName,
  active = false,
  disabled = false,
  showLabel = false,
  caret = false,
  expanded = false,
  onClick
}: StudioCanvasToolbarButtonProps) {
  const button = (
    <button
      type="button"
      className={[
        'studio-canvas-glass-toolbar__btn',
        showLabel ? 'studio-canvas-glass-toolbar__btn--labeled' : '',
        caret && !showLabel ? 'studio-canvas-glass-toolbar__btn--icon-caret' : '',
        active || expanded ? 'is-active' : ''
      ].filter(Boolean).join(' ')}
      aria-label={label}
      aria-haspopup={caret ? 'menu' : undefined}
      aria-expanded={caret ? expanded : undefined}
      disabled={disabled}
      onClick={onClick}
    >
      {iconName ? <StudioChromeIcon name={iconName} fallback={icon} /> : icon}
      {showLabel ? <span className="studio-canvas-glass-toolbar__label">{label}</span> : null}
      {caret ? <DownOutlined className="studio-canvas-glass-toolbar__caret" aria-hidden /> : null}
    </button>
  )

  if (showLabel || caret) return button

  return (
    <StudioCanvasTooltip title={disabled ? `${label}暂不可用` : label}>
      {button}
    </StudioCanvasTooltip>
  )
}

export default StudioCanvasToolbarButton
