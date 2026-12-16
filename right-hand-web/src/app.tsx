import type {ReactNode} from 'react'
import {LocaleSwitch} from '@/components/app/locale-switch'
import {i18n, I18nProvider} from '@/locales'
import {AppThemeProvider} from '@/styles/theme-provider'
import './styles/application-styles'
import './styles/global-styles'

export function rootContainer(container: ReactNode) {
    return (
        <I18nProvider i18n={i18n}>
            <AppThemeProvider>
                {container}
                <LocaleSwitch />
            </AppThemeProvider>
        </I18nProvider>
    )
}
