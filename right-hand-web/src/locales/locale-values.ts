import enUS from './en-US/en-US'
import zhCN from './zh-CN/zh-CN'
import type {Locale} from './types'

const dictionaries: Record<Locale, Record<string, string>> = {
    'zh-CN': zhCN as Record<string, string>,
    'en-US': enUS as Record<string, string>
}

export function localeMessage(locale: Locale, key: string): string {
    return dictionaries[locale][key] ?? key
}

export function localeMessageValues(key: string): string[] {
    return Array.from(
        new Set(
            [dictionaries['zh-CN'][key], dictionaries['en-US'][key]].filter((value): value is string => Boolean(value))
        )
    )
}
