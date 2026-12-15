import type {Locale as AntdLocale} from 'antd/es/locale'
import enUS from 'antd/locale/en_US'
import zhCN from 'antd/locale/zh_CN'
import type {Locale} from './types'

const antdLocales: Record<Locale, AntdLocale> = {
    'en-US': enUS,
    'zh-CN': zhCN
}

export function getAntdLocale(locale: Locale): AntdLocale {
    return antdLocales[locale]
}
