import {type ComponentType, useSyncExternalStore} from 'react'

export type GlobalStyleComponent = ComponentType

const entries = new Map<string, GlobalStyleComponent>()
const listeners = new Set<() => void>()

let snapshot: readonly [string, GlobalStyleComponent][] = []

function emit() {
    listeners.forEach((listener) => listener())
}

export function registerGlobalStyle(key: string, component: GlobalStyleComponent) {
    if (entries.get(key) === component) return
    entries.set(key, component)
    snapshot = Array.from(entries.entries())
    emit()
}

function subscribe(listener: () => void) {
    listeners.add(listener)
    return () => listeners.delete(listener)
}

function getSnapshot() {
    return snapshot
}

export function GlobalStyleHost() {
    const registeredStyles = useSyncExternalStore(subscribe, getSnapshot, getSnapshot)

    return (
        <>
            {registeredStyles.map(([key, GlobalStyle]) => (
                <GlobalStyle key={key} />
            ))}
        </>
    )
}
