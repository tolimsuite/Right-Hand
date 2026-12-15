import {translate as translateGlobal} from '@/locales'
import {diagnosticFetch} from '@/utils/error-diagnostics'
import type {
    ApiEnvelope,
    ComposeAcceptResult,
    ComposeStatusRequest,
    ComposeStatusResult,
    EpisodeExportRequest,
    EpisodeExportResult,
    EpisodeExportStatusRequest,
    EpisodeExportStatusResult,
    EpisodeFinalVideoDownloadRequest,
    EpisodeSegmentVideosRequest,
    EpisodeSegmentVideosResult,
    EpisodeSegmentZipDownloadRequest,
    EpisodeTimelineGetRequest,
    EpisodeTimelineResult,
    EpisodeTimelineSaveRequest,
    StoryboardComposeRequest
} from '@/types/business-api'
import {
    buildUserApiAuthHeaders,
    openRechargeModalFromInsufficientBalance,
    request,
    resolveClientApiUrl
} from '@/utils/api'
import {unwrap} from '@/utils/business/shared'
import {isInsufficientBalanceMessage} from '@/utils/insufficient-balance-recharge'
import {createTrackedObjectUrl, revokeObjectUrl} from '@/utils/object-url'

export async function userComposeVoiceover(
    body: StoryboardComposeRequest
): Promise<ComposeAcceptResult> {
    const res = await request.post<ApiEnvelope<ComposeAcceptResult>>(
        '/api/user/compose/voiceover',
        body
    )
    return unwrap(res)
}

export async function userComposeStatus(
    body: ComposeStatusRequest
): Promise<ComposeStatusResult> {
    const res = await request.post<ApiEnvelope<ComposeStatusResult>>(
        '/api/user/compose/status',
        body
    )
    return unwrap(res)
}

export async function userEpisodeExport(body: EpisodeExportRequest): Promise<EpisodeExportResult> {
    const res = await request.post<ApiEnvelope<EpisodeExportResult>>('/api/user/episode/export', body)
    return unwrap(res)
}

export async function userEpisodeExportStatus(
    body: EpisodeExportStatusRequest
): Promise<EpisodeExportStatusResult> {
    const res = await request.post<ApiEnvelope<EpisodeExportStatusResult>>(
        '/api/user/episode/export/status',
        body
    )
    return unwrap(res)
}

export async function userEpisodeTimelineGet(
    body: EpisodeTimelineGetRequest
): Promise<EpisodeTimelineResult> {
    const res = await request.post<ApiEnvelope<EpisodeTimelineResult>>(
        '/api/user/episode/timeline/get',
        body
    )
    return unwrap(res)
}

export async function userEpisodeTimelineSave(
    body: EpisodeTimelineSaveRequest
): Promise<EpisodeTimelineResult> {
    const res = await request.post<ApiEnvelope<EpisodeTimelineResult>>(
        '/api/user/episode/timeline/save',
        body
    )
    return unwrap(res)
}

export async function userEpisodeExportSegments(
    body: EpisodeSegmentVideosRequest
): Promise<EpisodeSegmentVideosResult> {
    const res = await request.post<ApiEnvelope<EpisodeSegmentVideosResult>>(
        '/api/user/episode/export/segments',
        body
    )
    return unwrap(res)
}

