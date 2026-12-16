export const VIEWPORT_COMPACT_MEDIA = '(min-width: 769px) and (max-width: 1440px)'
export const VIEWPORT_COMPACT_ZOOM = 0.75
export const VIEWPORT_DESIGN_WIDTH = 1920
export const VIEWPORT_WIDE_MAX_WIDTH = 3840
export const VIEWPORT_DESIGN_CLAMP_MIN_WIDTH = 1441
export const VIEWPORT_WIDE_TIER_QHD_MAX = 2560
export const VIEWPORT_WIDE_TIER_UHD_MAX = 3840
export type ViewportWideTier = 'design' | 'qhd' | 'uhd' | 'beyond'
export const VIEWPORT_DESIGN_CLAMP_MEDIA = `(min-width: ${VIEWPORT_DESIGN_CLAMP_MIN_WIDTH}px)`
export const VIEWPORT_LARGE_DESIGN_WIDTH = VIEWPORT_DESIGN_WIDTH
export const VIEWPORT_LARGE_MEDIA = VIEWPORT_DESIGN_CLAMP_MEDIA
export const VIEWPORT_COMPACT_SCALE_STORAGE_KEY = 'viewport-compact-scale:enabled'
export const VIEWPORT_COMPACT_SCALE_CHANGED_EVENT = 'viewport-compact-scale:changed'

const WINDOWS_OS_SCALE_CANDIDATES = [1.25, 1.5, 1.75, 2, 2.25, 2.5, 3] as const

export type ViewportScaleMode = 'none' | 'compact' | 'design-fill' | 'os-corrected' | 'wide'

export interface ViewportScalePlan {
    mode: ViewportScaleMode
    layoutWidthPx: number | null
    zoom: number
    osScale: number
    tierWidth: number
    compact: boolean
    largeClamp: boolean
    osCorrected: boolean
}

export function isMobileOnlyShell(): boolean {
    if (typeof document === 'undefined') return false
    return document.documentElement.classList.contains('mobile-only-shell')
}

export function isWindowsPlatform(): boolean {
    if (typeof navigator === 'undefined') return false
    return /windows/i.test(navigator.userAgent)
}

export function getWindowsOsScaleFactor(): number {
    if (typeof window === 'undefined' || !isWindowsPlatform()) return 1
    const dpr = Number(window.devicePixelRatio) || 1
    if (dpr < 1.1) return 1

    let best: number = WINDOWS_OS_SCALE_CANDIDATES[0]
    let bestDiff = Math.abs(dpr - best)
    for (const candidate of WINDOWS_OS_SCALE_CANDIDATES) {
        const diff = Math.abs(dpr - candidate)
        if (diff < bestDiff) {
            best = candidate
            bestDiff = diff
        }
    }

    if (bestDiff <= 0.08) return best
    if (dpr > 1.1 && dpr <= 3) return Math.round(dpr * 100) / 100
    return 1
}

export function getViewportCssWidth(): number {
    if (typeof window === 'undefined') return VIEWPORT_DESIGN_WIDTH
    return window.innerWidth
}

export function getViewportEffectiveWidth(): number {
    return getViewportCssWidth() * getWindowsOsScaleFactor()
}

export function computeViewportScalePlan(input: {
    cssWidth: number
    osScale: number
    compactEnabled: boolean
}): ViewportScalePlan {
    const cssWidth = Math.max(1, Number(input.cssWidth) || VIEWPORT_DESIGN_WIDTH)
    const osScale = input.osScale > 1.01 ? input.osScale : 1

    const base = {
        layoutWidthPx: null as number | null,
        zoom: 1,
        osScale,
        tierWidth: cssWidth,
        compact: false,
        largeClamp: false,
        osCorrected: false
    }

    if (osScale > 1) {
        return {
            ...base,
            mode: 'os-corrected',
            osCorrected: true
        }
    }

    if (input.compactEnabled && cssWidth >= 769 && cssWidth <= 1440) {
        return {
            ...base,
            mode: 'compact'
        }
    }

    if (cssWidth >= VIEWPORT_DESIGN_WIDTH) {
        return {
            ...base,
            mode: 'wide'
        }
    }

    if (cssWidth >= VIEWPORT_DESIGN_CLAMP_MIN_WIDTH) {
        return {
            ...base,
            mode: 'design-fill'
        }
    }

    return {
        ...base,
        mode: 'none'
    }
}

export function isCompactViewport(): boolean {
    if (typeof window === 'undefined') return false
    return (
        computeViewportScalePlan({
            cssWidth: getViewportCssWidth(),
            osScale: getWindowsOsScaleFactor(),
            compactEnabled: true
        }).mode === 'compact'
    )
}

export function isDesignClampViewport(): boolean {
    if (typeof window === 'undefined') return false
    const w = getViewportCssWidth()
    return w >= VIEWPORT_DESIGN_CLAMP_MIN_WIDTH
}

export function isLargeViewport(): boolean {
    return isDesignClampViewport()
}

export function getDesignClampZoomForWidth(_width: number): number {
    return 1
}

export function getDesignClampZoom(): number {
    return 1
}

export function getLargeViewportZoom(): number {
    return 1
}

