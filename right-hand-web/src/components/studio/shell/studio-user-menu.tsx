'use client'

import {useI18n, useTranslation} from '@/locales'
import {StarFilled} from '@ant-design/icons'
import {useState} from 'react'
import {CanvasPopover as StudioCanvasPopover} from '@/components/canvas/chrome/canvas-popover'
import {LOCAL_STUDIO_CREDITS, StudioCreditMenuPanel} from './studio-credit-menu-panel'
import './studio-user-menu-styles'

export function StudioCreditMenu() {
    const i18n = useI18n()
    const translate = useTranslation()
    const [open, setOpen] = useState(false)

    return (
        <StudioCanvasPopover
            open={open}
            onOpenChange={setOpen}
            trigger="click"
            placement="bottomRight"
            arrow={false}
            content={<StudioCreditMenuPanel balance={LOCAL_STUDIO_CREDITS} />}
            classNames={{root: 'studio-user-menu-popover'}}
        >
            <button
                type="button"
                className="studio-credit-menu__trigger"
                aria-label={translate('components.studio.shell.studio.user.menu.53e2437f', {
                    p0: LOCAL_STUDIO_CREDITS ?? ''
                })}
                aria-haspopup="dialog"
                aria-expanded={open}
            >
                <StarFilled className="studio-credit-menu__trigger-icon" aria-hidden />
                <span>{i18n.formatNumber(LOCAL_STUDIO_CREDITS)}</span>
            </button>
        </StudioCanvasPopover>
    )
}
