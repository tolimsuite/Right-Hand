import {translate as translateGlobal} from '@/locales'
import type {RouteLikeLocation} from '@/types/route-like'
import {type CreationStoreState, liveGenScopeKeyFromIds, useCreationStore} from '@/stores/canvas/creation'
import {openRechargeModalFromInsufficientBalance} from '@/utils/api'
import {userEpisodeExport, userEpisodeExportStatus} from '@/utils/business-api'
import {resolveExportPlaybackUrl} from '@/utils/project-audit'
import {resolveStoryScriptSaveContext} from '@/utils/story-script-save-context'
import {
    mapTimelineToExportGroups,
    mapUiTimelineToServer,
    type PreviewAudioItem,
    type PreviewSubtitleItem,
    type PreviewVideoClip
} from '@/utils/episode-timeline-map'
import type {TimelineData} from '@/types/business-api'
import {clampEpisodeExportProgressPercent, EPISODE_EXPORT_COMPLETE_HOLD_MS} from '@/utils/episode-export-progress'

export {downloadExportedFinalVideo, openExportedVideo} from './episode-video-download'

const EXPORT_STATUS_POLL_MS = 10_000
const EXPORT_STATUS_MAX_WAIT_MS = 45 * 60 * 1000

export type EpisodeVideoExportTimelinePayload = {
    videoClips: PreviewVideoClip[]
    voiceItems: PreviewAudioItem[]
    subtitleItems: PreviewSubtitleItem[]
    musicItems: PreviewAudioItem[]
    videoVolumePreset: Record<string, number>
    globalBgm?: string
}

export type EpisodeVideoExportProgress = {
    message: string
    exportProgress?: number
    exportStatus?: number
}

export type EpisodeVideoExportOutcome = {
    videoUrl: string
    coverUrl?: string | null
    episodeEditorId: number
    needReaudit?: boolean
    pendingVideoUrl?: string | null
    finalVideoUrl?: string | null
}

export class EpisodeExportFollowPausedError extends Error {
    constructor(message = 'EPISODE_EXPORT_FOLLOW_PAUSED') {
        super(message)
        this.name = 'EpisodeExportFollowPausedError'
    }
}

export class EpisodeExportFollowIncompleteError extends Error {
    constructor(message = 'EPISODE_EXPORT_FOLLOW_INCOMPLETE') {
        super(message)
        this.name = 'EpisodeExportFollowIncompleteError'
    }
}

export function isEpisodeExportFollowPausedError(e: unknown): boolean {
    return (
        e instanceof EpisodeExportFollowPausedError ||
        (e instanceof Error && e.name === 'EpisodeExportFollowPausedError')
    )
}

export function isEpisodeExportFollowIncompleteError(e: unknown): boolean {
    return (
        e instanceof EpisodeExportFollowIncompleteError ||
        (e instanceof Error && e.name === 'EpisodeExportFollowIncompleteError')
    )
}

export function shouldKeepEpisodeExportFollowTask(e: unknown): boolean {
    return isEpisodeExportFollowPausedError(e) || isEpisodeExportFollowIncompleteError(e)
}

function normalizeMediaUrl(url: unknown): string {
    const raw = String(url || '').trim()
    if (!raw) return ''
    if (/^(blob:|data:)/i.test(raw)) return ''
    if (/\/blob:/i.test(raw) || /^https?:\/\/[^/]+\/blob:/i.test(raw)) return ''
    return raw
}

function buildCanonicalTimeline(
    payload: EpisodeVideoExportTimelinePayload,
    resolution: 'SD' | 'HD' | 'FHD' | '2K' | '4K'
): TimelineData {
    const timeline = mapUiTimelineToServer(payload, {resolution})
    const explicitBgmUrl = normalizeMediaUrl(payload.globalBgm)
    if (explicitBgmUrl) {
        timeline.bgm.url = explicitBgmUrl
    }
    return timeline
}

