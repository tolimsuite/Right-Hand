'use client'

import {useTranslation} from '@/locales'
import {useState} from 'react'
import {DownOutlined} from '@ant-design/icons'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from "@/components/canvas/chrome/canvas-dropdown-menu"
import {CanvasTooltip as StudioCanvasTooltip} from "@/components/canvas/chrome/canvas-tooltip"
import {getComposerPopupContainer as getStudioComposerPopupContainer} from "@/utils/studio/composer-popup-container"

export function StudioCanvasAssistantSelect({label, value, options, disabled, loading, onChange}: {
    label: string; value?: string; options: { value: string; label: string }[]
    disabled?: boolean; loading?: boolean; onChange: (value: string) => void
}) {
    const translate = useTranslation()
    const [open, setOpen] = useState(false)
    const display = options.find((item) => item.value === value)?.label || label
    const reason = loading ? translate('components.studio.shell.studio.canvas.assistant.select.2259703e') : !options.length ? translate('components.studio.shell.studio.canvas.assistant.select.6f8eb721') : disabled ? translate('components.studio.shell.studio.canvas.assistant.select.38d83e27') : display
    return <StudioCanvasDropdownPopover items={options.map((item) => ({key: item.value, label: item.label}))}
                                        activeKey={value}
                                        onSelect={onChange} open={open && !disabled && !loading && !!options.length}
                                        onOpenChange={setOpen}
                                        ariaLabel={label} placement="bottomLeft"
                                        getPopupContainer={getStudioComposerPopupContainer}
                                        trigger={<StudioCanvasTooltip title={reason} open={open ? false : undefined}>
                                            <button type="button"
                                                    className="flex min-h-9 max-w-full items-center gap-2 rounded-lg border border-[var(--studio-ui-border,rgba(255,255,255,0.15))] px-3 text-xs"
                                                    disabled={disabled || loading || !options.length}
                                                    aria-label={translate('components.studio.shell.studio.canvas.assistant.select.3b1c7a44', {
                                                        p0: label,
                                                        p1: display
                                                    })} aria-haspopup="menu" aria-expanded={open}>
                                                <span
                                                    className="max-w-44 truncate">{loading ? translate('components.studio.shell.studio.canvas.assistant.select.516a6870') : display}</span><DownOutlined/>
                                            </button>
                                        </StudioCanvasTooltip>}/>
}
