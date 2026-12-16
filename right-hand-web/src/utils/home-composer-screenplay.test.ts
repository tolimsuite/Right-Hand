import {afterEach, describe, expect, it} from 'vitest'
import {i18n} from '@/locales'
import {readHomeScreenplayFile} from './home-composer-screenplay'

const limits = {movieMaxChars: 100_000, seriesMaxChars: 100_000, episodeMaxChars: 100_000}

function scriptFile(content: string): File {
    return new File([content], 'script.txt', {type: 'text/plain'})
}

afterEach(async () => {
    await i18n.setLocale('zh-CN')
})

describe('home screenplay heading localization', () => {
    it('recognizes and normalizes English episode headings', async () => {
        await i18n.setLocale('en-US')
        const result = await readHomeScreenplayFile(
            scriptFile('Episode 1: Arrival\nBody\nEpisode 2: Return\nBody'),
            limits
        )
        expect(result.kind).toBe('series-script')
        expect(result.text).toContain('Episode 1: Arrival')
        expect(result.text).toContain('Episode 2: Return')
    })

    it('keeps Chinese episode heading behavior', async () => {
        const result = await readHomeScreenplayFile(scriptFile('第一集：开场\n正文\n第二集：继续\n正文'), limits)
        expect(result.kind).toBe('series-script')
        expect(result.text).toContain('第一集：开场')
    })
})
