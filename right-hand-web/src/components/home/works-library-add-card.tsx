'use client'

import {PlusOutlined} from '@ant-design/icons'
import type {MouseEvent as ReactMouseEvent, ReactNode} from 'react'

export interface WorksLibraryAddCardProps {
    label: string
    hint?: string
    disabled?: boolean
    ariaLabel?: string
    icon?: ReactNode
    onClick?: (event: ReactMouseEvent<HTMLButtonElement>) => void
}

export function WorksLibraryAddCard({
                                        label,
                                        hint,
                                        disabled = false,
                                        ariaLabel,
                                        icon,
                                        onClick
                                    }: WorksLibraryAddCardProps) {
    function handleClick(event: ReactMouseEvent<HTMLButtonElement>) {
        if (disabled) return
        onClick?.(event)
    }

    return (
        <button
            type="button"
            className="works-lib-add-card"
            disabled={disabled}
            aria-label={ariaLabel || label}
            onClick={handleClick}
        >
            <span className="works-lib-add-card__sizer" aria-hidden="true"/>
            <div className="works-lib-add-card__cover">
                <div className="works-lib-add-card__content">
          <span className="works-lib-add-card__icon-wrap">
            {icon ?? <PlusOutlined className="works-lib-add-card__icon"/>}
          </span>
                    <span className="works-lib-add-card__label">{label}</span>
                    {hint ? <span className="works-lib-add-card__hint">{hint}</span> : null}
                </div>
            </div>
            <div className="works-lib-add-card__body" aria-hidden="true"/>
        </button>
    )
}

export default WorksLibraryAddCard
