import {afterEach, describe, expect, it, vi} from 'vitest'
import {getAntdLocale} from './antd'
import {createI18n} from './i18n'
import {
    applyDocumentLang,
    isSupportedLocale,
    LOCALE_STORAGE_KEY,
    persistLocale,
    readStoredLocale
} from './locale-storage'

const messages = {
    'zh-CN': {
        hello: '你好，{name}',
        fallback: '中文回退'
    },
    'en-US': {
        hello: 'Hello, {name}'
    }
}

afterEach(() => {
    window.localStorage.clear()
    document.documentElement.lang = ''
    vi.restoreAllMocks()
})

describe('i18n', () => {
    it('translates interpolated messages and notifies locale listeners', async () => {
        const i18n = createI18n({
            defaultLocale: 'zh-CN',
            fallbackLocale: 'en-US',
            messages
        })
        const listener = vi.fn()
        const unsubscribe = i18n.onLocaleChange(listener)

        expect(i18n.t('hello', {name: 'Ada'})).toBe('你好，Ada')

        await i18n.setLocale('en-US')

        expect(i18n.locale).toBe('en-US')
        expect(i18n.t('hello', {name: 'Ada'})).toBe('Hello, Ada')
        expect(listener).toHaveBeenCalledWith('en-US')

        unsubscribe()
        await i18n.setLocale('zh-CN')
        expect(listener).toHaveBeenCalledTimes(1)
    })

    it('falls back to the fallback locale and returns missing keys unchanged', async () => {
        const i18n = createI18n({
            defaultLocale: 'zh-CN',
            fallbackLocale: 'zh-CN',
            messages
        })

        await i18n.setLocale('en-US')

        expect(i18n.t('fallback')).toBe('中文回退')
        expect(i18n.t('missing')).toBe('missing')
        expect(i18n.has('hello')).toBe(true)
        expect(i18n.has('fallback')).toBe(false)
    })

    it('formats numbers and dates with the active locale', async () => {
        const i18n = createI18n({
            defaultLocale: 'zh-CN',
            fallbackLocale: 'en-US',
            messages
        })

        expect(i18n.formatNumber(1234.5)).toBe('1,234.5')

        await i18n.setLocale('en-US')

        expect(
            i18n.formatDate('2026-02-03T00:00:00Z', {
                year: 'numeric',
                month: '2-digit',
                day: '2-digit',
                timeZone: 'UTC'
            })
        ).toBe('02/03/2026')
    })

    it('maps supported locales to Ant Design locales', () => {
        expect(getAntdLocale('zh-CN').locale).toBe('zh-cn')
        expect(getAntdLocale('en-US').locale).toBe('en')
    })
})

describe('locale storage', () => {
    it('persists, reads, validates, and applies a locale', () => {
        expect(readStoredLocale()).toBeNull()

        persistLocale('en-US')
        applyDocumentLang('en-US')

        expect(window.localStorage.getItem(LOCALE_STORAGE_KEY)).toBe('en-US')
        expect(readStoredLocale()).toBe('en-US')
        expect(document.documentElement.lang).toBe('en-US')
        expect(isSupportedLocale('fr-FR')).toBe(false)
    })

    it('ignores unsupported and inaccessible stored values', () => {
        window.localStorage.setItem(LOCALE_STORAGE_KEY, 'fr-FR')

        expect(readStoredLocale()).toBeNull()

        vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
            throw new DOMException('Blocked', 'SecurityError')
        })

        expect(readStoredLocale()).toBeNull()
    })
})
