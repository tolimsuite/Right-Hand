import {isImagePreviewUrl} from '@/components/canvas/node/media-preview'
import {resolveMediaPlaybackUrl} from '@/utils/media-fetch'

export type StudioMentionPreview =
    | { kind: 'empty' }
    | { kind: 'image'; src: string }
    | { kind: 'video'; src: string }

export function resolveStudioMentionPreview(
    mediaKind: string | null | undefined,
    previewUrl: string | null | undefined
): StudioMentionPreview {
    const url = String(previewUrl || '').trim()
    if (!url) return {kind: 'empty'}
    if (mediaKind === 'video' && !isImagePreviewUrl(url)) {
        const playback = resolveMediaPlaybackUrl(url)
        if (!playback) return {kind: 'empty'}
        return {kind: 'video', src: playback.includes('#') ? playback : `${playback}#t=0.1`}
    }
    return {kind: 'image', src: url}
}
