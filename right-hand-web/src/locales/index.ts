import {i18n} from './instance'
import type {MessageParams} from './types'

export {getAntdLocale} from './antd'
export {createI18n, I18n} from './i18n'
export {
    applyDocumentLang,
    LOCALE_STORAGE_KEY,
    persistLocale,
    readStoredLocale
} from './locale-storage'
export {
    I18nProvider,
    useClientLocaleSync,
    useI18n,
    useLocale,
    useLocaleSwitcher,
    useTranslation
} from './react'
export {i18n}
export {supportedLocales} from './types'
export type {Locale, MessageParams, Messages, MissingKeyHandler} from './types'

export function translate(key: string, params?: MessageParams): string {
    return i18n.t(key, params)
}
