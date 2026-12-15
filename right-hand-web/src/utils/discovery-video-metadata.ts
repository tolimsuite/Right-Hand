import {translate as translateGlobal} from '@/locales'

export interface DiscoveryVideoDimensions {
    mediaWidth: number
    mediaHeight: number
}

export function readDiscoveryVideoDimensions(
    file: File,
    timeoutMs = 15_000
): Promise<DiscoveryVideoDimensions> {
    return new Promise((resolve, reject) => {
        if (typeof document === 'undefined' || typeof URL === 'undefined') {
            reject(new Error(translateGlobal('components.supporting.utils.discovery.video.metadata.fc169595')))
            return
        }

        const video = document.createElement('video')
        const objectUrl = URL.createObjectURL(file)
        let settled = false
        const finish = (
            result: { ok: true; dimensions: DiscoveryVideoDimensions } | { ok: false; error: Error }
        ) => {
            if (settled) return
            settled = true
            window.clearTimeout(timer)
            video.removeAttribute('src')
            video.load()
            URL.revokeObjectURL(objectUrl)
            if (result.ok) resolve(result.dimensions)
            else reject(result.error)
        }
        const timer = window.setTimeout(
            () => finish({
                ok: false,
                error: new Error(translateGlobal('components.supporting.utils.discovery.video.metadata.c9194c8c'))
            }),
            timeoutMs
        )

        video.preload = 'metadata'
        video.muted = true
        video.onloadedmetadata = () => {
            const mediaWidth = Math.round(video.videoWidth)
            const mediaHeight = Math.round(video.videoHeight)
            if (mediaWidth <= 0 || mediaHeight <= 0) {
                finish({
                    ok: false,
                    error: new Error(translateGlobal('components.supporting.utils.discovery.video.metadata.7d9c682f'))
                })
                return
            }
            finish({ok: true, dimensions: {mediaWidth, mediaHeight}})
        }
        video.onerror = () =>
            finish({
                ok: false,
                error: new Error(translateGlobal('components.supporting.utils.discovery.video.metadata.62032233'))
            })
        video.src = objectUrl
    })
}
