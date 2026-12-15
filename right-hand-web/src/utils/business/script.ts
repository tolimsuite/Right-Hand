import {translate as translateGlobal} from '@/locales'
import {request} from '@/utils/api'
import {includesLocalizedText} from '@/utils/localized-text-match'
import {
    extractPaginatedResponse,
    type ListBurstSlot,
    OSS_UPLOAD_TIMEOUT_MS,
    runListDedupe,
    unwrap
} from '@/utils/business/shared'
import type {
    ApiEnvelope,
    ApiListEnvelopeData,
    ScriptDetailByProjectRequest,
    ScriptDetailRow,
    ScriptListRequest,
    ScriptListResult,
    ScriptSaveRequest,
    ScriptSplitConfirmVO,
    ScriptSplitPreviewRequest,
    ScriptSplitPreviewVO,
    ScriptUploadRequest
} from '@/types/business-api'

const scriptDetailInflight = new Map<string, Promise<ScriptDetailRow | null>>()
const scriptDetailBurst: ListBurstSlot<ScriptDetailRow | null> = {current: null}

export function defaultScriptEpisodeKeyword(): string {
    return translateGlobal('components.create.series.script.import.7152a790')
}

function scriptDetailDedupeKey(body: ScriptDetailByProjectRequest): string {
    const pid = body.projectId != null && Number.isFinite(Number(body.projectId)) ? Number(body.projectId) : 0
    const eid = body.episodeId != null && Number.isFinite(Number(body.episodeId)) ? Number(body.episodeId) : 0
    return `${pid}:${eid}`
}

export async function userScriptDetailByProject(
    body: ScriptDetailByProjectRequest,
    options: { force?: boolean } = {}
): Promise<ScriptDetailRow | null> {
    const key = scriptDetailDedupeKey(body)
    const running = scriptDetailInflight.get(key)
    if (running) return running

    const load = async () => {
        try {
            const res = await request.post<ApiEnvelope<ScriptDetailRow>>('/api/user/script/detailByProject', body)
            return unwrap(res)
        } catch (e: unknown) {
            const err = e as { code?: number; msg?: string }
            if (err?.code === 500 && includesLocalizedText(err?.msg, 'components.supporting.utils.business.script.not_found')) {
                return null
            }
            throw e
        }
    }
    if (options.force) scriptDetailBurst.current = null
    return runListDedupe(key, scriptDetailInflight, scriptDetailBurst, load)
}

export async function userScriptSave(body: ScriptSaveRequest): Promise<ScriptDetailRow> {
    const res = await request.post<ApiEnvelope<ScriptDetailRow>>('/api/user/script/save', body)
    return unwrap(res)
}

export async function userScriptAutoSave(body: ScriptSaveRequest): Promise<ScriptDetailRow> {
    const res = await request.post<ApiEnvelope<ScriptDetailRow>>('/api/user/script/autoSave', body)
    return unwrap(res)
}

export async function userScriptList(body: ScriptListRequest): Promise<ScriptListResult> {
    const {pageNum = 1, pageSize = 20, ...query} = body
    const res = await request.post<ApiListEnvelopeData<ScriptDetailRow>>(
        '/api/user/script/list',
        query,
        {params: {pageNum, pageSize}}
    )
    return extractPaginatedResponse<ScriptDetailRow>(res, pageNum, pageSize)
}

export async function userScriptDelete(id: number): Promise<void> {
    await request.post<ApiEnvelope<unknown>>('/api/user/script/delete', {id})
}

export async function userScriptUpload(body: ScriptUploadRequest): Promise<ScriptDetailRow> {
    const fd = new FormData()
    fd.append('file', body.file)
    fd.append('projectId', String(body.projectId))
    if (body.episodeId != null && Number.isFinite(body.episodeId) && body.episodeId > 0) {
        fd.append('episodeId', String(body.episodeId))
    }
    const res = await request.post<ApiEnvelope<ScriptDetailRow>>('/api/user/script/upload', fd, {
        timeout: OSS_UPLOAD_TIMEOUT_MS,
        headers: {'Content-Type': false} as unknown as Record<string, string>
    })
    return unwrap(res)
}

export async function userScriptSplitPreview(
    body: ScriptSplitPreviewRequest
): Promise<ScriptSplitPreviewVO> {
    const res = await request.post<ApiEnvelope<ScriptSplitPreviewVO>>(
        '/api/user/script/split/preview',
        body
    )
    const data = unwrap(res)
    return {
        firstEpisodeNo: data?.firstEpisodeNo,
        totalEpisodes: Number(data?.totalEpisodes) || 0,
        totalCharCount: data?.totalCharCount ?? null,
        episodeKeyword: data?.episodeKeyword ?? null,
        items: Array.isArray(data?.items) ? data.items : []
    }
}

export async function userScriptSplitConfirm(
    body: ScriptSplitPreviewRequest
): Promise<ScriptSplitConfirmVO> {
    const res = await request.post<ApiEnvelope<ScriptSplitConfirmVO>>(
        '/api/user/script/split/confirm',
        body
    )
    const data = unwrap(res)
    return {
        totalEpisodes: Number(data?.totalEpisodes) || 0,
        episodes: Array.isArray(data?.episodes) ? data.episodes : []
    }
}
