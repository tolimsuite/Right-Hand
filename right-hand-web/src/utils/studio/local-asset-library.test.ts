import {describe, expect, it} from 'vitest'
import {
    assetBytes,
    assetMediaUrl,
    createEmptyLocalAssetLibrary,
    formatLocalAssetBytes,
    LOCAL_ASSET_LIBRARY_STORAGE_KEY,
    localAssetSearchText,
    readLocalAssetLibrary,
    writeLocalAssetLibrary
} from './local-asset-library'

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

describe('local asset library storage', () => {
    it('round-trips assets and folders', () => {
        const storage = createStorage()
        writeLocalAssetLibrary(storage, {
            version: 1,
            assets: [
                {
                    id: 'asset-1',
                    kind: 'image',
                    category: 'environment',
                    title: '雨夜街景',
                    coverUrl: '',
                    tags: ['霓虹', ''],
                    source: '本地示例',
                    status: 'confirmed',
                    createdAt: '2026-12-01T10:00:00.000Z',
                    updatedAt: '2026-12-01T10:00:00.000Z',
                    data: {
                        dataUrl: 'data:image/png;base64,abc',
                        width: 1024,
                        height: 768,
                        bytes: 2048,
                        mimeType: 'image/png'
                    }
                }
            ],
            folders: [{id: 'folder-1', name: '场景参考', createdAt: '2026-12-01T10:00:00.000Z'}]
        })
        const library = readLocalAssetLibrary(storage)
        expect(library.assets).toHaveLength(1)
        expect(library.assets[0]).toMatchObject({id: 'asset-1', title: '雨夜街景', tags: ['霓虹']})
        expect(library.folders).toEqual([{id: 'folder-1', name: '场景参考', createdAt: '2026-12-01T10:00:00.000Z'}])
    })

    it('returns an empty library for missing or malformed data', () => {
        expect(readLocalAssetLibrary(createStorage())).toEqual(createEmptyLocalAssetLibrary())
        expect(readLocalAssetLibrary(createStorage({[LOCAL_ASSET_LIBRARY_STORAGE_KEY]: 'not-json'}))).toEqual(
            createEmptyLocalAssetLibrary()
        )
        expect(
            readLocalAssetLibrary(createStorage({[LOCAL_ASSET_LIBRARY_STORAGE_KEY]: JSON.stringify({version: 2})}))
        ).toEqual(createEmptyLocalAssetLibrary())
    })

    it('drops invalid assets while keeping valid entries', () => {
        const storage = createStorage({
            [LOCAL_ASSET_LIBRARY_STORAGE_KEY]: JSON.stringify({
                version: 1,
                assets: [
                    {id: 'bad', kind: 'unknown', title: '坏数据'},
                    {
                        id: 'good',
                        kind: 'text',
                        title: '文本',
                        category: 'other',
                        status: 'archived',
                        data: {content: '正文'}
                    }
                ],
                folders: [{id: '', name: ''}]
            })
        })
        const library = readLocalAssetLibrary(storage)
        expect(library.assets.map((asset) => asset.id)).toEqual(['good'])
        expect(library.assets[0].status).toBe('archived')
        expect(library.folders).toEqual([])
    })

    it('reports a friendly error when storage quota is exceeded', () => {
        const storage = createStorage()
        storage.setItem = () => {
            throw new Error('QuotaExceededError')
        }
        expect(() => writeLocalAssetLibrary(storage, createEmptyLocalAssetLibrary())).toThrow('素材未保存')
    })
})

describe('local asset library helpers', () => {
    it('includes title, content, tags and labels in search text', () => {
        const text = localAssetSearchText({
            id: 'asset-1',
            kind: 'text',
            category: 'character',
            title: '角色设定',
            coverUrl: '',
            tags: ['主角'],
            source: '本地示例',
            status: 'confirmed',
            createdAt: '2026-12-01T10:00:00.000Z',
            updatedAt: '2026-12-01T10:00:00.000Z',
            data: {content: '冷峻的剑客'}
        })
        expect(text).toContain('角色设定')
        expect(text).toContain('冷峻的剑客')
        expect(text).toContain('主角')
        expect(text).toContain('角色')
    })

    it('formats byte sizes, media urls and text bytes', () => {
        expect(formatLocalAssetBytes(0)).toBe('0 B')
        expect(formatLocalAssetBytes(512)).toBe('512 B')
        expect(formatLocalAssetBytes(2048)).toBe('2.0 KB')
        expect(formatLocalAssetBytes(2 * 1024 * 1024)).toBe('2.0 MB')
        const text = {
            id: 'asset-2',
            kind: 'text' as const,
            category: 'other' as const,
            title: '提示词',
            coverUrl: '',
            tags: [],
            createdAt: '2026-12-01T10:00:00.000Z',
            updatedAt: '2026-12-01T10:00:00.000Z',
            data: {content: '四个字的'}
        }
        expect(assetBytes(text)).toBe(4)
        expect(assetMediaUrl(text)).toBe('')
    })
})
