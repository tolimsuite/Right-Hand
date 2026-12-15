import {describe, expect, it} from 'vitest'
import {
    consumeLocalStudioPrompt,
    LOCAL_STUDIO_PROMPT_MAX_AGE_MS,
    LOCAL_STUDIO_PROMPT_STORAGE_KEY,
    localStudioPromptNode,
    studioNodeTitle,
    writeLocalStudioPrompt
} from './local-prompt'

function createStorage(): Storage {
    const values = new Map<string, string>()
    return {
        get length() {
            return values.size
        },
        clear: () => values.clear(),
        getItem: (key) => values.get(key) ?? null,
        key: (index) => Array.from(values.keys())[index] ?? null,
        removeItem: (key) => {
            values.delete(key)
        },
        setItem: (key, value) => {
            values.set(key, String(value))
        }
    }
}

describe('local studio prompt handoff', () => {
    it('stores a trimmed prompt and consumes it once', () => {
        const storage = createStorage()
        writeLocalStudioPrompt(storage, '  雨夜天台推镜  ', 1000)
        expect(consumeLocalStudioPrompt(storage, 2000)).toBe('雨夜天台推镜')
        expect(consumeLocalStudioPrompt(storage, 2000)).toBeNull()
    })

    it('rejects an empty prompt', () => {
        const storage = createStorage()
        expect(() => writeLocalStudioPrompt(storage, '   ')).toThrow('创作提示词不能为空')
        expect(storage.getItem(LOCAL_STUDIO_PROMPT_STORAGE_KEY)).toBeNull()
    })

    it('drops expired and malformed payloads', () => {
        const storage = createStorage()
        writeLocalStudioPrompt(storage, '续写故事', 1000)
        expect(consumeLocalStudioPrompt(storage, 1000 + LOCAL_STUDIO_PROMPT_MAX_AGE_MS + 1)).toBeNull()
        storage.setItem(LOCAL_STUDIO_PROMPT_STORAGE_KEY, 'not-json')
        expect(consumeLocalStudioPrompt(storage, 1000)).toBeNull()
    })
})

describe('localStudioPromptNode', () => {
    it('builds a text node with the prompt as document content', () => {
        expect(localStudioPromptNode('雨夜霓虹街景\n第二行')).toEqual({
            kind: 'text',
            options: {
                title: '雨夜霓虹街景',
                prompt: '雨夜霓虹街景\n第二行',
                mediaKind: 'text',
                documentContent: '雨夜霓虹街景\n第二行'
            }
        })
    })

    it('truncates long titles to 24 characters', () => {
        const long = '一二三四五六七八九十一二三四五六七八九十一二三四五六七八九十'
        expect(studioNodeTitle(long)).toBe('一二三四五六七八九十一二三四五六七八九十一二三四…')
    })

    it('rejects a blank prompt', () => {
        expect(() => studioNodeTitle('  \n ')).toThrow('创作提示词不能为空')
    })
})
