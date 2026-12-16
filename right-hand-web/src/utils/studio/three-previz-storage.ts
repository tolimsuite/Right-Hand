import {translate as translateGlobal} from '@/locales'
import type {DirectorSceneData} from '@/types'
import {packThreePrevizAssets, unpackThreePrevizAssets} from './three-previz-document'

export interface ThreePrevizLocalRecord {
    key: string
    revision: number
    scene: DirectorSceneData
    savedAt: string
    assetPool?: string[]
    preparedScene?: Record<string, unknown>
    canvasBase?: string
}

export class ThreePrevizLocalConflict extends Error {
    constructor() {
        super(translateGlobal('components.utils.studio.three-previz-storage.6e2a2da0'))
    }
}

export function threePrevizStorageKey(owner: string, scope: string, sceneId: string) {
    if (!owner || !scope || !sceneId)
        throw new Error(translateGlobal('components.utils.studio.three-previz-storage.1ad8d689'))
    return JSON.stringify([owner, scope, sceneId])
}

function open(): Promise<IDBDatabase> {
    return new Promise((resolve, reject) => {
        const request = indexedDB.open('right_hand_three_previz_v1', 1)
        request.onupgradeneeded = () => request.result.createObjectStore('scenes', {keyPath: 'key'})
        request.onsuccess = () => resolve(request.result)
        request.onerror = () =>
            reject(new Error(translateGlobal('components.utils.studio.three-previz-storage.b23bd98e')))
        request.onblocked = () =>
            reject(new Error(translateGlobal('components.utils.studio.three-previz-storage.7ad037d7')))
    })
}

export async function readThreePrevizLocal(key: string): Promise<ThreePrevizLocalRecord | undefined> {
    const db = await open()
    return new Promise((resolve, reject) => {
        const transaction = db.transaction('scenes', 'readonly')
        const request = transaction.objectStore('scenes').get(key)
        transaction.oncomplete = () => {
            db.close()
            try {
                const record = request.result as ThreePrevizLocalRecord | undefined
                resolve(
                    record
                        ? {
                              ...record,
                              scene: unpackThreePrevizAssets(record.scene, record.assetPool),
                              assetPool: undefined
                          }
                        : undefined
                )
            } catch (error) {
                reject(error)
            }
        }
        transaction.onerror = () => {
            db.close()
            reject(new Error(translateGlobal('components.utils.studio.three-previz-storage.e2685469')))
        }
    })
}

export async function saveThreePrevizLocal(
    key: string,
    scene: DirectorSceneData,
    expectedRevision: number,
    preparedScene?: Record<string, unknown>,
    canvasBase?: string
): Promise<ThreePrevizLocalRecord> {
    const db = await open()
    return new Promise((resolve, reject) => {
        const transaction = db.transaction('scenes', 'readwrite')
        const store = transaction.objectStore('scenes')
        const request = store.get(key)
        let result: ThreePrevizLocalRecord
        let error: Error | undefined
        request.onsuccess = () => {
            const previous = request.result as ThreePrevizLocalRecord | undefined
            if ((previous?.revision ?? 0) !== expectedRevision) {
                error = new ThreePrevizLocalConflict()
                transaction.abort()
                return
            }
            result = {
                key,
                revision: expectedRevision + 1,
                scene: structuredClone(scene),
                savedAt: new Date().toISOString(),
                ...(preparedScene ? {preparedScene} : {}),
                ...(canvasBase ? {canvasBase} : {})
            }
            store.put({...result, ...packThreePrevizAssets(scene)})
        }
        transaction.oncomplete = () => {
            db.close()
            resolve(result)
        }
        transaction.onerror = transaction.onabort = () => {
            db.close()
            reject(error ?? new Error(translateGlobal('components.utils.studio.three-previz-storage.206f5039')))
        }
    })
}

export async function deleteThreePrevizLocal(key: string, revision: number, savedAt: string): Promise<void> {
    const db = await open()
    return new Promise((resolve, reject) => {
        const transaction = db.transaction('scenes', 'readwrite')
        const store = transaction.objectStore('scenes')
        const request = store.get(key)
        request.onsuccess = () => {
            const current = request.result as ThreePrevizLocalRecord | undefined
            if (current?.revision === revision && current.savedAt === savedAt) store.delete(key)
        }
        transaction.oncomplete = () => {
            db.close()
            resolve()
        }
        transaction.onerror = transaction.onabort = () => {
            db.close()
            reject(new Error(translateGlobal('components.utils.studio.three-previz-storage.57dfe23b')))
        }
    })
}
