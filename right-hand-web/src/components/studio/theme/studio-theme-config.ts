import type {ThemeConfig} from 'antd'
import type {StudioFreeTheme} from '@/utils/studio/free-theme'

const OPAL_THEME: ThemeConfig = {
    inherit: false,
    token: {
        fontFamily: 'inherit',
        colorPrimary: '#3758b5',
        colorInfo: '#3758b5',
        colorLink: '#3758b5',
        colorBgBase: '#e9edf4',
        colorBgLayout: '#e9edf4',
        colorBgContainer: '#f7f9fc',
        colorBgElevated: 'rgba(248, 250, 255, 0.86)',
        colorBgSpotlight: '#eef2f8',
        colorText: '#152033',
        colorTextSecondary: '#3a4a63',
        colorTextLightSolid: '#f7f9fc',
        colorBorder: 'rgba(77, 97, 132, 0.16)',
        colorBorderSecondary: 'rgba(77, 97, 132, 0.16)',
        colorFillSecondary: 'rgba(60, 80, 130, 0.085)',
        colorFillTertiary: 'rgba(60, 80, 130, 0.05)',
        controlItemBgHover: 'rgba(60, 80, 130, 0.085)',
        controlItemBgActive: 'rgba(139, 170, 239, 0.2)',
        borderRadius: 9,
        borderRadiusLG: 18
    },
    components: {
        Tooltip: {colorTextLightSolid: '#152033'},
        Message: {zIndexPopup: 20000},
        Notification: {zIndexPopup: 20000}
    }
}

const SOFT_MIST_THEME: ThemeConfig = {
    inherit: false,
    token: {
        fontFamily: 'inherit',
        colorPrimary: '#e8eaed',
        colorInfo: '#e8eaed',
        colorLink: '#e8eaed',
        colorBgBase: '#0c0c0c',
        colorBgLayout: '#0c0c0c',
        colorBgContainer: '#1d1f23',
        colorBgElevated: '#1d1f23',
        colorBgSpotlight: '#141518',
        colorText: '#e8eaed',
        colorTextSecondary: '#9aa0a8',
        colorTextLightSolid: '#16181b',
        colorBorder: 'rgba(255, 255, 255, 0.06)',
        colorBorderSecondary: 'rgba(255, 255, 255, 0.06)',
        colorFillSecondary: 'rgba(255, 255, 255, 0.045)',
        colorFillTertiary: 'rgba(255, 255, 255, 0.035)',
        controlItemBgHover: 'rgba(255, 255, 255, 0.045)',
        controlItemBgActive: 'rgba(255, 255, 255, 0.095)',
        borderRadius: 9,
        borderRadiusLG: 20
    },
    components: {
        Tooltip: {
            colorTextLightSolid: '#e8eaed',
            colorBgSpotlight: '#1d1f23'
        },
        Modal: {
            contentBg: '#1b1c20',
            headerBg: 'transparent',
            footerBg: 'transparent'
        },
        Popover: {colorBgElevated: '#1d1f23'},
        Input: {
            activeBg: '#141518',
            hoverBg: '#141518'
        },
        Button: {
            defaultBg: 'rgba(255, 255, 255, 0.035)',
            defaultBorderColor: 'transparent',
            defaultColor: '#c3c8cf'
        },
        Message: {zIndexPopup: 20000},
        Notification: {zIndexPopup: 20000}
    }
}

export function studioThemeConfig(theme: StudioFreeTheme, motion: boolean): ThemeConfig {
    const definition = theme === 'opal' ? OPAL_THEME : SOFT_MIST_THEME
    return {
        ...definition,
        token: {
            ...definition.token,
            motion
        }
    }
}
