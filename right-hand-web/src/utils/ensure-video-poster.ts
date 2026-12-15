import {captureVideoPosterBlobWithRetry} from '@/utils/video-poster-capture'
import {getVideoPosterObjectUrlFromMemory, persistVideoPoster, resolveVideoPosterBlob} from '@/utils/video-poster-cache'
import {createVideoPosterQueue, type VideoPosterQueue} from '@/utils/video-poster-queue'

export const VIDEO_POSTER_PRIORITY = {
    activeTab: 100,
    selectedHistory: 90,
    tab: 50,
    history: 10
} as const

let sharedQueue: VideoPosterQueue | null = null

function getQueue(): VideoPosterQueue {
    if (!sharedQueue) {
        sharedQueue = createVideoPosterQueue({
            capture: (url) => captureVideoPosterBlobWithRetry(url)
        })
    }
    return sharedQueue
}

export function peekVideoPosterObjectUrl(videoUrl: string): string {
    return getVideoPosterObjectUrlFromMemory(videoUrl)
}

export async function ensureVideoPosterObjectUrl(
    videoUrl: string,
    priority: number = VIDEO_POSTER_PRIORITY.history
): Promise<string> {
    const url = String(videoUrl || '').trim()
    if (!url) return ''

    const mem = getVideoPosterObjectUrlFromMemory(url)
    if (mem) return mem

    const fromStore = await resolveVideoPosterBlob(url)
    if (fromStore) {
        return persistVideoPoster(url, fromStore)
    }

    const captured = await getQueue().enqueue(url, priority)
    if (!captured) return ''
    return persistVideoPoster(url, captured)
}

export function cancelPendingVideoPosters(videoUrls: string[]) {
    getQueue().cancel(videoUrls)
}

export function __resetEnsureVideoPosterForTests() {
    sharedQueue = null
}
