import { create } from 'zustand'

const useHeroReadyStore = create<{ ready: boolean }>(() => ({ ready: false }))

export function markHomeHeroContentReady(ready: boolean) {
  useHeroReadyStore.setState({ ready })
}

export function useHomeHeroContentReady() {
  const homeHeroContentReady = useHeroReadyStore((s) => s.ready)
  return { homeHeroContentReady, markHomeHeroContentReady }
}
