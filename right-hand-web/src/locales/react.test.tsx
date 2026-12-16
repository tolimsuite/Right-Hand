import {act} from 'react'
import {createRoot} from 'react-dom/client'
import {describe, expect, it} from 'vitest'
import {createI18n} from './i18n'
import {I18nProvider, useLocale, useLocaleSwitcher, useTranslation} from './react'

let capturedTranslate: ((key: string) => string) | undefined

function LocaleProbe() {
    const translate = useTranslation()
    const locale = useLocale()
    const switchLocale = useLocaleSwitcher()
    capturedTranslate = translate

    return (
        <button type="button" onClick={() => void switchLocale('en-US')}>
            {locale}:{translate('message')}
        </button>
    )
}

describe('i18n react bindings', () => {
    it('re-renders consumers and persists the selected locale', async () => {
        const i18n = createI18n({
            defaultLocale: 'zh-CN',
            fallbackLocale: 'en-US',
            messages: {
                'zh-CN': {message: '你好'},
                'en-US': {message: 'Hello'}
            }
        })
        const container = document.createElement('div')
        const root = createRoot(container)

        await act(async () => {
            root.render(
                <I18nProvider i18n={i18n}>
                    <LocaleProbe />
                </I18nProvider>
            )
        })

        expect(container.textContent).toBe('zh-CN:你好')
        const translateFromInitialRender = capturedTranslate

        await act(async () => {
            container.querySelector('button')?.click()
        })

        expect(container.textContent).toBe('en-US:Hello')
        expect(translateFromInitialRender?.('message')).toBe('Hello')
        expect(window.localStorage.getItem('right_hand:locale')).toBe('en-US')
        expect(document.documentElement.lang).toBe('en-US')

        await act(async () => root.unmount())
    })
})