function buildExportStatusQuery(payload: {episodeEditorId?: number | null; projectId?: number; episodeId?: number}) {
    const episodeEditorId = Number(payload.episodeEditorId)
    if (Number.isFinite(episodeEditorId) && episodeEditorId > 0) {
        return {episodeEditorId}
    }
    const projectId = Number(payload.projectId)
    const episodeId = Number(payload.episodeId)
    if (!Number.isFinite(projectId) || projectId <= 0) {
        throw new Error(translateGlobal('components.supporting.hooks.use.episode.video.export.6b8faf4b'))
    }
    if (!Number.isFinite(episodeId) || episodeId < 0) {
        throw new Error(translateGlobal('components.supporting.hooks.use.episode.video.export.83b999e2'))
    }
    return {projectId, episodeId}
}

export async function resolveEpisodeEditorId(
    projectId: number,
    episodeId: number,
    existingId?: number | null
): Promise<number | null> {
    const cached = Number(existingId)
    if (Number.isFinite(cached) && cached > 0) return cached
    try {
        const status = await userEpisodeExportStatus({projectId, episodeId})
        const id = Number(status.episodeEditorId)
        return Number.isFinite(id) && id > 0 ? id : null
    } catch {
        return null
    }
}

function mapExportStatusToOutcome(status: {
    episodeEditorId: number
    exportStatus: number
    finalVideoUrl?: string | null
    coverUrl?: string | null
    pendingVideoUrl?: string | null
    needReaudit?: boolean
    errorMsg?: string | null
}): EpisodeVideoExportOutcome {
    const episodeEditorId = Number(status.episodeEditorId)
    const exportStatus = Number(status.exportStatus)
    if (exportStatus === 3) {
        throw new Error(
            String(status.errorMsg || '').trim() ||
                translateGlobal('components.supporting.hooks.use.episode.video.export.0b4a0201')
        )
    }
    if (exportStatus !== 2) {
        throw new EpisodeExportFollowIncompleteError(
            translateGlobal('components.supporting.hooks.use.episode.video.export.369b9cfe')
        )
    }
    const videoUrl = resolveExportPlaybackUrl(status)
    if (!videoUrl) throw new Error(translateGlobal('components.supporting.hooks.use.episode.video.export.a0b3a789'))
    return {
        videoUrl,
        coverUrl: status.coverUrl ?? null,
        episodeEditorId,
        needReaudit: Boolean(status.needReaudit),
        pendingVideoUrl: normalizeMediaUrl(status.pendingVideoUrl) || null,
        finalVideoUrl: normalizeMediaUrl(status.finalVideoUrl) || null
    }
}

async function fetchExportStatusOnce(payload: {
    episodeEditorId?: number | null
    projectId?: number
    episodeId?: number
}) {
    return userEpisodeExportStatus(buildExportStatusQuery(payload))
}

async function sleepWithAbort(ms: number, signal?: AbortSignal): Promise<void> {
    if (signal?.aborted) throw new EpisodeExportFollowPausedError()
    await new Promise<void>((resolve, reject) => {
        const timer = setTimeout(() => {
            signal?.removeEventListener('abort', onAbort)
            resolve()
        }, ms)
        const onAbort = () => {
            clearTimeout(timer)
            signal?.removeEventListener('abort', onAbort)
            reject(new EpisodeExportFollowPausedError())
        }
        if (signal) {
            signal.addEventListener('abort', onAbort, {once: true})
        }
    })
}

