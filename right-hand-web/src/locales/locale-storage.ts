import type {Locale} from './types'

export const LOCALE_STORAGE_KEY = 'right_hand:locale'

export function isSupportedLocale(value: string | null): value is Locale {
    return value === 'zh-CN' || value === 'en-US'
}

export function readStoredLocale(): Locale | null {
    if (typeof window === 'undefined') return null
    try {
        const value = window.localStorage.getItem(LOCALE_STORAGE_KEY)
        return isSupportedLocale(value) ? value : null
    } catch {
        return null
    }
}

export function persistLocale(locale: Locale): void {
    if (typeof window === 'undefined') return
    try {
        window.localStorage.setItem(LOCALE_STORAGE_KEY, locale)
    } catch {
        return
    }
}

export function applyDocumentLang(locale: Locale): void {
    if (typeof document !== 'undefined') {
        document.documentElement.lang = locale
    }
}
