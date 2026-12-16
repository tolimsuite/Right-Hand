'use client'

import {useTranslation} from '@/locales'
import type {ReactNode} from 'react'
import {BulbOutlined} from '@ant-design/icons'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'

export function StudioCanvasAssistantTurn({
    children,
    label,
    className = '',
    author
}: {
    children: ReactNode
    label: string
    className?: string
    author?: string
}) {
    const translate = useTranslation()
    const resolvedAuthor = author ?? translate('components.studio.shell.studio.canvas.assistant.turn.b0cee48d')
    return (
        <article className={`canvas-assistant-turn ${className}`} aria-label={label}>
            <div className="canvas-assistant-message__author">
                <span>
                    <BulbOutlined aria-hidden />
                </span>
                {resolvedAuthor}
            </div>
            <div className="canvas-assistant-turn__body">{children}</div>
        </article>
    )
}

export function StudioCanvasAssistantAction({
    children,
    onClick,
    disabled,
    reason,
    primary = false,
    label
}: {
    children: ReactNode
    onClick: () => void
    disabled?: boolean
    reason?: string
    primary?: boolean
    label?: string
}) {
    useTranslation()
    return (
        <StudioCanvasTooltip title={reason}>
            <button
                type="button"
                aria-label={label}
                className={`canvas-assistant-action${primary ? ' is-primary' : ''}`}
                disabled={disabled}
                onClick={onClick}
            >
                {children}
            </button>
        </StudioCanvasTooltip>
    )
}
