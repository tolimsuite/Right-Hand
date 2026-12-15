export function readHtmlZoom(): number {
    if (typeof window === 'undefined' || typeof document === 'undefined') return 1
    try {
        const inline = document.documentElement.style.zoom
        const val = inline
            ? parseFloat(inline)
            : parseFloat(getComputedStyle(document.documentElement).zoom || '1')
        if (Number.isFinite(val) && val > 0) return val
    } catch {
    }
    return 1
}

export function toLayoutPx(visualPx: number, zoom: number = readHtmlZoom()): number {
    if (!Number.isFinite(zoom) || zoom <= 0) return visualPx
    return visualPx / zoom
}
