import type {CSSProperties} from 'react'

export function flowPopoverDuration(fallback: number): number {
    if (typeof document === 'undefined' || document.documentElement.dataset.uiSurface !== 'v10') return fallback
    return typeof window !== 'undefined' && window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ? 0 : 300
}

export function flowRowMotionStyle(index: number): CSSProperties {
    return {'--v10-row-index': Math.max(0, Math.floor(index))} as CSSProperties
}
