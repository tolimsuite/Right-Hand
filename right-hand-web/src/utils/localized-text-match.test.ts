import {afterEach, describe, expect, it} from 'vitest'
import {i18n} from '@/locales'
import {
    equalsLocalizedText,
    includesLocalizedText,
    matchLocalizedPattern,
    matchesLocalizedPattern,
    replaceLocalizedPattern
} from './localized-text-match'

afterEach(async () => {
    await i18n.setLocale('zh-CN')
})

describe('localized text matching', () => {
    it('matches Chinese and English keyword patterns in both locales', () => {
        expect(
            matchesLocalizedPattern(
                '模型不支持视频',
                'components.utils.match.canvas_composer_input_feedback.unsupported_video'
            )
        ).toBe(true)
        expect(
            matchesLocalizedPattern(
                'The model does not support video',
                'components.utils.match.canvas_composer_input_feedback.unsupported_video',
                'i'
            )
        ).toBe(true)
        expect(
            includesLocalizedText(
                '任务仍在后台执行',
                'components.utils.task.sse.silent.disconnect.background_execution'
            )
        ).toBe(true)
        expect(equalsLocalizedText('任务已取消', 'components.utils.task.sse.silent.disconnect.task_canceled')).toBe(
            true
        )
    })

    it('extracts and replaces captured text with localized patterns', () => {
        expect(matchLocalizedPattern('预计 30 秒', 'components.utils.match.previz.seconds')?.[1]).toBe('30')
        expect(matchLocalizedPattern('about 45 seconds', 'components.utils.match.previz.seconds', 'i')?.[1]).toBe('45')
        expect(
            replaceLocalizedPattern('100 积分', 'components.utils.match.billing_quote.amount_replace', '99', 'i')
        ).toBe('99 积分')
        expect(
            replaceLocalizedPattern('100 credits', 'components.utils.match.billing_quote.amount_replace', '99', 'i')
        ).toBe('99 credits')
    })
})
