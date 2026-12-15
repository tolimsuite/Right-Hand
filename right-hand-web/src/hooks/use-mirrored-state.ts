'use client'

import {useState, useSyncExternalStore} from 'react'
import {createLiveStateStore} from '@/utils/live-state-store'

export interface Mirrored<T> {
    value: T
    get: () => T
    set: (value: T) => void
}

export function useMirrored<T>(initial: T | (() => T)): Mirrored<T> {
    const [store] = useState(() => createLiveStateStore(initial))
    const value = useSyncExternalStore(store.subscribe, store.getSnapshot, store.getSnapshot)
    return {value, get: store.getSnapshot, set: store.set}
}

export function nextTick(callback?: () => void): Promise<void> {
    return new Promise((resolve) => {
        setTimeout(() => {
            callback?.()
            resolve()
        }, 0)
    })
}
