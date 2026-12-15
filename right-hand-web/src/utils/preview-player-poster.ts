import {resolveStoryboardPanelCoverImage} from './storyboard-image-cover'

export type PreviewPosterScriptPanel = {
    id?: number | string | null
    images?: unknown[] | null
    finalImageUrl?: string | null
}

export function resolvePreviewPlayerPosterUrl(opts: {
    storyboardId?: number | null
    clipIndex?: number | null
    scriptPanels?: PreviewPosterScriptPanel[] | null
}): string {
    const panels = Array.isArray(opts.scriptPanels) ? opts.scriptPanels : []
    if (!panels.length) return ''

    const sid = Number(opts.storyboardId)
    let panel: PreviewPosterScriptPanel | null = null
    if (Number.isFinite(sid) && sid > 0) {
        panel = panels.find((p) => Number(p?.id) === sid) ?? null
    }
    if (!panel) {
        const idx = Number(opts.clipIndex)
        if (Number.isFinite(idx) && idx >= 0 && idx < panels.length) {
            panel = panels[idx] ?? null
        }
    }
    if (!panel) return ''

    const cover = resolveStoryboardPanelCoverImage(panel)
    const url = String(cover?.url || cover?.thumbnail || '').trim()
    return url
}

export function shouldShowPreviewReadyOverlay(opts: {
    timelineLoading: boolean
    videoClipCount: number
    hasPlayableAtCurrentTime: boolean
    frameReady: boolean
}): boolean {
    if (opts.frameReady) return false
    if (opts.videoClipCount <= 0) return !!opts.timelineLoading
    if (!opts.hasPlayableAtCurrentTime) return false
    return true
}
