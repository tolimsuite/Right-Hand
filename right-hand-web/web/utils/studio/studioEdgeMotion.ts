/** Dimensions are in screen pixels. SVG preview and saved-edge planes share the same motion. */
export const STUDIO_EDGE_WASH_LAYERS = [
  { name: 'halo', length: 160, width: 10, opacity: .07 },
  { name: 'veil', length: 120, width: 4.2, opacity: .16 },
  { name: 'silk', length: 84, width: 1.8, opacity: .5 },
  { name: 'crest', length: 28, width: 1.25, opacity: .9 }
] as const
export const STUDIO_EDGE_MOTES = [
  { behind: 190, speed: .92, glimmer: 4.2 },
  { behind: 260, speed: .86, glimmer: 5.4 }
] as const
export const STUDIO_EDGE_MOTE_WIDTH = 2.6
export const STUDIO_EDGE_WASH_SPACING = 460
export const STUDIO_EDGE_WASH_SPEED = 210
export const STUDIO_EDGE_WASH_DURATION = STUDIO_EDGE_WASH_SPACING / STUDIO_EDGE_WASH_SPEED

export function studioEdgePhase(timeSeconds: number, duration: number): number {
  return ((timeSeconds % duration + duration) % duration) / duration
}

/** Absolute page time gives newly visible edges the current phase, without an entrance flash. */
export function studioEdgeAnimationDelay(timeSeconds: number, duration: number): string {
  return `${-((timeSeconds % duration + duration) % duration)}s`
}

function cubic(t: number, first: number, second: number) {
  const remaining = 1 - t
  return 3 * remaining * remaining * t * first + 3 * remaining * t * t * second + t * t * t
}

/** Match the CSS ease-in-out and ease-out curves used by the SVG preview. */
function eased(progress: number, x1: number, x2: number) {
  let lo = 0
  let hi = 1
  for (let step = 0; step < 12; step += 1) {
    const mid = (lo + hi) / 2
    if (cubic(mid, x1, x2) < progress) lo = mid
    else hi = mid
  }
  return cubic((lo + hi) / 2, 0, 1)
}

export function studioEdgeMotionFrame(time: number) {
  const phase = studioEdgePhase(time, STUDIO_EDGE_WASH_DURATION)
  return {
    washShift: phase * STUDIO_EDGE_WASH_SPACING,
    motes: STUDIO_EDGE_MOTES.map(({ behind, speed, glimmer }) => {
      const twinkle = studioEdgePhase(time, glimmer)
      return {
        offset: behind - studioEdgePhase(time, STUDIO_EDGE_WASH_DURATION / speed) * STUDIO_EDGE_WASH_SPACING,
        opacity: .3 + .32 * eased(1 - Math.abs(1 - 2 * twinkle), .42, .58)
      }
    }),
    ripple: {
      radius: phase >= .8 ? 13 : 4 + 9 * eased(phase / .8, 0, .58),
      opacity: phase < .12
        ? .38 * eased(phase / .12, 0, .58)
        : phase < .8 ? .38 * (1 - eased((phase - .12) / .68, 0, .58)) : 0
    }
  }
}
