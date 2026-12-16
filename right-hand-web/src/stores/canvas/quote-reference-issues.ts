import {create} from 'zustand'

type Marker = {owner: symbol; count: number}

export const useQuoteReferenceMarkers = create<Record<string, Marker>>(() => ({}))

export function markQuoteReferences(nodeId: string, count: number) {
    const owner = Symbol(nodeId)
    useQuoteReferenceMarkers.setState({[nodeId]: {owner, count}})
    return () => {
        useQuoteReferenceMarkers.setState((state) => {
            if (state[nodeId]?.owner !== owner) return state
            const next = {...state}
            delete next[nodeId]
            return next
        }, true)
    }
}
