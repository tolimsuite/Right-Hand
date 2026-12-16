'use client'

import {ConfigProvider} from 'antd'
import type {ReactNode} from 'react'
import './studio-workspace-modal-styles'

export function StudioWorkspaceModalProvider({
    children,
    rootClassName = ''
}: {
    children: ReactNode
    rootClassName?: string
}) {
    return (
        <ConfigProvider
            modal={{
                centered: true,
                classNames: {
                    root: `canvas-workspace-modal ${rootClassName}`.trim(),
                    container: 'canvas-workspace-modal__container',
                    header: 'canvas-workspace-modal__header',
                    title: 'canvas-workspace-modal__title',
                    close: 'canvas-workspace-modal__close',
                    body: 'canvas-workspace-modal__body',
                    footer: 'canvas-workspace-modal__footer'
                }
            }}
        >
            {children}
        </ConfigProvider>
    )
}
