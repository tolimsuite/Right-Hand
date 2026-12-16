export const EDGE_WASH_LAYERS = [
    {name: 'halo', length: 150, width: 11, opacity: 0.09},
    {name: 'veil', length: 120, width: 5, opacity: 0.2},
    {name: 'silk', length: 80, width: 2.2, opacity: 0.6},
    {name: 'crest', length: 26, width: 1.8, opacity: 0.95}
] as const
export const EDGE_MOTES = [
    {behind: 172, speed: 0.94, glimmer: 2.8},
    {behind: 214, speed: 0.9, glimmer: 3.7},
    {behind: 262, speed: 0.86, glimmer: 3.2}
] as const
export const EDGE_MOTE_WIDTH = 3.2
export const EDGE_WASH_SPACING = 460
export const EDGE_WASH_SPEED = 240
export const EDGE_WASH_DURATION = EDGE_WASH_SPACING / EDGE_WASH_SPEED

export function edgePhase(timeSeconds: number, duration: number): number {
    return (((timeSeconds % duration) + duration) % duration) / duration
}

export function edgeAnimationDelay(timeSeconds: number, duration: number): string {
    return `${-(((timeSeconds % duration) + duration) % duration)}s`
}

function cubic(t: number, first: number, second: number) {
    const remaining = 1 - t
    return 3 * remaining * remaining * t * first + 3 * remaining * t * t * second + t * t * t
}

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

export function edgeMotionFrame(time: number) {
    const phase = edgePhase(time, EDGE_WASH_DURATION)
    return {
        washShift: phase * EDGE_WASH_SPACING,
        motes: EDGE_MOTES.map(({behind, speed, glimmer}) => {
            const twinkle = edgePhase(time, glimmer)
            return {
                offset: behind - edgePhase(time, EDGE_WASH_DURATION / speed) * EDGE_WASH_SPACING,
                opacity: 0.45 + 0.4 * eased(1 - Math.abs(1 - 2 * twinkle), 0.42, 0.58)
            }
        }),
        ripple: {
            radius: phase >= 0.8 ? 17 : 4 + 13 * eased(phase / 0.8, 0, 0.58),
            opacity:
                phase < 0.12
                    ? 0.55 * eased(phase / 0.12, 0, 0.58)
                    : phase < 0.8
                      ? 0.55 * (1 - eased((phase - 0.12) / 0.68, 0, 0.58))
                      : 0
        }
    }
}
