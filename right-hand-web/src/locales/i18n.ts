import type {I18nOptions, Locale, MessageParams, Messages, MissingKeyHandler} from './types'

const PLACEHOLDER = /\{([^{}]+)\}/g

function interpolate(template: string, params?: MessageParams): string {
    if (!params) return template
    return template.replace(PLACEHOLDER, (match, name: string) => {
        const value = params[name]
        return value === null || value === undefined ? match : String(value)
    })
}

function formatDateValue(
    locale: Locale,
    value: Date | number | string | null | undefined,
    options?: Intl.DateTimeFormatOptions
): string {
    if (value === null || value === undefined || value === '') return '—'
    const date = typeof value === 'string' ? new Date(value) : new Date(value)
    if (Number.isNaN(date.getTime())) return typeof value === 'string' ? value : '—'
    return new Intl.DateTimeFormat(locale, options).format(date)
}

export class I18n {
    private readonly fallbackLocale: Locale
    private readonly missingKey: MissingKeyHandler
    private readonly messages: Record<Locale, Messages>
    private readonly listeners = new Set<(locale: Locale) => void>()
    private currentLocale: Locale

    constructor(options: I18nOptions) {
        this.fallbackLocale = options.fallbackLocale
        this.currentLocale = options.initialLocale ?? options.defaultLocale
        this.messages = options.messages
        this.missingKey = options.missingKey ?? ((key) => key)
    }

    get locale(): Locale {
        return this.currentLocale
    }

    get availableLocales(): Locale[] {
        return Object.keys(this.messages) as Locale[]
    }

    async setLocale(locale: Locale): Promise<void> {
        if (this.currentLocale === locale) return
        this.currentLocale = locale
        for (const listener of this.listeners) listener(locale)
    }

    t(key: string, params?: MessageParams): string {
        return interpolate(this.resolve(key), params)
    }

    has(key: string, locale = this.currentLocale): boolean {
        return this.messages[locale][key] !== undefined
    }

    formatNumber(value: number, options?: Intl.NumberFormatOptions): string {
        return new Intl.NumberFormat(this.currentLocale, options).format(value)
    }

    formatDate(
        value: Date | number | string | null | undefined,
        options?: Intl.DateTimeFormatOptions
    ): string {
        return formatDateValue(this.currentLocale, value, options)
    }

    onLocaleChange(listener: (locale: Locale) => void): () => void {
        this.listeners.add(listener)
        return () => {
            this.listeners.delete(listener)
        }
    }

    private resolve(key: string): string {
        const current = this.messages[this.currentLocale][key]
        if (current !== undefined) return current
        const fallback = this.messages[this.fallbackLocale][key]
        if (fallback !== undefined) return fallback
        return this.missingKey(key, this.currentLocale)
    }
}

export function createI18n(options: I18nOptions): I18n {
    return new I18n(options)
}
