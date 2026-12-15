'use client'

import type {ThemeConfig} from 'antd'
import {createContext, type ReactNode, useContext} from 'react'
import {ThemeProvider} from '@/styles/antd-style'
import type {V10ThemeId} from '@/utils/v10-theme-preference'

const GRAPHITE_THEME: ThemeConfig = {
    inherit: false,
    token: {
        fontFamily: 'inherit',
        colorPrimary: '#f1f2f4',
        colorInfo: '#90c4e5',
        colorLink: '#90c4e5',
        colorBgBase: '#0f1012',
        colorBgLayout: '#0f1012',
        colorBgContainer: '#16171a',
        colorBgElevated: '#1d1e22',
        colorText: '#f1f2f4',
        colorTextSecondary: '#a8abb3',
        colorTextLightSolid: '#0f1012',
        colorBorder: 'rgba(255, 255, 255, 0.06)',
        colorBorderSecondary: 'rgba(255, 255, 255, 0.06)',
        colorFillSecondary: 'rgba(255, 255, 255, 0.1)',
        colorFillTertiary: 'rgba(255, 255, 255, 0.06)'
    }
}

const PAPER_THEME: ThemeConfig = {
    inherit: false,
    token: {
        fontFamily: 'inherit',
        colorPrimary: '#252b31',
        colorInfo: '#1f78b4',
        colorLink: '#1f78b4',
        colorBgBase: '#f2f3f5',
        colorBgLayout: '#f2f3f5',
        colorBgContainer: '#ffffff',
        colorBgElevated: '#ffffff',
        colorText: '#252b31',
        colorTextSecondary: '#515e6a',
        colorTextLightSolid: '#ffffff',
        colorBorder: 'rgba(37, 52, 65, 0.08)',
        colorBorderSecondary: 'rgba(37, 52, 65, 0.08)',
        colorFillSecondary: 'rgba(40, 58, 72, 0.085)',
        colorFillTertiary: 'rgba(40, 58, 72, 0.055)'
    }
}

const HomeThemeContext = createContext<V10ThemeId>('graphite')

export function HomeThemeProvider({
                                      theme,
                                      children
                                  }: {
    theme: V10ThemeId
    children: ReactNode
}) {
    const definition = theme === 'paper' ? PAPER_THEME : GRAPHITE_THEME

    return (
        <HomeThemeContext.Provider value={theme}>
            <ThemeProvider appearance={theme === 'paper' ? 'light' : 'dark'} theme={definition}>
                {children}
            </ThemeProvider>
        </HomeThemeContext.Provider>
    )
}

export function useHomeTheme() {
    return useContext(HomeThemeContext)
}
