'use client'

import {translate as translateGlobal} from '@/locales'
import {fetchMediaBlob} from '@/utils/media-fetch'
import {withAppBasePath} from '@/utils/app-base-path'

const IMGLY_DATA_VERSION = '1.7.0'
const pending = new Map<string, {resolve: (blob: Blob) => void; reject: (error: Error) => void}>()
let worker: Worker | null = null
let sequence = 0

function publicPath(): string {
    return new URL(
        withAppBasePath(`/vendor/imgly/background-removal/${IMGLY_DATA_VERSION}/`),
        window.location.origin
    ).toString()
}

function getWorker(): Worker | null {
    if (typeof Worker === 'undefined') return null
    if (worker) return worker
    worker = new Worker(new URL('./image-matting.worker.ts', import.meta.url), {type: 'module'})
    worker.onmessage = (event: MessageEvent<{id: string; blob?: Blob; error?: string}>) => {
        const request = pending.get(event.data.id)
        if (!request) return
        pending.delete(event.data.id)
        if (event.data.blob) request.resolve(event.data.blob)
        else
            request.reject(
                new Error(event.data.error || translateGlobal('components.utils.studio.image-matting.c7c3a5ec'))
            )
    }
    worker.onerror = (event) => {
        const error = new Error(event.message || translateGlobal('components.utils.studio.image-matting.5439f8ee'))
        pending.forEach((request) => request.reject(error))
        pending.clear()
        worker?.terminate()
        worker = null
    }
    return worker
}

async function removeInWorker(blob: Blob): Promise<Blob> {
    const active = getWorker()
    if (!active) {
        const {removeBackground} = await import('@imgly/background-removal')
        return removeBackground(blob, {
            publicPath: publicPath(),
            model: 'isnet',
            device: 'gpu',
            output: {format: 'image/png', quality: 1}
        })
    }
    const id = `matting-${Date.now()}-${++sequence}`
    return new Promise<Blob>((resolve, reject) => {
        pending.set(id, {resolve, reject})
        active.postMessage({id, blob, publicPath: publicPath()})
    })
}

export async function removeImageBackgroundToFile(mediaUrl: string, fileBaseName: string): Promise<File> {
    const blob = await fetchMediaBlob(mediaUrl)
    if (!blob) throw new Error(translateGlobal('components.utils.studio.image-matting.b8616190'))
    try {
        const result = await removeInWorker(blob)
        return new File([result], `${fileBaseName}-matting.png`, {type: 'image/png'})
    } catch (error: unknown) {
        const detail = String((error as Error)?.message || error || '')
        if (/fetch|network|failed to load|resource/i.test(detail)) {
            throw new Error(translateGlobal('components.utils.studio.image-matting.cabbe1b2'))
        }
        throw error
    }
}
