import {describe, expect, it} from 'vitest'
import {readHomeSidebarCanvases, readHomeSidebarConversations} from './home-sidebar-history'

function createStorage(values: Record<string, string> = {}): Storage {
    const map = new Map(Object.entries(values))
    return {
        get length() {
            return map.size
        },
        clear: () => map.clear(),
        getItem: (key) => map.get(key) ?? null,
        key: (index) => Array.from(map.keys())[index] ?? null,
        removeItem: (key) => {
            map.delete(key)
        },
        setItem: (key, value) => {
            map.set(key, String(value))
        }
    }
}

describe('readHomeSidebarConversations', () => {
    it('returns local assistant sessions sorted by updated time', () => {
        const storage = createStorage({
            'right_hand:local_assistant:v1': JSON.stringify({
                sessions: [
                    {
                        sessionId: 'older',
                        title: '旧对话',
                        updatedAt: '2026-12-01T10:00:00.000Z',
                        moduleCode: 'UNIVERSAL'
                    },
                    {
                        sessionId: 'newer',
                        title: '  ',
                        updatedAt: '2026-12-02T10:00:00.000Z',
                        moduleCode: 'SCREENWRITER'
                    },
                    {sessionId: '', title: '忽略', updatedAt: '2026-12-03T10:00:00.000Z'},
                ]
            }),
        })
        expect(readHomeSidebarConversations(storage)).toEqual([
            {id: 'newer', title: '新对话', updatedAt: '2026-12-02T10:00:00.000Z', moduleCode: 'SCREENWRITER'},
            {id: 'older', title: '旧对话', updatedAt: '2026-12-01T10:00:00.000Z', moduleCode: 'UNIVERSAL'},
        ])
    })

    it('returns an empty list for missing or malformed storage', () => {
        expect(readHomeSidebarConversations(createStorage())).toEqual([])
        expect(readHomeSidebarConversations(createStorage({'right_hand:local_assistant:v1': 'not-json'}))).toEqual([])
    })
})

describe('readHomeSidebarCanvases', () => {
    it('returns the local free canvas summary', () => {
        const storage = createStorage({
            'right_hand:studio_mock:v1:local_free': JSON.stringify({
                title: '雨夜短片',
                savedAt: '2026-12-02T10:00:00.000Z',
                nodes: [{}, {}, {}],
            }),
        })
        expect(readHomeSidebarCanvases(storage)).toEqual([
            {id: 'local_free', title: '雨夜短片', updatedAt: '2026-12-02T10:00:00.000Z', nodeCount: 3},
        ])
    })

    it('returns an empty list when no local canvas exists', () => {
        expect(readHomeSidebarCanvases(createStorage())).toEqual([])
    })
})
