import type {ImageFineness, ImageHdScale} from '@/types'
import {translate as translateGlobal} from '@/locales'

export const IMAGE_AI_TOOLS = [
    {
        key: 'hd',
        get label() {
            return translateGlobal('components.utils.studio.image-ai-tools.f5e34021')
        },
        ready: true
    },
    {
        key: 'expand',
        get label() {
            return translateGlobal('components.utils.studio.image-ai-tools.ffe5ce19')
        },
        ready: true
    },
    {
        key: 'repaint',
        get label() {
            return translateGlobal('components.utils.studio.image-ai-tools.e8580977')
        },
        ready: true
    },
    {
        key: 'erase',
        get label() {
            return translateGlobal('components.utils.studio.image-ai-tools.60688bfb')
        },
        ready: true
    },
    {
        key: 'matting',
        get label() {
            return translateGlobal('components.utils.studio.image-ai-tools.11dace8f')
        },
        ready: true
    },
    {
        key: 'crop',
        get label() {
            return translateGlobal('components.utils.studio.image-ai-tools.97e8368f')
        },
        ready: true
    }
] as const

export const MASK_BRUSH_MIN = 0.02
export const MASK_BRUSH_MAX = 0.28
export const MASK_BRUSH_DEFAULT = 0.08

export const HD_PROVIDERS = [{value: 'Topazlabs', label: 'Topazlabs'}] as const

export const HD_SCALES: ImageHdScale[] = [2, 4, 6]

export const CROP_ASPECT_RATIOS = [
    {
        value: 'original',
        get label() {
            return translateGlobal('components.utils.studio.image-ai-tools.9926bf3c')
        }
    },
    {value: '1:1', label: '1 : 1'},
    {value: '4:3', label: '4 : 3'},
    {value: '3:4', label: '3 : 4'},
    {value: '16:9', label: '16 : 9'},
    {value: '9:16', label: '9 : 16'},
    {value: '21:9', label: '21 : 9'},
    {
        value: 'custom',
        get label() {
            return translateGlobal('components.utils.studio.image-ai-tools.8a6e9f8e')
        }
    }
] as const

export const EXPAND_QUALITIES = [
    {value: '2K', label: '2K'},
    {value: '4K', label: '4K'}
] as const

export const EXPAND_COUNTS = [1, 2, 4] as const

export const EXPAND_FINENESS: Array<{value: ImageFineness; label: string}> = [
    {
        value: 'high',
        get label() {
            return translateGlobal('components.utils.studio.image-ai-tools.4f560c1b')
        }
    },
    {
        value: 'medium',
        get label() {
            return translateGlobal('components.utils.studio.image-ai-tools.c8eeaaf9')
        }
    },
    {
        value: 'low',
        get label() {
            return translateGlobal('components.utils.studio.image-ai-tools.489c9ffc')
        }
    }
]

export function parseAspectRatio(value: string): number | null {
    if (value === 'original' || value === 'custom') return null
    const match = value.match(/^(\d+(?:\.\d+)?)\s*:\s*(\d+(?:\.\d+)?)$/)
    if (!match) return null
    const w = Number(match[1])
    const h = Number(match[2])
    if (!Number.isFinite(w) || !Number.isFinite(h) || w <= 0 || h <= 0) return null
    return w / h
}

export function fullCropRect(): {x: number; y: number; w: number; h: number} {
    return {x: 0, y: 0, w: 1, h: 1}
}

export function normalizedImageRectAspect(aspect: number | null, sourceAspect = 1): number | null {
    if (!aspect || !Number.isFinite(aspect) || aspect <= 0) return null
    return aspect / (Number.isFinite(sourceAspect) && sourceAspect > 0 ? sourceAspect : 1)
}

export function centeredCropRect(
    aspect: number | null,
    sourceAspect = 1
): {
    x: number
    y: number
    w: number
    h: number
} {
    aspect = normalizedImageRectAspect(aspect, sourceAspect)
    if (!aspect || !Number.isFinite(aspect) || aspect <= 0) {
        return fullCropRect()
    }
    if (aspect >= 1) {
        const w = 1
        const h = Math.min(1, w / aspect)
        return {x: 0, y: (1 - h) / 2, w, h}
    }
    const h = 1
    const w = Math.min(1, h * aspect)
    return {x: (1 - w) / 2, y: 0, w, h}
}

export function clampCropRect(
    rect: {x: number; y: number; w: number; h: number},
    aspect: number | null,
    minSize = 0.12
): {x: number; y: number; w: number; h: number} {
    let {x, y, w, h} = rect
    w = Math.max(minSize, Math.min(1, w))
    h = Math.max(minSize, Math.min(1, h))
    if (aspect && aspect > 0) {
        if (w / h > aspect) w = h * aspect
        else h = w / aspect
        w = Math.max(minSize, Math.min(1, w))
        h = Math.max(minSize, Math.min(1, h))
    }
    x = Math.max(0, Math.min(1 - w, x))
    y = Math.max(0, Math.min(1 - h, y))
    return {x, y, w, h}
}

export const EXPAND_MAX_PAD = 1.2

export function initialExpandRect(): {x: number; y: number; w: number; h: number} {
    return {x: -0.1, y: -0.1, w: 1.2, h: 1.2}
}

