import {translate as translateGlobal} from '@/locales'

export function getVideoDurationSeconds(source: File | string): Promise<number> {
    return new Promise((resolve, reject) => {
        let objectUrl: string | null = null
        let videoSrc = ''

        if (typeof source === 'string') {
            videoSrc = source.trim()
            if (!videoSrc) {
                reject(new Error(translateGlobal('components.supporting.utils.get.video.duration.seconds.6610390c')))
                return
            }
        } else if (source instanceof File) {
            objectUrl = URL.createObjectURL(source)
            videoSrc = objectUrl
        } else {
            reject(new Error(translateGlobal('components.supporting.utils.get.video.duration.seconds.864599fe')))
            return
        }

        const video = document.createElement('video')
        video.preload = 'metadata'
        video.muted = true
        video.playsInline = true

        let settled = false

        const cleanup = () => {
            video.removeEventListener('loadedmetadata', onLoaded)
            video.removeEventListener('error', onError)
            try {
                video.pause()
                video.removeAttribute('src')
                video.load()
            } catch {}
            if (objectUrl) {
                URL.revokeObjectURL(objectUrl)
                objectUrl = null
            }
        }

        const finish = (fn: () => void) => {
            if (settled) return
            settled = true
            cleanup()
            fn()
        }

        const onLoaded = () => {
            const duration = Number(video.duration)
            if (Number.isFinite(duration) && duration > 0) {
                finish(() => resolve(duration))
                return
            }
            finish(() =>
                reject(new Error(translateGlobal('components.supporting.utils.get.video.duration.seconds.47c7edfc')))
            )
        }

        const onError = () => {
            finish(() =>
                reject(new Error(translateGlobal('components.supporting.utils.get.video.duration.seconds.ff871687')))
            )
        }

        video.addEventListener('loadedmetadata', onLoaded, {once: true})
        video.addEventListener('error', onError, {once: true})
        video.src = videoSrc
        video.load()
    })
}

export function toVideoDurationSecondsInt(raw: unknown): number | null {
    const n = Number(raw)
    if (!Number.isFinite(n) || n <= 0) return null
    return Math.max(1, Math.floor(n))
}
