'use client'

import {translate as translateGlobal} from '@/locales'
import {fetchMediaBlob} from '@/utils/media-fetch'

export interface CanvasImageSourceData {
    drawable: CanvasImageSource
    width: number
    height: number
    dispose: () => void
}

export async function loadCanvasImage(url: string, signal?: AbortSignal): Promise<CanvasImageSourceData> {
    const remote = String(url || '').trim()
    if (!remote) throw new Error(translateGlobal('components.utils.studio.canvas.image.load.ad97a528'))
    const blob = await fetchMediaBlob(remote, signal)
    if (!blob) throw new Error(translateGlobal('components.utils.studio.canvas.image.load.b8616190'))
    return decodeCanvasImageBlob(blob)
}

export async function decodeCanvasImageBlob(blob: Blob): Promise<CanvasImageSourceData> {
    if (typeof window !== 'undefined' && typeof window.createImageBitmap === 'function') {
        try {
            const bitmap = await window.createImageBitmap(blob)
            return {
                drawable: bitmap,
                width: bitmap.width,
                height: bitmap.height,
                dispose: () => bitmap.close()
            }
        } catch {}
    }
    if (typeof document === 'undefined' || typeof URL === 'undefined') {
        throw new Error(translateGlobal('components.utils.studio.canvas.image.load.7d67c5b7'))
    }
    const objectUrl = URL.createObjectURL(blob)
    const image = document.createElement('img')
    try {
        await new Promise<void>((resolve, reject) => {
            image.onload = () => resolve()
            image.onerror = () =>
                reject(new Error(translateGlobal('components.utils.studio.canvas.image.load.e29f4940')))
            image.src = objectUrl
        })
        if (image.naturalWidth < 1 || image.naturalHeight < 1) {
            throw new Error(translateGlobal('components.utils.studio.canvas.image.load.3d99c6de'))
        }
        return {
            drawable: image,
            width: image.naturalWidth,
            height: image.naturalHeight,
            dispose: () => URL.revokeObjectURL(objectUrl)
        }
    } catch (error) {
        URL.revokeObjectURL(objectUrl)
        throw error
    }
}
