import {translate as translateGlobal} from '@/locales'
import {diagnosticFetch} from '@/utils/error-diagnostics'
import {withAppBasePath} from '@/utils/app-base-path'

export const SCENE_SPLIT_QUADRANT_LABEL_KEYS = [
    'components.supporting.utils.scene.image.split.quadrant.main',
    'components.supporting.utils.scene.image.split.quadrant.reverse',
    'components.supporting.utils.scene.image.split.quadrant.left_elevation',
    'components.supporting.utils.scene.image.split.quadrant.right_elevation'
] as const

export function sceneSplitQuadrantLabels(): string[] {
    return SCENE_SPLIT_QUADRANT_LABEL_KEYS.map((key) => translateGlobal(key))
}

export type SplitSceneImageOptions = {
    sourceImg?: HTMLImageElement | null
}

function resolveAbsoluteImageUrl(imageUrl: string): string {
    const url = imageUrl.trim()
    if (!url) return url
    if (/^(blob:|data:)/i.test(url)) return url
    if (/^https?:\/\//i.test(url)) return url
    if (typeof window !== 'undefined') {
        return new URL(url, window.location.origin).href
    }
    return url
}

function normalizeUrlForCompare(url: string): string {
    const abs = resolveAbsoluteImageUrl(url)
    if (/^(blob:|data:)/i.test(abs)) return abs
    try {
        const u = new URL(abs)
        return `${u.origin}${u.pathname}`.replace(/\/+$/, '')
    } catch {
        return abs.split('?')[0]?.split('#')[0]?.replace(/\/+$/, '') ?? abs
    }
}

function isBlobOrDataUrl(url: string): boolean {
    return /^(blob:|data:)/i.test(url.trim())
}

function isCrossOriginUrl(url: string): boolean {
    if (typeof window === 'undefined') return false
    if (isBlobOrDataUrl(url)) return false
    try {
        return new URL(resolveAbsoluteImageUrl(url)).origin !== window.location.origin
    } catch {
        return true
    }
}

function resolveSameOriginApiUrl(path: string): string {
    const p = path.startsWith('/') ? path : `/${path}`
    if (typeof window === 'undefined') return p
    return withAppBasePath(p)
}

export function resolveCanvasImageElement(expectedUrl?: string): HTMLImageElement | null {
    if (typeof document === 'undefined') return null
    const root = document.querySelector('.canvas-image')
    if (!root) return null
    const img =
        root instanceof HTMLImageElement ? root : (root.querySelector('img.ant-image-img') ?? root.querySelector('img'))
    if (!(img instanceof HTMLImageElement)) return null
    if (img.naturalWidth < 2 || img.naturalHeight < 2) return null
    if (expectedUrl) {
        const current = String(img.currentSrc || img.src || '').trim()
        if (current && normalizeUrlForCompare(current) !== normalizeUrlForCompare(expectedUrl)) {
            return null
        }
    }
    return img
}

async function decodeBlobToImage(blob: Blob): Promise<HTMLImageElement> {
    const {createTrackedObjectUrl, revokeObjectUrl} = await import('@/utils/object-url')
    const objectUrl = createTrackedObjectUrl(blob)
    try {
        const img = new Image()
        await new Promise<void>((resolve, reject) => {
            img.onload = () => resolve()
            img.onerror = () =>
                reject(new Error(translateGlobal('components.supporting.utils.scene.image.split.57523a41')))
            img.src = objectUrl
        })
        if (img.naturalWidth < 2 || img.naturalHeight < 2) {
            throw new Error(translateGlobal('components.supporting.utils.scene.image.split.6d3a029b'))
        }
        return img
    } finally {
        revokeObjectUrl(objectUrl)
    }
}

async function loadImageFromUrl(url: string): Promise<HTMLImageElement> {
    const img = new Image()
    await new Promise<void>((resolve, reject) => {
        img.onload = () => resolve()
        img.onerror = () => reject(new Error(translateGlobal('components.supporting.utils.scene.image.split.57523a41')))
        img.src = url
    })
    if (img.naturalWidth < 2 || img.naturalHeight < 2) {
        throw new Error(translateGlobal('components.supporting.utils.scene.image.split.6d3a029b'))
    }
    return img
}

async function canExportImageToCanvas(img: HTMLImageElement): Promise<boolean> {
    if (img.naturalWidth < 2 || img.naturalHeight < 2) return false
    try {
        const canvas = document.createElement('canvas')
        canvas.width = 2
        canvas.height = 2
        const ctx = canvas.getContext('2d')
        if (!ctx) return false
        ctx.drawImage(img, 0, 0, 2, 2)
        const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/png'))
        return blob != null && blob.size > 0
    } catch {
        return false
    }
}

async function loadImageWithCrossOrigin(imageUrl: string): Promise<HTMLImageElement> {
    const url = resolveAbsoluteImageUrl(imageUrl)
    const img = new Image()
    img.crossOrigin = 'anonymous'
    img.referrerPolicy = 'no-referrer'
    await new Promise<void>((resolve, reject) => {
        img.onload = () => resolve()
        img.onerror = () => reject(new Error(translateGlobal('components.supporting.utils.scene.image.split.14e1b846')))
        img.src = url
    })
    if (img.naturalWidth < 2 || img.naturalHeight < 2) {
        throw new Error(translateGlobal('components.supporting.utils.scene.image.split.6d3a029b'))
    }
    if (!(await canExportImageToCanvas(img))) {
        throw new Error(translateGlobal('components.supporting.utils.scene.image.split.70f2d53e'))
    }
    return img
}

async function fetchImageBlobDirect(imageUrl: string): Promise<Blob> {
    const url = resolveAbsoluteImageUrl(imageUrl)
    if (!url) throw new Error(translateGlobal('components.supporting.utils.scene.image.split.ad97a528'))

    const sameOrigin = typeof window !== 'undefined' && new URL(url).origin === window.location.origin

    const res = await diagnosticFetch(url, {
        mode: sameOrigin ? 'same-origin' : 'cors',
        credentials: 'omit',
        referrerPolicy: 'no-referrer'
    })
    if (!res.ok)
        throw new Error(
            translateGlobal('components.supporting.utils.scene.image.split.279759d5', {p0: res.status ?? ''})
        )
    const blob = await res.blob()
    if (blob.size === 0) throw new Error(translateGlobal('components.supporting.utils.scene.image.split.36d7e013'))
    return blob
}

async function fetchImageBlobViaSameOriginProxy(imageUrl: string): Promise<Blob> {
    const params = new URLSearchParams({url: resolveAbsoluteImageUrl(imageUrl)})
    const proxyUrl = `${resolveSameOriginApiUrl('/api/image-proxy')}?${params.toString()}`
    const res = await diagnosticFetch(proxyUrl, {
        credentials: 'same-origin',
        referrerPolicy: 'no-referrer'
    })
    if (!res.ok) {
        const errText = await res.text().catch(() => '')
        throw new Error(
            errText || translateGlobal('components.supporting.utils.scene.image.split.7184e2a5', {p0: res.status ?? ''})
        )
    }
    const blob = await res.blob()
    if (blob.size === 0) throw new Error(translateGlobal('components.supporting.utils.scene.image.split.36d7e013'))
    return blob
}

async function resolveImageForCanvas(imageUrl: string, options?: SplitSceneImageOptions): Promise<HTMLImageElement> {
    const url = imageUrl.trim()
    if (!url) throw new Error(translateGlobal('components.supporting.utils.scene.image.split.ad97a528'))

    if (isBlobOrDataUrl(url)) {
        if (options?.sourceImg instanceof HTMLImageElement && (await canExportImageToCanvas(options.sourceImg))) {
            return options.sourceImg
        }
        const domImg = resolveCanvasImageElement(url)
        if (domImg && (await canExportImageToCanvas(domImg))) return domImg
        return loadImageFromUrl(url)
    }

    const candidates: HTMLImageElement[] = []
    if (options?.sourceImg instanceof HTMLImageElement) {
        candidates.push(options.sourceImg)
    }
    const domImg = resolveCanvasImageElement(url)
    if (domImg && !candidates.includes(domImg)) {
        candidates.push(domImg)
    }

    for (const img of candidates) {
        if (await canExportImageToCanvas(img)) return img
    }

    const strategies: Array<() => Promise<HTMLImageElement>> = []

    if (!isCrossOriginUrl(url)) {
        strategies.push(async () => decodeBlobToImage(await fetchImageBlobDirect(url)))
    }

    strategies.push(async () => decodeBlobToImage(await fetchImageBlobViaSameOriginProxy(url)))

    strategies.push(
        async () => decodeBlobToImage(await fetchImageBlobDirect(url)),
        () => loadImageWithCrossOrigin(url)
    )

    const errors: string[] = []
    for (const strategy of strategies) {
        try {
            return await strategy()
        } catch (e: unknown) {
            errors.push(
                String(
                    (e as Error)?.message || translateGlobal('components.supporting.utils.scene.image.split.afc437c3')
                )
            )
        }
    }

    throw new Error(
        errors[errors.length - 1] || translateGlobal('components.supporting.utils.scene.image.split.34a4021f')
    )
}

function canvasToPngFile(canvas: HTMLCanvasElement, name: string): Promise<File> {
    return new Promise((resolve, reject) => {
        canvas.toBlob(
            (blob) => {
                if (!blob) {
                    reject(new Error(translateGlobal('components.supporting.utils.scene.image.split.d3f0ff3d')))
                    return
                }
                resolve(new File([blob], name, {type: 'image/png'}))
            },
            'image/png',
            0.92
        )
    })
}

export async function splitLoadedImageIntoFourFiles(img: HTMLImageElement, baseName = 'scene-split'): Promise<File[]> {
    const w = img.naturalWidth
    const h = img.naturalHeight
    if (w < 2 || h < 2) throw new Error(translateGlobal('components.supporting.utils.scene.image.split.1c8813aa'))

    const hw = Math.floor(w / 2)
    const hh = Math.floor(h / 2)
    const regions: [number, number, number, number][] = [
        [0, 0, hw, hh],
        [hw, 0, w - hw, hh],
        [0, hh, hw, h - hh],
        [hw, hh, w - hw, h - hh]
    ]

    const safeBase = baseName.replace(/[^\w\u4e00-\u9fa5-]+/g, '_').slice(0, 48) || 'scene-split'
    const files: File[] = []
    const quadrantLabels = sceneSplitQuadrantLabels()

    for (let i = 0; i < 4; i++) {
        const [sx, sy, sw, sh] = regions[i]!
        const canvas = document.createElement('canvas')
        canvas.width = sw
        canvas.height = sh
        const ctx = canvas.getContext('2d')
        if (!ctx) throw new Error(translateGlobal('components.supporting.utils.scene.image.split.80340357'))
        ctx.drawImage(img, sx, sy, sw, sh, 0, 0, sw, sh)
        const label = (quadrantLabels[i] ?? `part${i + 1}`).replace(/[^\w\u4e00-\u9fa5-]+/g, '_')
        files.push(await canvasToPngFile(canvas, `${safeBase}_${label}.png`))
    }

    return files
}

export async function splitSceneImageIntoFourFiles(
    imageUrl: string,
    baseName = 'scene-split',
    options?: SplitSceneImageOptions
): Promise<File[]> {
    const img = await resolveImageForCanvas(imageUrl, options)
    return splitLoadedImageIntoFourFiles(img, baseName)
}
