import { create } from 'zustand'

type Marker = { owner: symbol; count: number }

export const useStudioQuoteReferenceMarkers = create<Record<string, Marker>>(() => ({}))

export function markStudioQuoteReferences(nodeId: string, count: number) {
  const owner = Symbol(nodeId)
  useStudioQuoteReferenceMarkers.setState({ [nodeId]: { owner, count } })
  return () => {
    useStudioQuoteReferenceMarkers.setState(state => {
      if (state[nodeId]?.owner !== owner) return state
      const next = { ...state }
      delete next[nodeId]
      return next
    }, true)
  }
}