export async function userEpisodeExportSegmentsZip(
    body: EpisodeSegmentZipDownloadRequest
): Promise<{ blob: Blob; filename: string }> {
    const url = resolveClientApiUrl('/api/user/episode/export/segments/zip')
    const res = await diagnosticFetch(url, {
        method: 'POST',
        headers: {
            ...buildUserApiAuthHeaders(),
            'Content-Type': 'application/json',
            Accept: 'application/zip, application/json'
        },
        body: JSON.stringify({
            projectId: body.projectId,
            episodeId: body.episodeId,
            includeImages: body.includeImages ?? true,
            includeVideos: body.includeVideos ?? true,
            includeAudios: body.includeAudios ?? true,
            includeSubtitles: body.includeSubtitles ?? true
        })
    })

    const contentType = String(res.headers.get('content-type') || '').toLowerCase()
    if (!res.ok || contentType.includes('application/json')) {
        let msg = translateGlobal('components.supporting.utils.business.compose.361f8bf4')
        try {
            const data = (await res.json()) as { msg?: string; message?: string; code?: number }
            msg = String(data?.msg || data?.message || msg)
            if (isInsufficientBalanceMessage(msg)) {
                openRechargeModalFromInsufficientBalance(msg)
            }
        } catch {
        }
        throw new Error(msg)
    }

    const blob = await res.blob()
    if (!blob || blob.size <= 0) {
        throw new Error(translateGlobal('components.supporting.utils.business.compose.6113acb8'))
    }

    const headerName =
        String(res.headers.get('download-filename') || '').trim() ||
        parseContentDispositionFilename(res.headers.get('content-disposition'))
    const filename =
        headerName ||
        translateGlobal('components.supporting.utils.business.compose.9c83c15e', {
            p0: (body.projectId) ?? '',
            p1: (body.episodeId) ?? ''
        })

    return {blob, filename}
}

export async function userEpisodeExportDownload(
    body: EpisodeFinalVideoDownloadRequest
): Promise<{ blob: Blob; filename: string }> {
    const url = resolveClientApiUrl('/api/user/episode/export/download')
    const payload: Record<string, number> = {}
    const editorId = Number(body.episodeEditorId)
    if (Number.isFinite(editorId) && editorId > 0) {
        payload.episodeEditorId = editorId
    } else {
        const projectId = Number(body.projectId)
        const episodeId = Number(body.episodeId)
        if (!Number.isFinite(projectId) || projectId <= 0) {
            throw new Error(translateGlobal('components.supporting.utils.business.compose.4daaed15'))
        }
        payload.projectId = projectId
        payload.episodeId = Number.isFinite(episodeId) && episodeId >= 0 ? episodeId : 0
    }

    const res = await diagnosticFetch(url, {
        method: 'POST',
        headers: {
            ...buildUserApiAuthHeaders(),
            'Content-Type': 'application/json',
            Accept: 'video/mp4, application/json'
        },
        body: JSON.stringify(payload)
    })

    const contentType = String(res.headers.get('content-type') || '').toLowerCase()
    if (!res.ok || contentType.includes('application/json')) {
        let msg = translateGlobal('components.supporting.utils.business.compose.2da7c8a3')
        try {
            const data = (await res.json()) as { msg?: string; message?: string; code?: number }
            msg = String(data?.msg || data?.message || msg)
            if (isInsufficientBalanceMessage(msg)) {
                openRechargeModalFromInsufficientBalance(msg)
            }
        } catch {
        }
        throw new Error(msg)
    }

    const blob = await res.blob()
    if (!blob || blob.size <= 0) {
        throw new Error(translateGlobal('components.supporting.utils.business.compose.1c908839'))
    }

    const headerName =
        String(res.headers.get('download-filename') || '').trim() ||
        parseContentDispositionFilename(res.headers.get('content-disposition'))
    const filename = headerName || translateGlobal('components.supporting.utils.business.compose.d82c2b43', {p0: (payload.projectId ?? payload.episodeEditorId) ?? ''})

    return {blob, filename}
}

function parseContentDispositionFilename(raw: string | null): string {
    const header = String(raw || '')
    if (!header) return ''
    const utf8 = /filename\*=UTF-8''([^;]+)/i.exec(header)
    if (utf8?.[1]) {
        try {
            return decodeURIComponent(utf8[1].trim().replace(/^"|"$/g, ''))
        } catch {
            return utf8[1].trim()
        }
    }
    const plain = /filename="?([^";]+)"?/i.exec(header)
    return plain?.[1]?.trim() || ''
}

export function triggerBrowserBlobDownload(blob: Blob, filename: string) {
    if (typeof document === 'undefined') return
    const href = createTrackedObjectUrl(blob)
    const a = document.createElement('a')
    a.href = href
    a.download = filename || 'download.zip'
    a.rel = 'noopener'
    a.style.display = 'none'
    document.body.appendChild(a)
    a.click()
    window.setTimeout(() => {
        try {
            a.remove()
            revokeObjectUrl(href)
        } catch {
        }
    }, 2_000)
}
