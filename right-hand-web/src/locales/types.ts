export const supportedLocales = ['zh-CN', 'en-US'] as const

export type Locale = (typeof supportedLocales)[number]
export type MessageParams = Record<string, string | number | boolean | null | undefined>
export type Messages = Record<string, string>
export type MissingKeyHandler = (key: string, locale: Locale) => string

export interface I18nOptions {
    defaultLocale: Locale
    fallbackLocale: Locale
    initialLocale?: Locale
    messages: Record<Locale, Messages>
    missingKey?: MissingKeyHandler
}
