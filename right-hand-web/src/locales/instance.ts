import enUS from './en-US/en-US'
import {createI18n} from './i18n'
import {readStoredLocale} from './locale-storage'
import zhCN from './zh-CN/zh-CN'

export const i18n = createI18n({
    defaultLocale: 'zh-CN',
    fallbackLocale: 'en-US',
    initialLocale: readStoredLocale() ?? 'zh-CN',
    messages: {
        'zh-CN': zhCN,
        'en-US': enUS
    }
})
