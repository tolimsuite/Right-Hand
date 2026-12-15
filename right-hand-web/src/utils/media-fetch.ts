import {diagnosticFetch} from '@/utils/error-diagnostics'
import {isRejectedMediaContentType, isUsableMediaBlob} from '@/utils/media-blob-guard'
import {inspectMediaUrl} from '@/utils/media-url-policy'

function isSameOriginUrl(url: string): boolean {
    if (typeof window === 'undefined') return true
    try {
        return new URL(url, window.location.href).origin === window.location.origin
    } catch {
        return false
    }
}

export function resolveMediaPlaybackUrl(url: string): string {
    const source = String(url || '').trim()
    return inspectMediaUrl(source).allowed ? source : ''
}

export type VideoFilmstripSource = {
    src: string
    crossOrigin?: 'anonymous'
}

export function resolveVideoFilmstripSource(url: string): VideoFilmstripSource {
    const src = resolveMediaPlaybackUrl(url)
    if (!src || src.startsWith('blob:') || src.startsWith('data:') || isSameOriginUrl(src)) return {src}
    return {src, crossOrigin: 'anonymous'}
}

async function tryFetchMediaBlob(href: string, init?: RequestInit): Promise<Blob | null> {
    try {
        const res = await diagnosticFetch(href, init)
        if (!res.ok) return null
        const contentType = res.headers.get('content-type')
        if (isRejectedMediaContentType(contentType)) return null
        const blob = await res.blob()
        if (!(await isUsableMediaBlob(blob))) return null
        return blob
    } catch {
        init?.signal?.throwIfAborted()
        return null
    }
}

export async function fetchMediaBlob(url: string, signal?: AbortSignal): Promise<Blob | null> {
    signal?.throwIfAborted()
    const source = resolveMediaPlaybackUrl(url)
    return source ? tryFetchMediaBlob(source, {credentials: 'same-origin', signal}) : null
}

export async function fetchMediaStream(url: string): Promise<ReadableStream<Uint8Array> | null> {
    const blob = await fetchMediaBlob(url)
    if (!blob) return null
    return blob.stream() as ReadableStream<Uint8Array>
}
