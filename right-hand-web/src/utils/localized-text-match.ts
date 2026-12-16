import {localeMessageValues} from '@/locales/locale-values'

export function includesLocalizedText(value: unknown, key: string): boolean {
    const text = String(value ?? '').toLowerCase()
    return localeMessageValues(key).some((term) => term.trim() !== '' && text.includes(term.toLowerCase()))
}

export function equalsLocalizedText(value: unknown, key: string): boolean {
    const text = String(value ?? '')
        .trim()
        .toLowerCase()
    return localeMessageValues(key).some((term) => text === term.trim().toLowerCase())
}

export function matchesLocalizedPattern(value: unknown, key: string, flags = ''): boolean {
    const text = String(value ?? '')
    return localeMessageValues(key).some((pattern) => new RegExp(pattern, flags).test(text))
}

export function matchLocalizedPattern(value: unknown, key: string, flags = ''): RegExpExecArray | null {
    const text = String(value ?? '')
    for (const pattern of localeMessageValues(key)) {
        const match = new RegExp(pattern, flags).exec(text)
        if (match) return match
    }
    return null
}

export function replaceLocalizedPattern(
    value: string,
    key: string,
    replacement: string | ((substring: string, ...args: string[]) => string),
    flags = 'i'
): string {
    const text = String(value ?? '')
    for (const pattern of localeMessageValues(key)) {
        const next = text.replace(
            new RegExp(pattern, flags),
            replacement as (substring: string, ...args: string[]) => string
        )
        if (next !== text) return next
    }
    return text
}

export function localizedPattern(key: string, flags = ''): RegExp {
    const patterns = localeMessageValues(key)
    return new RegExp(patterns.map((pattern) => `(?:${pattern})`).join('|'), flags)
}
