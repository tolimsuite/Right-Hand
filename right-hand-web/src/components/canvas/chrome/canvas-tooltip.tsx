'use client'

import {isValidElement, type ReactElement, type ReactNode} from 'react'
import {Tooltip, type TooltipProps} from 'antd'

export interface CanvasTooltipProps extends TooltipProps {
    anchorToChild?: boolean
}

const focusTiming = {focusDelay: 0.001, blurDelay: 0.001}

const popupContainer = (trigger: HTMLElement) =>
    trigger.closest<HTMLElement>('.canvas') ?? document.body

function wrapTrigger(children: ReactNode): ReactElement {
    if (
        isValidElement(children) &&
        typeof children.type === 'string' &&
        children.type === 'span'
    ) {
        return children as ReactElement
    }
    return <span className="canvas-tooltip-trigger">{children}</span>
}

export function CanvasTooltip({
                                  children,
                                  anchorToChild = false,
                                  classNames,
                                  rootClassName,
                                  mouseEnterDelay = 0.12,
                                  mouseLeaveDelay = 0.08,
                                  arrow = false,
                                  placement = 'bottom',
                                  getPopupContainer = popupContainer,
                                  ...props
                              }: CanvasTooltipProps) {
    const mergedRootClassName = [
        'canvas-tooltip',
        rootClassName
    ].filter(Boolean).join(' ')

    return (
        <Tooltip
            {...props}
            {...focusTiming}
            mouseEnterDelay={mouseEnterDelay}
            mouseLeaveDelay={mouseLeaveDelay}
            arrow={arrow}
            placement={placement}
            getPopupContainer={getPopupContainer}
            classNames={classNames}
            rootClassName={mergedRootClassName}
        >
            {anchorToChild && isValidElement(children) ? children : wrapTrigger(children)}
        </Tooltip>
    )
}

export default CanvasTooltip
