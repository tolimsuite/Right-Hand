import {afterEach, describe, expect, it} from 'vitest'
import {i18n} from '@/locales'
import {sanitizeBrowserDiagnostic} from './error-diagnostics'

afterEach(async () => {
    await i18n.setLocale('zh-CN')
})

describe('browser diagnostic sanitization localization', () => {
    it('uses English redaction markers in English mode', async () => {
        await i18n.setLocale('en-US')

        expect(sanitizeBrowserDiagnostic('Authorization: Bearer secret')).toBe('Authorization: [Filtered]')
        expect(sanitizeBrowserDiagnostic('password=secret')).toBe('password=[Filtered]')
        expect(sanitizeBrowserDiagnostic('data:image/png;base64,AAAA')).toBe('[Inline media not captured]')
        expect(decodeURIComponent(String(sanitizeBrowserDiagnostic('https://example.com/?token=secret')))).toBe(
            'https://example.com/?token=[Filtered]'
        )
    })

    it('keeps Chinese redaction markers in Chinese mode', () => {
        expect(sanitizeBrowserDiagnostic('Authorization: Bearer secret')).toBe('Authorization: [已过滤]')
        expect(sanitizeBrowserDiagnostic('data:image/png;base64,AAAA')).toBe('[媒体内容未采集]')
    })
})