export function getViewportWideTier(
    width = typeof window !== 'undefined' ? getViewportCssWidth() : VIEWPORT_DESIGN_WIDTH
): ViewportWideTier {
    if (width <= VIEWPORT_DESIGN_WIDTH) return 'design'
    if (width <= VIEWPORT_WIDE_TIER_QHD_MAX) return 'qhd'
    if (width <= VIEWPORT_WIDE_TIER_UHD_MAX) return 'uhd'
    return 'beyond'
}

export function isAboveDesignViewport(): boolean {
    if (typeof window === 'undefined') return false
    return getViewportCssWidth() > VIEWPORT_DESIGN_WIDTH
}

function applyScaleCssVars(el: HTMLElement, zoom: number) {
    el.style.setProperty('--viewport-scale-factor', String(zoom))
    el.style.setProperty('--viewport-compensated-vh', `calc(100vh / ${zoom})`)
    el.style.setProperty('--viewport-compensated-dvh', `calc(100dvh / ${zoom})`)
}

function clearScaleCssVars(el: HTMLElement) {
    el.style.removeProperty('--viewport-scale-factor')
    el.style.removeProperty('--viewport-compensated-vh')
    el.style.removeProperty('--viewport-compensated-dvh')
}

function clearWideTierAttrs(el: HTMLElement) {
    el.removeAttribute('data-viewport-above-design')
    el.removeAttribute('data-viewport-wide-tier')
    el.removeAttribute('data-viewport-scaled')
    el.removeAttribute('data-viewport-os-scale')
}

function applyWideTierAttrs(el: HTMLElement, width: number, osScale = 1) {
    el.setAttribute('data-viewport-scaled', '1')
    const tier = getViewportWideTier(width)
    el.setAttribute('data-viewport-wide-tier', tier)
    if (width > VIEWPORT_DESIGN_WIDTH) {
        el.setAttribute('data-viewport-above-design', '1')
    } else {
        el.removeAttribute('data-viewport-above-design')
    }
    if (osScale > 1) {
        el.setAttribute('data-viewport-os-scale', String(osScale))
    } else {
        el.removeAttribute('data-viewport-os-scale')
    }
}

function clearLayoutWidth(el: HTMLElement) {
    el.style.removeProperty('width')
    el.classList.remove('viewport-os-scale-corrected')
    el.classList.remove('viewport-layout-filled')
}

export function readViewportCompactScalePreference(): boolean {
    if (typeof window === 'undefined') return true
    try {
        const raw = localStorage.getItem(VIEWPORT_COMPACT_SCALE_STORAGE_KEY)
        if (raw === null) return true
        return raw !== '0' && raw !== 'false'
    } catch {
        return true
    }
}

export function writeViewportCompactScalePreference(enabled: boolean): void {
    if (typeof window === 'undefined') return
    try {
        localStorage.setItem(VIEWPORT_COMPACT_SCALE_STORAGE_KEY, enabled ? '1' : '0')
    } catch {}
    window.dispatchEvent(new CustomEvent(VIEWPORT_COMPACT_SCALE_CHANGED_EVENT))
}

export function clearCompactLayout(el: HTMLElement) {
    el.removeAttribute('data-viewport-compact-scale')
}

export function clearLargeLayout(el: HTMLElement) {
    el.removeAttribute('data-viewport-large-clamp')
    clearWideTierAttrs(el)
    clearScaleCssVars(el)
}

export function clearAllViewportScale(el: HTMLElement) {
    clearCompactLayout(el)
    clearLargeLayout(el)
    clearWideTierAttrs(el)
    clearScaleCssVars(el)
    clearLayoutWidth(el)
    el.style.removeProperty('zoom')
}

function applyPlan(el: HTMLElement, plan: ViewportScalePlan) {
    clearLayoutWidth(el)
    el.style.removeProperty('zoom')
    clearScaleCssVars(el)
    clearCompactLayout(el)
    el.removeAttribute('data-viewport-large-clamp')
    clearWideTierAttrs(el)

    applyScaleCssVars(el, 1)

    if (plan.compact) {
        el.setAttribute('data-viewport-compact-scale', '1')
    }

    if (plan.osCorrected) {
        el.setAttribute('data-viewport-os-scale', String(plan.osScale))
    }

    if (plan.mode !== 'none') {
        applyWideTierAttrs(el, plan.tierWidth, plan.osScale)
    }
}

export function applyCompactLayout(el: HTMLElement) {
    applyPlan(
        el,
        computeViewportScalePlan({
            cssWidth: getViewportCssWidth(),
            osScale: getWindowsOsScaleFactor(),
            compactEnabled: true
        })
    )
}

export function applyDesignClampLayout(el: HTMLElement) {
    applyPlan(
        el,
        computeViewportScalePlan({
            cssWidth: getViewportCssWidth(),
            osScale: getWindowsOsScaleFactor(),
            compactEnabled: false
        })
    )
}

export function applyLargeLayout(el: HTMLElement) {
    applyDesignClampLayout(el)
}

export function applyViewportCompactScale(enabled = true) {
    if (typeof document === 'undefined') return
    const el = document.documentElement
    if (isMobileOnlyShell()) {
        clearAllViewportScale(el)
        return
    }

    const plan = computeViewportScalePlan({
        cssWidth: getViewportCssWidth(),
        osScale: getWindowsOsScaleFactor(),
        compactEnabled: enabled
    })

    applyPlan(el, plan)
}
