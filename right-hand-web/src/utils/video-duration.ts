import {translate as translateGlobal} from '@/locales'
import {toVideoDurationSecondsInt} from './get-video-duration-seconds'

const VIDEO_METADATA_TIMEOUT_MS = 15_000

export function normalizeVideoDurationSeconds(duration: unknown): number {
    const seconds = toVideoDurationSecondsInt(duration)
    if (seconds == null) throw new Error(translateGlobal('components.supporting.utils.video.duration.375b7a00'))
    return seconds
}

export function readVideoDurationSeconds(source: File | string): Promise<number> {
    return new Promise((resolve, reject) => {
        const sourceUrl = typeof source === 'string' ? source.trim() : URL.createObjectURL(source)
        const objectUrl = typeof source === 'string' ? null : sourceUrl
        if (!sourceUrl) {
            reject(new Error(translateGlobal('components.supporting.utils.video.duration.375b7a00')))
            return
        }

        const video = document.createElement('video')
        video.preload = 'metadata'
        video.muted = true
        video.playsInline = true
        let settled = false

        const cleanup = () => {
            window.clearTimeout(timeoutId)
            video.onloadedmetadata = null
            video.onerror = null
            try {
                video.removeAttribute('src')
                video.load()
            } catch {
            }
            if (objectUrl) URL.revokeObjectURL(objectUrl)
        }
        const finish = (callback: () => void) => {
            if (settled) return
            settled = true
            cleanup()
            callback()
        }
        const fail = () => finish(() => reject(new Error(translateGlobal('components.supporting.utils.video.duration.375b7a00'))))
        const timeoutId = window.setTimeout(fail, VIDEO_METADATA_TIMEOUT_MS)

        video.onloadedmetadata = () => {
            try {
                const duration = normalizeVideoDurationSeconds(video.duration)
                finish(() => resolve(duration))
            } catch {
                fail()
            }
        }
        video.onerror = fail
        video.src = sourceUrl
        video.load()
    })
}
