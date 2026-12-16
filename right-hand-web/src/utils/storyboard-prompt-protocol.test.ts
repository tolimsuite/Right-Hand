import {afterEach, describe, expect, it} from 'vitest'
import {i18n} from '@/locales'
import {parseApiAudioPlaceholders} from './storyboard-prompt-audio-ref'
import {
    formatAssetApiPlaceholder,
    formatAudioApiPlaceholder,
    parseApiImagePlaceholders
} from './storyboard-prompt-asset-core'
import {plainHasImageLabeledParamFields} from './storyboard-prompt-param-ref'

afterEach(async () => {
    await i18n.setLocale('zh-CN')
})

describe('bilingual prompt placeholders', () => {
    it('formats localized placeholders and still parses legacy Chinese ones', async () => {
        await i18n.setLocale('en-US')
        expect(formatAssetApiPlaceholder(1, 'Dog')).toBe('@image1[Dog]')
        expect(formatAudioApiPlaceholder(1, 'Voice')).toBe('@audio1[Audio-Voice]')
        expect(parseApiImagePlaceholders('@图片1[狗] @image2[Cat]').map((item) => item.name)).toEqual(['狗', 'Cat'])
        expect(parseApiAudioPlaceholders('@音频1[音频-旁白] @audio2[Audio-Voice]').length).toBe(2)
    })

    it('recognizes English labeled prompt parameters', () => {
        expect(plainHasImageLabeledParamFields('Composition: rule of thirds')).toBe(true)
        expect(plainHasImageLabeledParamFields('Shot size: Close-up')).toBe(true)
    })
})
