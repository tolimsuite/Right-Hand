'use client'

import {useTranslation} from '@/locales'
import {Modal} from 'antd'
import type {ReactNode} from 'react'
import {ThemeProvider} from '@/styles/antd-style'

interface GlobalSettingStyleDialogProps {
    open: boolean
    onOpenChange: (open: boolean) => void
    children: ReactNode
}

export function GlobalSettingStyleDialog({
                                             open,
                                             onOpenChange,
                                             children
                                         }: GlobalSettingStyleDialogProps) {
    const translate = useTranslation()
    return (
        <ThemeProvider theme={{token: {zIndexPopupBase: 12000}}}>
            <Modal
                open={open}
                title={translate('components.steps.global.setting.global.setting.style.dialog.c4fff4d3')}
                width={840}
                footer={null}
                centered
                destroyOnHidden
                className="global-setting global-setting-style-modal"
                wrapClassName="create-flow-modal global-setting-style-modal-wrap"
                onCancel={() => onOpenChange(false)}
            >
                {children}
            </Modal>
        </ThemeProvider>
    )
}

export default GlobalSettingStyleDialog
