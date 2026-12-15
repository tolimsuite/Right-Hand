'use client'

import {App, ConfigProvider} from 'antd'
import type {ReactNode} from 'react'
import {getAntdLocale, useClientLocaleSync, useLocale} from '@/locales'
import {rightHandBrand, StyleProvider, ThemeProvider} from './antd-style'
import {GlobalStyleHost} from './global-style-registry'

function AppLocaleProvider({children}: { children: ReactNode }) {
    useClientLocaleSync()
    const locale = useLocale()

    return (
        <ConfigProvider locale={getAntdLocale(locale)}>
            <App>{children}</App>
        </ConfigProvider>
    )
}

export function AppThemeProvider({children}: { children: ReactNode }) {
    return (
        <StyleProvider>
            <ThemeProvider
                defaultThemeMode="auto"
                theme={{
                    token: {
                        colorPrimary: rightHandBrand.rightHandBrandBlue,
                        colorInfo: rightHandBrand.rightHandBrandBlue,
                        colorLink: rightHandBrand.rightHandBrandBlue
                    }
                }}
            >
                <GlobalStyleHost/>
                <AppLocaleProvider>{children}</AppLocaleProvider>
            </ThemeProvider>
        </StyleProvider>
    )
}