export async function followEpisodeExportViaStatus(payload: {
    episodeEditorId?: number | null
    projectId?: number
    episodeId?: number
    onProgress?: (progress: EpisodeVideoExportProgress) => void
    signal?: AbortSignal
}): Promise<EpisodeVideoExportOutcome> {
    const hasEditor = Number.isFinite(Number(payload.episodeEditorId)) && Number(payload.episodeEditorId) > 0
    const hasProjectEpisode =
        Number.isFinite(Number(payload.projectId)) &&
        Number(payload.projectId) > 0 &&
        Number.isFinite(Number(payload.episodeId)) &&
        Number(payload.episodeId) >= 0
    if (!hasEditor && !hasProjectEpisode) {
        throw new Error(translateGlobal('components.supporting.hooks.use.episode.video.export.691793ad'))
    }

    const query = {
        episodeEditorId: payload.episodeEditorId,
        projectId: payload.projectId,
        episodeId: payload.episodeId
    }
    const store = useCreationStore.getState()

    payload.onProgress?.({
        message: translateGlobal('components.supporting.hooks.use.episode.video.export.c0f36c72'),
        exportStatus: 1
    })

    const startedAt = Date.now()
    while (true) {
        if (payload.signal?.aborted) {
            throw new EpisodeExportFollowPausedError()
        }

        const status = await fetchExportStatusOnce(query)
        if (payload.signal?.aborted) {
            throw new EpisodeExportFollowPausedError()
        }

        const statusEditorId = Number(status.episodeEditorId)
        if (Number.isFinite(statusEditorId) && statusEditorId > 0) {
            query.episodeEditorId = statusEditorId
            store.setCurrentMediaContext({episodeEditorId: statusEditorId})
        }

        const exportStatus = Number(status.exportStatus)
        const percent = clampEpisodeExportProgressPercent(status.exportProgress, exportStatus)

        if (exportStatus === 2) {
            payload.onProgress?.({
                message: status.needReaudit
                    ? translateGlobal('components.supporting.hooks.use.episode.video.export.d2e0f09a')
                    : translateGlobal('components.supporting.hooks.use.episode.video.export.a1e22007'),
                exportProgress: 100,
                exportStatus: 2
            })
            await sleepWithAbort(EPISODE_EXPORT_COMPLETE_HOLD_MS, payload.signal)
            return mapExportStatusToOutcome(status)
        }

        if (exportStatus === 3) {
            return mapExportStatusToOutcome(status)
        }

        if (exportStatus === 0) {
            throw new Error(
                String(status.errorMsg || '').trim() ||
                    translateGlobal('components.supporting.hooks.use.episode.video.export.81fc0ed7')
            )
        }

        if (exportStatus !== 1) {
            throw new Error(
                translateGlobal('components.supporting.hooks.use.episode.video.export.c65d7cd3', {
                    p0: exportStatus ?? ''
                })
            )
        }

        const progressText = percent != null ? ` ${Math.floor(percent)}%` : ''
        payload.onProgress?.({
            message: translateGlobal('components.supporting.hooks.use.episode.video.export.bfa48ac0', {
                p0: progressText ?? ''
            }),
            exportProgress: percent,
            exportStatus: 1
        })

        if (Date.now() - startedAt >= EXPORT_STATUS_MAX_WAIT_MS) {
            throw new EpisodeExportFollowIncompleteError(
                translateGlobal('components.supporting.hooks.use.episode.video.export.09a87da7')
            )
        }

        await sleepWithAbort(EXPORT_STATUS_POLL_MS, payload.signal)
    }
}

export async function followEpisodeExportViaSse(
    payload: Parameters<typeof followEpisodeExportViaStatus>[0] & {taskId?: number}
): Promise<EpisodeVideoExportOutcome> {
    return followEpisodeExportViaStatus(payload)
}