export function centeredExpandRect(aspect: number | null): {x: number; y: number; w: number; h: number} {
    if (!aspect || !Number.isFinite(aspect) || aspect <= 0) {
        return initialExpandRect()
    }
    let w: number
    let h: number
    if (aspect >= 1) {
        h = 1
        w = Math.max(1, h * aspect)
    } else {
        w = 1
        h = Math.max(1, w / aspect)
    }
    const pad = 0.06
    w += pad * 2
    h += pad * 2
    return clampExpandRect({x: (1 - w) / 2, y: (1 - h) / 2, w, h}, aspect)
}

export function clampExpandRect(
    rect: {x: number; y: number; w: number; h: number},
    aspect: number | null = null,
    maxPad = EXPAND_MAX_PAD
): {x: number; y: number; w: number; h: number} {
    let {x, y, w, h} = rect
    let right = Math.max(1, x + w)
    let bottom = Math.max(1, y + h)
    x = Math.min(0, x)
    y = Math.min(0, y)
    w = right - x
    h = bottom - y

    if (aspect && aspect > 0) {
        const cx = x + w / 2
        const cy = y + h / 2
        if (w / h > aspect) {
            h = w / aspect
        } else {
            w = h * aspect
        }
        x = cx - w / 2
        y = cy - h / 2
        right = x + w
        bottom = y + h
        if (x > 0) {
            w += x
            x = 0
        }
        if (y > 0) {
            h += y
            y = 0
        }
        if (right < 1) {
            w += 1 - right
        }
        if (bottom < 1) {
            h += 1 - bottom
        }
    }

    x = Math.max(-maxPad, Math.min(0, x))
    y = Math.max(-maxPad, Math.min(0, y))
    right = Math.min(1 + maxPad, Math.max(1, x + w))
    bottom = Math.min(1 + maxPad, Math.max(1, y + h))
    w = right - x
    h = bottom - y
    return {x, y, w, h}
}

export type CropHandle = 'nw' | 'n' | 'ne' | 'w' | 'e' | 'sw' | 's' | 'se'

export function applyCropHandleDelta(
    rect: {x: number; y: number; w: number; h: number},
    handle: CropHandle,
    dx: number,
    dy: number,
    aspect: number | null
): {x: number; y: number; w: number; h: number} {
    let {x, y, w, h} = rect
    const right = x + w
    const bottom = y + h

    if (handle.includes('w')) {
        const nextX = Math.max(0, Math.min(right - 0.12, x + dx))
        w = right - nextX
        x = nextX
    }
    if (handle.includes('e')) {
        w = Math.max(0.12, Math.min(1 - x, w + dx))
    }
    if (handle.includes('n')) {
        const nextY = Math.max(0, Math.min(bottom - 0.12, y + dy))
        h = bottom - nextY
        y = nextY
    }
    if (handle.includes('s')) {
        h = Math.max(0.12, Math.min(1 - y, h + dy))
    }

    return clampCropRect({x, y, w, h}, aspect)
}

export function moveCropRect(
    rect: {x: number; y: number; w: number; h: number},
    dx: number,
    dy: number
): {x: number; y: number; w: number; h: number} {
    return {
        ...rect,
        x: Math.max(0, Math.min(1 - rect.w, rect.x + dx)),
        y: Math.max(0, Math.min(1 - rect.h, rect.y + dy))
    }
}

export function applyExpandHandleDelta(
    rect: {x: number; y: number; w: number; h: number},
    handle: CropHandle,
    dx: number,
    dy: number,
    aspect: number | null
): {x: number; y: number; w: number; h: number} {
    let {x, y, w, h} = rect
    let right = x + w
    let bottom = y + h

    if (handle.includes('w')) {
        x = Math.min(0, x + dx)
        w = right - x
    }
    if (handle.includes('e')) {
        right = Math.max(1, right + dx)
        w = right - x
    }
    if (handle.includes('n')) {
        y = Math.min(0, y + dy)
        h = bottom - y
    }
    if (handle.includes('s')) {
        bottom = Math.max(1, bottom + dy)
        h = bottom - y
    }

    return clampExpandRect({x, y, w, h}, aspect)
}

export async function cropImageUrlToFile(
    mediaUrl: string,
    rect: {x: number; y: number; w: number; h: number},
    fileBaseName: string
): Promise<File> {
    const {loadCanvasImage} = await import('@/utils/studio/canvas-image-load')
    const source = await loadCanvasImage(mediaUrl)
    try {
        const sx = Math.round(rect.x * source.width)
        const sy = Math.round(rect.y * source.height)
        const sw = Math.max(1, Math.round(rect.w * source.width))
        const sh = Math.max(1, Math.round(rect.h * source.height))
        const canvas = document.createElement('canvas')
        canvas.width = sw
        canvas.height = sh
        const ctx = canvas.getContext('2d')
        if (!ctx) throw new Error(translateGlobal('components.utils.studio.image-ai-tools.80340357'))
        ctx.drawImage(source.drawable, sx, sy, sw, sh, 0, 0, sw, sh)
        const blob = await new Promise<Blob>((resolve, reject) => {
            canvas.toBlob(
                (value) =>
                    value
                        ? resolve(value)
                        : reject(new Error(translateGlobal('components.utils.studio.image-ai-tools.d184d8ab'))),
                'image/png'
            )
        })
        return new File([blob], `${fileBaseName}.png`, {type: 'image/png'})
    } finally {
        source.dispose()
    }
}
