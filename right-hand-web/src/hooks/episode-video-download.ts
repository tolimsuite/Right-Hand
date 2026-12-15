import {translate as translateGlobal} from '@/locales'
import {triggerBrowserBlobDownload, userEpisodeExportDownload} from '@/utils/business-api'
import {downloadMediaFile} from '@/utils/media-file-download'

function normalizeMediaUrl(url: unknown): string {
    const raw = String(url || '').trim()
    if (!raw || /^(blob:|data:)/i.test(raw) || /\/blob:/i.test(raw)) return ''
    return raw
}

function guessExportFilename(url: string): string {
    try {
        const path = new URL(url, typeof window !== 'undefined' ? window.location.href : undefined)
            .pathname
        const base = path.split('/').pop() || ''
        if (/\.(mp4|mov|webm|mkv|m4v)(\?|$)/i.test(base)) {
            return decodeURIComponent(base.split('?')[0] || base)
        }
    } catch {
    }
    return translateGlobal('components.supporting.hooks.episode.video.download.b6262f6c', {p0: (Date.now()) ?? ''})
}

export async function openExportedVideo(videoUrl: string): Promise<void> {
    const url = normalizeMediaUrl(videoUrl)
    if (!url) throw new Error(translateGlobal('components.supporting.hooks.episode.video.download.c3cbab43'))
    if (typeof window === 'undefined') throw new Error(translateGlobal('components.supporting.hooks.episode.video.download.a4725765'))

    const filename = guessExportFilename(url)
    await downloadMediaFile(url, filename)
}

export async function downloadExportedFinalVideo(payload: {
    episodeEditorId?: number | null
    projectId?: number | null
    episodeId?: number | null
}): Promise<void> {
    if (typeof window === 'undefined') throw new Error(translateGlobal('components.supporting.hooks.episode.video.download.a4725765'))
    const {blob, filename} = await userEpisodeExportDownload({
        episodeEditorId: payload.episodeEditorId,
        projectId: payload.projectId ?? undefined,
        episodeId: payload.episodeId ?? undefined
    })
    triggerBrowserBlobDownload(blob, filename)
}
