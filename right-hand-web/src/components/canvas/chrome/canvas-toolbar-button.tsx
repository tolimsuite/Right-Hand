'use client'

import {useTranslation} from '@/locales'
import type {ReactNode} from 'react'
import {DownOutlined} from '@ant-design/icons'
import {CanvasTooltip} from './canvas-tooltip'
import {StudioChromeIcon, type StudioChromeIconName} from '@/components/studio/theme/studio-chrome-icon'

export interface CanvasToolbarButtonProps {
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

export function CanvasToolbarButton({
                                        label,
                                        icon,
                                        iconName,
                                        active = false,
                                        disabled = false,
                                        showLabel = false,
                                        caret = false,
                                        expanded = false,
                                        onClick
                                    }: CanvasToolbarButtonProps) {
    const translate = useTranslation()
    const button = (
        <button
            type="button"
            className={[
                'canvas-glass-toolbar__btn',
                showLabel ? 'canvas-glass-toolbar__btn--labeled' : '',
                caret && !showLabel ? 'canvas-glass-toolbar__btn--icon-caret' : '',
                active || expanded ? 'is-active' : ''
            ].filter(Boolean).join(' ')}
            aria-label={label}
            aria-haspopup={caret ? 'menu' : undefined}
            aria-expanded={caret ? expanded : undefined}
            disabled={disabled}
            onClick={onClick}
        >
            {iconName ? <StudioChromeIcon name={iconName} fallback={icon}/> : icon}
            {showLabel ? <span className="canvas-glass-toolbar__label">{label}</span> : null}
            {caret ? <DownOutlined className="canvas-glass-toolbar__caret" aria-hidden/> : null}
        </button>
    )

    if (showLabel || caret) return button

    return (
        <CanvasTooltip
            title={disabled ? translate('components.canvas.chrome.canvas.toolbar.button.d4adabd6', {p0: (label) ?? ''}) : label}>
            {button}
        </CanvasTooltip>
    )
}

export default CanvasToolbarButton
