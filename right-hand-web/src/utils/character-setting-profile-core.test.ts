import {afterEach, describe, expect, it} from 'vitest'
import {i18n} from '@/locales'
import {
    CHARACTER_SETTING_SECTION,
    parseCharacterBasicsSection,
    parseCharacterDisplayName,
    parsePropDisplayName,
    parseSceneCrowdSection,
    parseSceneDisplayName,
    splitSettingHtmlBySectionTitles
} from './character-setting-profile-core'

afterEach(async () => {
    await i18n.setLocale('zh-CN')
})

describe('character setting localization', () => {
    it('parses bilingual section titles and basic fields', async () => {
        await i18n.setLocale('en-US')
        const sections = splitSettingHtmlBySectionTitles('<p><strong>Character introduction</strong></p><p>Brave</p>')
        expect(sections[CHARACTER_SETTING_SECTION.introduction]).toBe('Brave')
        expect(parseCharacterBasicsSection('Gender: Female\nAge range: 20-30')).toMatchObject({
            gender: 'Female',
            ageRange: '20-30'
        })
        expect(parseSceneCrowdSection('Crowd present: Families')).toEqual({hasCrowd: 1, crowdDescription: 'Families'})
        expect(parseCharacterDisplayName('Character 1: Alice')).toBe('Alice')
        expect(parseSceneDisplayName('Scene 2: Park')).toBe('Park')
        expect(parsePropDisplayName('Prop: Lantern')).toBe('Lantern')
    })
})
