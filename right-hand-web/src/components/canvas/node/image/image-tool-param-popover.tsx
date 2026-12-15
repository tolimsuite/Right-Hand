'use client'

import {CanvasPopover} from '../../chrome/canvas-popover'
import type {ReactNode} from 'react'
import type {TooltipPlacement} from 'antd/es/tooltip'
import '@/components/studio/composer/studio-image-ai-tools-styles'

const PARAM_POPOVER_CLASS =
    'composer-popover composer-popover--canvas image-tool-param-popover'

export function ImageToolParamPopover({
                                          label,
                                          trigger,
                                          children,
                                          placement = 'top',
                                          open,
                                          onOpenChange
                                      }: {
    label: string
    trigger: ReactNode
    children: ReactNode
    placement?: TooltipPlacement
    open?: boolean
    onOpenChange?: (open: boolean) => void
}) {
    return (
        <CanvasPopover
            open={open}
            onOpenChange={onOpenChange}
            trigger="click"
            placement={placement}
            arrow={false}
            destroyOnHidden={false}
            getPopupContainer={(node) => node.closest('.canvas') ?? document.body}
            classNames={{root: PARAM_POPOVER_CLASS}}
            content={(
                <div className="image-tool-param-panel" role="group" aria-label={label}>
                    <div className="image-tool-param-panel__row">
                        <span className="image-tool-param-panel__label">{label}</span>
                        <div className="image-tool-param-panel__control">{children}</div>
                    </div>
                </div>
            )}
        >
            <span className="image-tool-param-popover__trigger">{trigger}</span>
        </CanvasPopover>
    )
}
