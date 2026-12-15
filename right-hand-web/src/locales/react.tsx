import type {ReactNode} from 'react'
import {createContext, useCallback, useContext, useEffect, useSyncExternalStore} from 'react'
import type {I18n} from './i18n'
import {i18n as defaultI18n} from './instance'
import {applyDocumentLang, persistLocale, readStoredLocale} from './locale-storage'
import type {Locale, MessageParams} from './types'

const I18nContext = createContext<I18n>(defaultI18n)

export function I18nProvider({
                                 children,
                                 i18n
                             }: Readonly<{ children: ReactNode; i18n: I18n }>) {
    return <I18nContext.Provider value={i18n}>{children}</I18nContext.Provider>
}

export function useI18n(): I18n {
    return useContext(I18nContext)
}

export function useLocale(): Locale {
    const i18n = useI18n()
    const subscribe = useCallback(
        (listener: () => void) => i18n.onLocaleChange(listener),
        [i18n]
    )
    return useSyncExternalStore(
        subscribe,
        () => i18n.locale,
        () => i18n.locale
    )
}

export function useTranslation(): (key: string, params?: MessageParams) => string {
    const i18n = useI18n()
    const locale = useLocale()
    return useCallback(
        (key: string, params?: MessageParams) => i18n.t(key, params),
        [i18n, locale]
    )
}

export function useLocaleSwitcher(): (locale: Locale) => Promise<void> {
    const i18n = useI18n()
    return useCallback(
        async (locale: Locale) => {
            persistLocale(locale)
            applyDocumentLang(locale)
            await i18n.setLocale(locale)
        },
        [i18n]
    )
}

export function useClientLocaleSync(): void {
    const i18n = useI18n()

    useEffect(() => {
        const stored = readStoredLocale()
        const target = stored ?? i18n.locale
        applyDocumentLang(target)
        if (target === i18n.locale) return
        void i18n.setLocale(target)
    }, [i18n])
}
