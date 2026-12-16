import {translate as translateGlobal} from '@/locales'
import {type CreationStoreState, useCreationStore} from '@/stores/canvas/creation'
import type {
    EpisodeSegmentVideosResult,
    EpisodeSegmentZipDownloadRequest,
    EpisodeTimelineResult,
    TimelineData
} from '@/types/business-api'
import type {RouteLikeLocation} from '@/types/route-like'
import {
    triggerBrowserBlobDownload,
    userEpisodeExportSegments,
    userEpisodeExportSegmentsZip,
    userEpisodeTimelineGet,
    userEpisodeTimelineSave
} from '@/utils/business-api'
import {mapServerTimelineToUi, mapUiTimelineToServer, type PreviewTimelineUiState} from '@/utils/episode-timeline-map'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'

export type EpisodeTimelineLoadOptions = {
    store?: CreationStoreState
    route: RouteLikeLocation
    rebuild?: boolean
    episodeEditorId?: number | null
}

export type EpisodeTimelineSaveUiPayload = {
    videoClips: PreviewTimelineUiState['videoClips']
    voiceItems: PreviewTimelineUiState['voiceItems']
    subtitleItems: PreviewTimelineUiState['subtitleItems']
    musicItems: PreviewTimelineUiState['musicItems']
    videoVolumePreset?: Record<string, number>
    resolution?: string
}

function applyEditorMetaToStore(store: CreationStoreState, result: EpisodeTimelineResult) {
    store.setCurrentMediaContext({
        episodeEditorId: result.episodeEditorId,
        finalVideoUrl: result.finalVideoUrl ?? null,
        exportStatus: result.exportStatus
    })
}

export async function loadEpisodeTimeline(
    opts: EpisodeTimelineLoadOptions
): Promise<{result: EpisodeTimelineResult; ui: PreviewTimelineUiState}> {
    const store = opts.store ?? useCreationStore.getState()
    const ctx = await resolveStoryScriptSaveContext(store, opts.route)
    if (!ctx) throw new Error(translateGlobal('components.supporting.hooks.use.episode.timeline.448acf10'))

    const editorId = Number(opts.episodeEditorId ?? store.currentEpisodeEditorId)
    const body =
        Number.isFinite(editorId) && editorId > 0
            ? {episodeEditorId: editorId, rebuild: Boolean(opts.rebuild)}
            : {
                  projectId: ctx.projectId,
                  episodeId: ctx.episodeId,
                  rebuild: Boolean(opts.rebuild)
              }

    const result = await userEpisodeTimelineGet(body)
    applyEditorMetaToStore(store, result)
    return {result, ui: mapServerTimelineToUi(result.timeline)}
}

export async function saveEpisodeTimelineFromUi(opts: {
    store?: CreationStoreState
    route: RouteLikeLocation
    ui: EpisodeTimelineSaveUiPayload
    previousTimeline?: TimelineData | null
}): Promise<EpisodeTimelineResult> {
    const store = opts.store ?? useCreationStore.getState()
    const ctx = await resolveStoryScriptSaveContext(store, opts.route)
    if (!ctx) throw new Error(translateGlobal('components.supporting.hooks.use.episode.timeline.448acf10'))

    const timeline = mapUiTimelineToServer(opts.ui, {
        resolution: opts.ui.resolution,
        previous: opts.previousTimeline
    })

    const editorId = Number(store.currentEpisodeEditorId)
    const body =
        Number.isFinite(editorId) && editorId > 0
            ? {episodeEditorId: editorId, timeline}
            : {projectId: ctx.projectId, episodeId: ctx.episodeId, timeline}

    const result = await userEpisodeTimelineSave(body)
    applyEditorMetaToStore(store, result)
    return result
}

