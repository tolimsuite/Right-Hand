import { create } from 'zustand'

const usePauseStore = create<{ reasons: string[] }>(() => ({ reasons: [] }))

function setPaused(reason: string, paused: boolean) {
  const { reasons } = usePauseStore.getState()
  const has = reasons.includes(reason)
  if (paused && !has) {
    usePauseStore.setState({ reasons: [...reasons, reason] })
  } else if (!paused && has) {
    usePauseStore.setState({ reasons: reasons.filter((r) => r !== reason) })
  }
}

export function useOnboardingModalPause() {
  const isPausedByModal = usePauseStore((s) => s.reasons.length > 0)
  return { isPausedByModal, setPaused }
}

export function isOnboardingPausedByModal(): boolean {
  return usePauseStore.getState().reasons.length > 0
}
