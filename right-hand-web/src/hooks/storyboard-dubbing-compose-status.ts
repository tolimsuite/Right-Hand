import {translate as translateGlobal} from '@/locales'
import type {ComposeStatusResult} from '@/types/business-api'

export function normalizeComposeStatus(status: string | null | undefined): string {
    return String(status || '')
        .trim()
        .toUpperCase()
}

export function resolveDubbingDetailStatus(content: Record<string, unknown> | null | undefined): string {
    return String(content?.status || '')
        .trim()
        .toUpperCase()
}

export function resolveDubbingOutputUrl(
    detail: {videoUrl?: string | null; audioUrl?: string | null},
    lipSync: boolean
): string {
    const videoUrl = String(detail.videoUrl || '').trim()
    const audioUrl = String(detail.audioUrl || '').trim()
    if (lipSync && videoUrl) return videoUrl
    if (videoUrl) return videoUrl
    if (audioUrl) return audioUrl
    return ''
}

export function resolveComposeProgressMessage(status: ComposeStatusResult): string {
    const normalizedStatus = normalizeComposeStatus(status.status)
    if (normalizedStatus === 'VOICING') {
        const total = Number(status.audioTotal) || 0
        const done = Number(status.audioSucceeded) || 0
        return total > 0
            ? translateGlobal('components.supporting.hooks.storyboard.dubbing.compose.status.dd533ae2', {
                  p0: done ?? '',
                  p1: total ?? ''
              })
            : translateGlobal('components.supporting.hooks.storyboard.dubbing.compose.status.965e7a1b')
    }
    if (normalizedStatus === 'COMPOSING')
        return translateGlobal('components.supporting.hooks.storyboard.dubbing.compose.status.c0f36c72')
    if (normalizedStatus === 'SUCCEEDED')
        return translateGlobal('components.supporting.hooks.storyboard.dubbing.compose.status.a1e22007')
    if (normalizedStatus === 'FAILED')
        return String(
            status.errorMessage ||
                translateGlobal('components.supporting.hooks.storyboard.dubbing.compose.status.659acc9e')
        )
    return translateGlobal('components.supporting.hooks.storyboard.dubbing.compose.status.71f566d2')
}
