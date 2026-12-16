'use client'

import {translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import {triggerBrowserBlobDownload} from '@/utils/business/compose'

type FetchLike = (input: RequestInfo | URL, init?: RequestInit) => Promise<Response>

const MIME_EXTENSION: Record<string, string> = {
    'image/jpeg': '.jpg',
    'image/png': '.png',
    'image/webp': '.webp',
    'image/gif': '.gif',
    'image/svg+xml': '.svg',
    'video/mp4': '.mp4',
    'video/webm': '.webm',
    'video/quicktime': '.mov',
    'audio/mpeg': '.mp3',
    'audio/wav': '.wav',
    'audio/ogg': '.ogg'
}

let downloadMessageSequence = 0

function extensionFromUrl(url: string): string {
    try {
        const pathname = new URL(url, typeof window === 'undefined' ? 'http://localhost' : window.location.href)
            .pathname
        const match = /\.(jpe?g|png|webp|gif|svg|mp4|webm|mov|m4v|avi|mkv|mp3|wav|ogg)$/i.exec(pathname)
        return match ? `.${match[1]!.toLowerCase().replace('jpeg', 'jpg')}` : ''
    } catch {
        return ''
    }
}

function filenameFromContentDisposition(header: string | null): string {
    if (!header) return ''
    const utf8 = /filename\*=UTF-8''([^;]+)/i.exec(header)
    if (utf8?.[1]) {
        try {
            return decodeURIComponent(utf8[1].trim().replace(/^"|"$/g, ''))
        } catch {
            return utf8[1].trim().replace(/^"|"$/g, '')
        }
    }
    return /filename="?([^";]+)"?/i.exec(header)?.[1]?.trim() || ''
}

export function resolveMediaDownloadFilename(input: {
    requestedName?: string | null
    responseName?: string | null
    url: string
    mimeType?: string | null
}): string {
    const original =
        String(
            input.requestedName ||
                input.responseName ||
                translateGlobal('components.supporting.utils.media.file.download.f5d76983')
        ).trim() || translateGlobal('components.supporting.utils.media.file.download.f5d76983')
    const safeName =
        original.replace(/[<>:"/\\|?*\u0000-\u001f]/g, '_').replace(/[. ]+$/g, '') ||
        translateGlobal('components.supporting.utils.media.file.download.f5d76983')
    if (/\.(jpe?g|png|webp|gif|svg|mp4|webm|mov|m4v|avi|mkv|mp3|wav|ogg)$/i.test(safeName)) {
        return safeName
    }
    const mime = String(input.mimeType || '')
        .split(';')[0]!
        .trim()
        .toLowerCase()
    return `${safeName}${extensionFromUrl(input.url) || MIME_EXTENSION[mime] || ''}`
}

export async function fetchRemoteMediaBlob(
    url: string,
    fetcher: FetchLike = fetch
): Promise<{blob: Blob; responseName: string}> {
    const normalizedUrl = String(url || '').trim()
    if (!normalizedUrl) throw new Error(translateGlobal('components.supporting.utils.media.file.download.a5b30776'))

    const response = await fetcher(normalizedUrl, {
        credentials: 'same-origin'
    })
    if (!response.ok)
        throw new Error(
            translateGlobal('components.supporting.utils.media.file.download.ef06c7de', {p0: response.status ?? ''})
        )

    const blob = await response.blob()
    if (!blob.size) throw new Error(translateGlobal('components.supporting.utils.media.file.download.b4dc66e2'))
    return {
        blob,
        responseName: filenameFromContentDisposition(response.headers.get('content-disposition'))
    }
}

export async function downloadMediaFile(url: string, requestedName?: string | null): Promise<string> {
    if (typeof document === 'undefined')
        throw new Error(translateGlobal('components.supporting.utils.media.file.download.a4725765'))
    const {blob, responseName} = await fetchRemoteMediaBlob(url)
    const filename = resolveMediaDownloadFilename({
        requestedName,
        responseName,
        url,
        mimeType: blob.type
    })
    triggerBrowserBlobDownload(blob, filename)
    return filename
}

export async function downloadMediaFileWithToast(
    url: string,
    requestedName?: string | null,
    mediaLabel = translateGlobal('components.supporting.utils.media.file.download.116cc26f')
): Promise<boolean> {
    const key = `media-download-${Date.now()}-${downloadMessageSequence++}`
    message.loading({
        content: translateGlobal('components.supporting.utils.media.file.download.d4c876b0', {p0: mediaLabel ?? ''}),
        key,
        duration: 0
    })
    try {
        await downloadMediaFile(url, requestedName)
        message.success({
            content: translateGlobal('components.supporting.utils.media.file.download.a1579e71', {
                p0: mediaLabel ?? ''
            }),
            key,
            duration: 2
        })
        return true
    } catch (error: unknown) {
        const cause = error as {message?: string}
        message.error({
            content:
                cause?.message ||
                translateGlobal('components.supporting.utils.media.file.download.d1674097', {p0: mediaLabel ?? ''}),
            key,
            duration: 3
        })
        return false
    }
}
