'use client'

import {useState} from 'react'
import {CanvasDropdownPopover} from '../../chrome/canvas-dropdown-menu'
import {StudioComposerChip} from '@/components/studio/composer/studio-composer-chip'

export function ImageExpandParamSelect({
    value,
    options,
    onChange,
    ariaLabel
}: {
    value: string
    options: Array<{value: string; label: string}>
    onChange: (value: string) => void
    ariaLabel: string
}) {
    const [open, setOpen] = useState(false)
    const label = options.find((item) => item.value === value)?.label || value
    return (
        <CanvasDropdownPopover
            open={open}
            onOpenChange={setOpen}
            placement="top"
            ariaLabel={ariaLabel}
            activeKey={value}
            items={options.map((item) => ({key: item.value, label: item.label}))}
            onSelect={onChange}
            trigger={<StudioComposerChip label={label} active={open} />}
        />
    )
}