export function createDebouncedTimelineSaver(delayMs = 2500) {
    let timer: ReturnType<typeof setTimeout> | null = null
    let latest: Parameters<typeof saveEpisodeTimelineFromUi>[0] | null = null
    let inflight: Promise<EpisodeTimelineResult | null> | null = null

    const flush = async (): Promise<EpisodeTimelineResult | null> => {
        if (!latest) return null
        const payload = latest
        latest = null
        try {
            return await saveEpisodeTimelineFromUi(payload)
        } catch (e) {
            latest = payload
            throw e
        }
    }

    return {
        schedule(payload: Parameters<typeof saveEpisodeTimelineFromUi>[0]) {
            latest = payload
            if (timer) clearTimeout(timer)
            timer = setTimeout(() => {
                timer = null
                inflight = flush().catch(() => null)
            }, delayMs)
        },
        async flushNow() {
            if (timer) {
                clearTimeout(timer)
                timer = null
            }
            if (inflight) {
                await inflight
                inflight = null
            }
            return flush()
        },
        cancel() {
            if (timer) clearTimeout(timer)
            timer = null
            latest = null
        }
    }
}

export async function fetchEpisodeExportSegmentsForContext(opts: {
    store?: CreationStoreState
    route: RouteLikeLocation
}): Promise<EpisodeSegmentVideosResult> {
    const store = opts.store ?? useCreationStore.getState()
    const ctx = await resolveStoryScriptSaveContext(store, opts.route)
    if (!ctx) throw new Error(translateGlobal('components.supporting.hooks.use.episode.timeline.448acf10'))
    return userEpisodeExportSegments({
        projectId: ctx.projectId,
        episodeId: ctx.episodeId
    })
}

export async function downloadEpisodeSegmentsZipForContext(
    opts: {
        store?: CreationStoreState
        route: RouteLikeLocation
    } & Partial<
        Pick<EpisodeSegmentZipDownloadRequest, 'includeImages' | 'includeVideos' | 'includeAudios' | 'includeSubtitles'>
    >,
    onProgress?: (message: string) => void
): Promise<{filename: string}> {
    const store = opts.store ?? useCreationStore.getState()
    const ctx = await resolveStoryScriptSaveContext(store, opts.route)
    if (!ctx) throw new Error(translateGlobal('components.supporting.hooks.use.episode.timeline.448acf10'))
    onProgress?.(translateGlobal('components.supporting.hooks.use.episode.timeline.d8ddf8d9'))
    const {blob, filename} = await userEpisodeExportSegmentsZip({
        projectId: ctx.projectId,
        episodeId: ctx.episodeId,
        includeImages: opts.includeImages ?? true,
        includeVideos: opts.includeVideos ?? true,
        includeAudios: opts.includeAudios ?? true,
        includeSubtitles: opts.includeSubtitles ?? true
    })
    onProgress?.(translateGlobal('components.supporting.hooks.use.episode.timeline.6d381751'))
    triggerBrowserBlobDownload(blob, filename)
    return {filename}
}

export async function downloadEpisodeSegmentFiles(
    result: EpisodeSegmentVideosResult,
    onProgress?: (message: string) => void
): Promise<{downloaded: number; skipped: number}> {
    const items = Array.isArray(result.items) ? result.items : []
    let downloaded = 0
    let skipped = 0

    const trigger = (url: string) => {
        const href = String(url || '').trim()
        if (!href || typeof document === 'undefined') return
        const iframe = document.createElement('iframe')
        iframe.style.cssText =
            'position:fixed;width:0;height:0;border:0;opacity:0;pointer-events:none;left:-9999px;top:-9999px'
        iframe.setAttribute('aria-hidden', 'true')
        iframe.src = href
        document.body.appendChild(iframe)
        window.setTimeout(() => {
            try {
                iframe.remove()
            } catch {}
        }, 60_000)
    }

    for (let i = 0; i < items.length; i++) {
        const item = items[i]!
        const order = item.sortOrder ?? i + 1
        const video = String(item.videoUrl || '').trim()
        const audio = String(item.audioUrl || '').trim()

        if (video) {
            onProgress?.(
                translateGlobal('components.supporting.hooks.use.episode.timeline.81961215', {
                    p0: order ?? '',
                    p1: items.length ?? ''
                })
            )
            trigger(video)
            downloaded += 1
            if (audio) {
                await new Promise((r) => setTimeout(r, 400))
                trigger(audio)
                downloaded += 1
            }
        } else {
            skipped += 1
        }

        await new Promise((r) => setTimeout(r, 600))
    }

    return {downloaded, skipped}
}
