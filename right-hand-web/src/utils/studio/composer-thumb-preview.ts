export type StudioThumbPreviewLimits = {
    maxWidth: number
    maxHeight: number
}

export const STUDIO_THUMB_PREVIEW_LIMITS: StudioThumbPreviewLimits = {
    maxWidth: 240,
    maxHeight: 180
}

export function fitStudioThumbPreviewSize(
    naturalWidth: number,
    naturalHeight: number,
    limits: StudioThumbPreviewLimits = STUDIO_THUMB_PREVIEW_LIMITS
): { width: number; height: number } {
    const nw = Math.max(1, naturalWidth)
    const nh = Math.max(1, naturalHeight)
    const scale = Math.min(limits.maxWidth / nw, limits.maxHeight / nh)
    return {
        width: Math.max(1, Math.round(nw * scale)),
        height: Math.max(1, Math.round(nh * scale))
    }
}

export function placeStudioThumbPreview(
    thumbRect: Pick<DOMRect, 'left' | 'top' | 'bottom'>,
    size: { width: number; height: number },
    viewport: { width: number; height: number } = {
        width: typeof window !== 'undefined' ? window.innerWidth : 1280,
        height: typeof window !== 'undefined' ? window.innerHeight : 720
    },
    gap = 8
): { top: number; left: number } {
    const left = Math.min(
        Math.max(gap, thumbRect.left),
        Math.max(gap, viewport.width - size.width - gap)
    )
    const above = thumbRect.top - size.height - gap
    const top = above >= gap
        ? above
        : Math.min(viewport.height - size.height - gap, thumbRect.bottom + gap)
    return {
        top: Math.max(gap, top),
        left
    }
}
