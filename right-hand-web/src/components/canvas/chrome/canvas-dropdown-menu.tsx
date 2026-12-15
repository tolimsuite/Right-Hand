'use client'

import {CanvasPopover} from './canvas-popover'
import {type ReactNode, useContext} from 'react'
import {CanvasPopoverCloseContext} from './canvas-popover-context'
import type {PopoverProps} from 'antd'
import {CheckOutlined} from '@ant-design/icons'
import type {TooltipPlacement} from 'antd/es/tooltip'
import {CanvasTooltip} from './canvas-tooltip'
import '@/components/studio/composer/studio-canvas-dropdown-styles'

export interface CanvasDropdownItem {
    key: string
    label: ReactNode
    description?: string
    showSelectionCheck?: boolean
    icon?: ReactNode
    disabled?: boolean
    disabledHint?: string
    keepOpenOnSelect?: boolean
    renderTrigger?: (button: ReactNode) => ReactNode
    action?: { label: string; icon: ReactNode; disabled?: boolean; onClick: () => void }
}

export function CanvasDropdownMenu({
                                       items,
                                       activeKey,
                                       onSelect,
                                       ariaLabel
                                   }: {
    items: CanvasDropdownItem[]
    activeKey?: string
    onSelect: (key: string) => void
    ariaLabel?: string
}) {
    const closePopover = useContext(CanvasPopoverCloseContext)
    return (
        <div className="canvas-dropdown-menu canvas-popover-scroll" role="menu" aria-label={ariaLabel}>
            {items.map((item) => {
                const button = (
                    <button
                        type="button"
                        role="menuitem"
                        className={`canvas-dropdown-menu__item${activeKey === item.key ? ' is-active' : ''}`}
                        disabled={item.disabled}
                        aria-current={activeKey === item.key ? 'true' : undefined}
                        onClick={() => {
                            if (item.disabled) return
                            if (!item.keepOpenOnSelect) closePopover?.()
                            onSelect(item.key)
                        }}
                    >
                        {item.icon ? <i aria-hidden>{item.icon}</i> : null}
                        <span className={item.description ? 'canvas-dropdown-menu__copy' : undefined}>
              {item.description ? <strong>{item.label}</strong> : item.label}
                            {item.description ? <small>{item.description}</small> : null}
            </span>
                        {item.showSelectionCheck !== false && item.description && activeKey === item.key ?
                            <CheckOutlined className="canvas-dropdown-menu__check"/> : null}
                    </button>
                )

                const row = (
                    <span key={item.key}
                          className={`canvas-dropdown-menu__item-shell${item.action ? ' has-action' : ''}`} role="none">
            {item.renderTrigger ? item.renderTrigger(button) : button}
                        {item.action && <CanvasTooltip title={item.action.label}>
                            <button type="button" role="menuitem" className="canvas-dropdown-menu__action"
                                    aria-label={item.action.label}
                                    disabled={item.action.disabled} onClick={event => {
                                event.stopPropagation();
                                item.action?.onClick()
                            }}>{item.action.icon}</button>
                        </CanvasTooltip>}
          </span>
                )

                if (item.disabled && item.disabledHint) {
                    return (
                        <CanvasTooltip key={item.key} title={item.disabledHint} placement="right">
                            {row}
                        </CanvasTooltip>
                    )
                }

                return row
            })}
        </div>
    )
}

export const CANVAS_DROPDOWN_POPOVER_CLASS =
    'composer-popover composer-popover--canvas canvas-dropdown-popover'

export function CanvasDropdownPopover({
                                          items,
                                          activeKey,
                                          onSelect,
                                          trigger,
                                          placement = 'top',
                                          nodePlacement = false,
                                          autoAdjustOverflow = true,
                                          align,
                                          open,
                                          onOpenChange,
                                          ariaLabel,
                                          getPopupContainer
                                      }: {
    items: CanvasDropdownItem[]
    activeKey?: string
    onSelect: (key: string) => void
    trigger: ReactNode
    placement?: TooltipPlacement
    nodePlacement?: boolean
    autoAdjustOverflow?: PopoverProps['autoAdjustOverflow']
    align?: PopoverProps['align']
    open?: boolean
    onOpenChange?: (open: boolean) => void
    ariaLabel?: string
    getPopupContainer?: (triggerNode: HTMLElement) => HTMLElement
}) {
    return (
        <CanvasPopover
            open={open}
            onOpenChange={onOpenChange}
            trigger="click"
            placement={placement}
            nodePlacement={nodePlacement}
            autoAdjustOverflow={autoAdjustOverflow}
            align={align}
            arrow={false}
            destroyOnHidden={false}
            getPopupContainer={getPopupContainer ?? ((node) => node.closest<HTMLElement>('.canvas') ?? document.body)}
            classNames={{root: CANVAS_DROPDOWN_POPOVER_CLASS}}
            content={
                <CanvasDropdownMenu
                    items={items}
                    activeKey={activeKey}
                    onSelect={onSelect}
                    ariaLabel={ariaLabel}
                />
            }
        >
            <span className="canvas-dropdown-popover__trigger">{trigger}</span>
        </CanvasPopover>
    )
}