export async function exportEpisodeVideoFromTimeline(opts: {
    store?: CreationStoreState
    route: RouteLikeLocation
    timeline: EpisodeVideoExportTimelinePayload
    resolution?: 'SD' | 'HD' | 'FHD' | '2K' | '4K'
    forceRecompose?: boolean
    onProgress?: (progress: EpisodeVideoExportProgress) => void
    signal?: AbortSignal
}): Promise<EpisodeVideoExportOutcome> {
    const store = opts.store ?? useCreationStore.getState()
    const ctx = await resolveStoryScriptSaveContext(store, opts.route)
    if (!ctx) {
        throw new Error(translateGlobal('components.supporting.hooks.use.episode.video.export.448acf10'))
    }

    const resolution = opts.resolution ?? 'FHD'
    const timeline = buildCanonicalTimeline(opts.timeline, resolution)
    const {groups, globalBgmUrl} = mapTimelineToExportGroups(timeline)
    if (!groups.length) {
        throw new Error(translateGlobal('components.supporting.hooks.use.episode.video.export.4f742834'))
    }
    const episodeEditorId = await resolveEpisodeEditorId(ctx.projectId, ctx.episodeId, store.currentEpisodeEditorId)
    const scopeKey = liveGenScopeKeyFromIds(ctx.projectId, ctx.episodeId)
    const forceRecompose = opts.forceRecompose === true

    const exportBody: Parameters<typeof userEpisodeExport>[0] = {
        groups,
        globalBgmUrl,
        resolution,
        timelineJson: JSON.stringify(timeline),
        ...(forceRecompose ? {forceRecompose: true} : {})
    }
    if (episodeEditorId) {
        exportBody.episodeEditorId = episodeEditorId
    } else {
        exportBody.projectId = ctx.projectId
        exportBody.episodeId = ctx.episodeId
    }

    try {
        const accepted = await userEpisodeExport(exportBody)
        const acceptedEditorId = Number(accepted.episodeEditorId)
        const reused = Boolean(accepted.reused)
        const acceptedStatus = Number(accepted.exportStatus)
        const editorId = Number.isFinite(acceptedEditorId) && acceptedEditorId > 0 ? acceptedEditorId : episodeEditorId

        if (reused && acceptedStatus === 2) {
            const reusedUrl = normalizeMediaUrl(accepted.finalVideoUrl)
            if (reusedUrl) {
                opts.onProgress?.({
                    message: translateGlobal('components.supporting.hooks.use.episode.video.export.f2f1fbe6'),
                    exportProgress: 100,
                    exportStatus: 2
                })
                await sleepWithAbort(EPISODE_EXPORT_COMPLETE_HOLD_MS, opts.signal)
                store.clearEpisodeExportFollowTask(scopeKey)
                const status = await fetchExportStatusOnce(
                    Number.isFinite(acceptedEditorId) && acceptedEditorId > 0
                        ? {episodeEditorId: acceptedEditorId}
                        : {projectId: ctx.projectId, episodeId: ctx.episodeId}
                )
                return mapExportStatusToOutcome(status)
            }
        }

        if (!editorId && !(ctx.projectId > 0 && ctx.episodeId >= 0)) {
            throw new Error(translateGlobal('components.supporting.hooks.use.episode.video.export.660374c5'))
        }

        if (editorId) {
            store.setCurrentMediaContext({episodeEditorId: editorId})
        }

        store.setEpisodeExportFollowTask(scopeKey, {
            episodeEditorId: editorId,
            active: true
        })

        opts.onProgress?.({
            message: translateGlobal('components.supporting.hooks.use.episode.video.export.c4c00798'),
            exportStatus: acceptedStatus || 1
        })

        try {
            const outcome = await followEpisodeExportViaStatus({
                episodeEditorId: editorId,
                projectId: ctx.projectId,
                episodeId: ctx.episodeId,
                onProgress: opts.onProgress,
                signal: opts.signal
            })
            return outcome
        } catch (e: unknown) {
            if (shouldKeepEpisodeExportFollowTask(e)) {
                throw e
            }
            store.clearEpisodeExportFollowTask(scopeKey)
            throw e
        }
    } catch (e: unknown) {
        if (shouldKeepEpisodeExportFollowTask(e)) throw e
        const err = e as {msg?: string; message?: string}
        const msg =
            String(err?.msg || err?.message || '').trim() ||
            translateGlobal('components.supporting.hooks.use.episode.video.export.a2e00f1a')
        openRechargeModalFromInsufficientBalance(msg)
        throw e
    }
}

export async function fetchEpisodeExportStatusForContext(payload: {
    projectId: number
    episodeId: number
    episodeEditorId?: number | null
}) {
    return userEpisodeExportStatus(
        buildExportStatusQuery({
            projectId: payload.projectId,
            episodeId: payload.episodeId,
            episodeEditorId: payload.episodeEditorId
        })
    )
}
