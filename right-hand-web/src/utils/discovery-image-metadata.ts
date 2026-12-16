import {translate as translateGlobal} from '@/locales'

export interface DiscoveryImageDimensions {
    mediaWidth: number
    mediaHeight: number
}

function validDimensions(width: number, height: number): DiscoveryImageDimensions | null {
    const mediaWidth = Math.round(width)
    const mediaHeight = Math.round(height)
    return mediaWidth > 0 && mediaHeight > 0 ? {mediaWidth, mediaHeight} : null
}

function readImageElementDimensions(source: string, timeoutMs: number): Promise<DiscoveryImageDimensions> {
    return new Promise((resolve, reject) => {
        if (typeof document === 'undefined' || typeof window === 'undefined') {
            reject(new Error(translateGlobal('components.supporting.utils.discovery.image.metadata.601aae27')))
            return
        }
        const image = document.createElement('img')
        let settled = false
        const finish = (result: DiscoveryImageDimensions | Error) => {
            if (settled) return
            settled = true
            window.clearTimeout(timer)
            image.onload = null
            image.onerror = null
            if (result instanceof Error) reject(result)
            else resolve(result)
        }
        const timer = window.setTimeout(
            () => finish(new Error(translateGlobal('components.supporting.utils.discovery.image.metadata.b3cdb054'))),
            timeoutMs
        )
        image.onload = () => {
            const dimensions = validDimensions(image.naturalWidth, image.naturalHeight)
            finish(
                dimensions ??
                    new Error(translateGlobal('components.supporting.utils.discovery.image.metadata.d556494e'))
            )
        }
        image.onerror = () =>
            finish(new Error(translateGlobal('components.supporting.utils.discovery.image.metadata.173bb539')))
        image.src = source
    })
}

export async function readDiscoveryImageDimensions(file: File, timeoutMs = 15_000): Promise<DiscoveryImageDimensions> {
    if (typeof window !== 'undefined' && typeof window.createImageBitmap === 'function') {
        try {
            const bitmap = await window.createImageBitmap(file)
            try {
                const dimensions = validDimensions(bitmap.width, bitmap.height)
                if (dimensions) return dimensions
            } finally {
                bitmap.close()
            }
        } catch {}
    }
    if (typeof document === 'undefined' || typeof URL === 'undefined') {
        throw new Error(translateGlobal('components.supporting.utils.discovery.image.metadata.601aae27'))
    }
    const objectUrl = URL.createObjectURL(file)
    try {
        return await readImageElementDimensions(objectUrl, timeoutMs)
    } finally {
        URL.revokeObjectURL(objectUrl)
    }
}

export function readDiscoveryImageUrlDimensions(url: string, timeoutMs = 15_000): Promise<DiscoveryImageDimensions> {
    const source = String(url || '').trim()
    if (!source)
        return Promise.reject(
            new Error(translateGlobal('components.supporting.utils.discovery.image.metadata.aa44bdeb'))
        )
    return readImageElementDimensions(source, timeoutMs)
}
