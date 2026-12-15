const MAX_FRAME_MS = 50

export function createHomeHeroSweepClock(periodMs: number, runRatio: number) {
  let elapsed = 0
  let last = Number.NaN
  let mode: 'play' | 'finish' | 'hold' = 'play'

  const phaseOf = () => (elapsed % periodMs) / periodMs

  return {
    finishThenHold() {
      if (mode !== 'play') return
      mode = phaseOf() < runRatio ? 'finish' : 'hold'
    },
    play() {
      mode = 'play'
    },
    pause() {
      last = Number.NaN
    },
    delayUntilSweep() {
      if (mode === 'hold') return Infinity
      return phaseOf() < runRatio ? 0 : periodMs - (elapsed % periodMs)
    },
    phase(now: number, maxStep = MAX_FRAME_MS) {
      if (Number.isNaN(last)) last = now
      const delta = Math.min(Math.max(0, now - last), maxStep)
      last = now
      if (mode === 'play') elapsed += delta
      else if (mode === 'finish' && delta > 0) {
        const room = periodMs * runRatio - (elapsed % periodMs)
        if (delta >= room) {
          elapsed += Math.max(0, room)
          mode = 'hold'
        } else elapsed += delta
      }
      return phaseOf()
    }
  }
}
