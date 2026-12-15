import {translate as translateGlobal} from '@/locales'
import type {
    ApiEnvelope,
    RoleVoiceBindingVO,
    UserAssetRow,
    UserAssetRpsAiExtractRequest,
    UserAssetRpsCreateOtherRequest,
    UserAssetRpsCreateRequest,
    UserAssetRpsDeleteBatchData,
    UserAssetRpsDeleteRequest,
    UserAssetRpsFormCreateRequest,
    UserAssetRpsFormImageCreateRequest,
    UserAssetRpsFormImageDeleteRequest,
    UserAssetRpsFormImageListRequest,
    UserAssetRpsFormImageRow,
    UserAssetRpsFormImageUpdateRequest,
    UserAssetRpsFormImageUpscaleRequest,
    UserAssetRpsFormImageUpscaleSubmitData,
    UserAssetRpsFormListRequest,
    UserAssetRpsFormRow,
    UserAssetRpsFormUnuseRequest,
    UserAssetRpsFormUseBatchData,
    UserAssetRpsFormUseRequest,
    UserAssetRpsListRequest,
    UserAssetRpsRow,
    UserAssetRpsSceneImageSplitData,
    UserAssetRpsSceneImageSplitRequest,
    UserAssetRpsUpdateFormRequest,
    UserAssetRpsUpdateMainRequest
} from '@/types/business-api'
import {request} from '@/utils/api'
import {extractDataArray, type ListBurstSlot, runListDedupe, stableRequestKey, unwrap} from '@/utils/business/shared'
import {chunkRpsDeleteIds, mergeRpsDeleteBatchResults} from '@/utils/rps-delete-batch'
import {normalizeUpdateMainRequest} from '@/utils/rps-update-main-payload'

const rpsListInflight = new Map<string, Promise<{ rows: UserAssetRpsRow[]; total: number }>>()
const rpsListBurst: ListBurstSlot<{ rows: UserAssetRpsRow[]; total: number }> = {current: null}

const rpsFormListInflight = new Map<string, Promise<UserAssetRpsFormRow[]>>()
const rpsFormListBurst: ListBurstSlot<UserAssetRpsFormRow[]> = {current: null}

const rpsFormImageListInflight = new Map<string, Promise<UserAssetRpsFormImageRow[]>>()
const rpsFormImageListBurst: ListBurstSlot<UserAssetRpsFormImageRow[]> = {current: null}

export function rpsRowToUserAssetRow(r: UserAssetRpsRow): UserAssetRow {
    const forms = r.forms ?? []
    const first = forms[0]
    const rest = forms.slice(1)
    const extraImages =
        rest
            .map((f) => (f.imageUrl || '').trim())
            .filter(Boolean)
            .join(';') || null
    const intro =
        (typeof r.introduction === 'string' && r.introduction.trim() ? r.introduction.trim() : '') ||
        (typeof first?.introduction === 'string' && first.introduction.trim() ? first.introduction.trim() : '') ||
        (typeof first?.promptText === 'string' && first.promptText.trim() ? first.promptText.trim() : '') ||
        undefined
    return {
        id: r.id,
        assetType: r.assetType,
        assetName: r.assetName,
        personalityDesc: intro,
        refImageUrl: first?.imageUrl ?? null,
        extraImages,
        sourceType: r.sourceType ?? undefined,
        createTime: r.createTime ?? undefined,
        updateTime: r.updateTime ?? undefined
    }
}

export function sortUserAssetRpsRows(rows: UserAssetRpsRow[]): UserAssetRpsRow[] {
    return [...rows].sort((a, b) => {
        const ta = a.createTime || ''
        const tb = b.createTime || ''
        if (ta && tb) return ta.localeCompare(tb)
        return (a.id ?? 0) - (b.id ?? 0)
    })
}

export async function userAssetRpsList(
    body?: UserAssetRpsListRequest
): Promise<{ rows: UserAssetRpsRow[]; total: number }> {
    const reqBody = body ?? {}
    const key = stableRequestKey(reqBody)
    return runListDedupe(key, rpsListInflight, rpsListBurst, async () => {
        const res = await request.post('/api/user/asset/rps/list', reqBody)
        const rows = extractDataArray<UserAssetRpsRow>(res)
        return {rows, total: rows.length}
    })
}

export async function userAssetRpsFormList(
    body: UserAssetRpsFormListRequest = {}
): Promise<UserAssetRpsFormRow[]> {
    const key = stableRequestKey(body)
    return runListDedupe(key, rpsFormListInflight, rpsFormListBurst, async () => {
        const res = await request.post<ApiEnvelope<UserAssetRpsFormRow[]>>('/api/user/asset/rps/form/list', body)
        const data = unwrap(res)
        return Array.isArray(data) ? data : []
    })
}

export function invalidateUserAssetRpsFormListCache() {
    rpsFormListBurst.current = null
    rpsFormListInflight.clear()
}

function invalidateRpsListCache() {
    rpsListInflight.clear()
    rpsListBurst.current = null
}

export async function userAssetRpsCreate(body: UserAssetRpsCreateRequest): Promise<UserAssetRpsRow> {
    try {
        const res = await request.post<ApiEnvelope<UserAssetRpsRow>>('/api/user/asset/rps/create', body)
        return unwrap(res)
    } finally {
        invalidateRpsListCache()
    }
}

export async function userAssetRpsFormCreate(body: UserAssetRpsFormCreateRequest): Promise<UserAssetRpsRow> {
    const res = await request.post<ApiEnvelope<UserAssetRpsRow>>('/api/user/asset/rps/form/create', body)
    const asset = unwrap(res)
    invalidateRpsListCache()
    invalidateUserAssetRpsFormListCache()
    return asset
}

export async function userAssetRpsFormImageCreate(
    body: UserAssetRpsFormImageCreateRequest
): Promise<UserAssetRpsFormImageRow> {
    const res = await request.post<ApiEnvelope<UserAssetRpsFormImageRow>>('/api/user/asset/rps/form-image/create', body)
    invalidateRpsFormImageListCache()
    return unwrap(res)
}

export async function userAssetRpsFormImageUpdate(
    body: UserAssetRpsFormImageUpdateRequest
): Promise<UserAssetRpsFormImageRow> {
    const res = await request.post<ApiEnvelope<UserAssetRpsFormImageRow>>('/api/user/asset/rps/form-image/update', body)
    return unwrap(res)
}

export async function userAssetRpsFormImageList(
    body: UserAssetRpsFormImageListRequest
): Promise<UserAssetRpsFormImageRow[]> {
    const key = stableRequestKey(body)
    return runListDedupe(key, rpsFormImageListInflight, rpsFormImageListBurst, async () => {
        const res = await request.post<ApiEnvelope<UserAssetRpsFormImageRow[]>>('/api/user/asset/rps/form-image/list', body)
        const data = unwrap(res)
        return Array.isArray(data) ? data : []
    })
}

export async function userAssetRpsFormImageDelete(body: UserAssetRpsFormImageDeleteRequest): Promise<void> {
    await request.post<ApiEnvelope<unknown>>('/api/user/asset/rps/form-image/delete', body)
}

function invalidateRpsFormImageListCache() {
    rpsFormImageListInflight.clear()
    rpsFormImageListBurst.current = null
}

export async function userAssetRpsFormImageSceneSplit(
    body: UserAssetRpsSceneImageSplitRequest
): Promise<UserAssetRpsSceneImageSplitData> {
    const res = await request.post<ApiEnvelope<UserAssetRpsSceneImageSplitData>>(
        '/api/user/asset/rps/form-image/scene/split',
        body
    )
    const data = unwrap(res)
    if (data.summary?.successCount > 0) {
        invalidateRpsFormImageListCache()
    }
    return data
}

export async function userAssetRpsFormImageUpscale(
    body: UserAssetRpsFormImageUpscaleRequest
): Promise<UserAssetRpsFormImageUpscaleSubmitData> {
    const res = await request.post<ApiEnvelope<UserAssetRpsFormImageUpscaleSubmitData>>(
        '/api/user/asset/rps/form-image/upscale',
        body
    )
    return unwrap(res)
}

export async function userAssetRpsFormUse(
    body: UserAssetRpsFormUseRequest
): Promise<UserAssetRpsFormUseBatchData | null> {
    const res = await request.post<ApiEnvelope<UserAssetRpsFormUseBatchData>>(
        '/api/user/asset/rps/form/use',
        body
    )
    return unwrap(res) ?? null
}

export async function userAssetRpsFormUnuse(
    body: UserAssetRpsFormUnuseRequest
): Promise<UserAssetRpsFormUseBatchData | null> {
    const res = await request.post<ApiEnvelope<UserAssetRpsFormUseBatchData>>(
        '/api/user/asset/rps/form/unuse',
        body
    )
    return unwrap(res) ?? null
}

export async function userAssetRpsUpdateMain(
    body: UserAssetRpsUpdateMainRequest,
    options?: { createSource?: string | null; isManual?: boolean }
): Promise<UserAssetRpsRow> {
    const payload = normalizeUpdateMainRequest(body, options)
    const res = await request.post<ApiEnvelope<UserAssetRpsRow>>('/api/user/asset/rps/update-main', payload)
    return unwrap(res)
}

export async function userAssetRpsUpdateForm(body: UserAssetRpsUpdateFormRequest): Promise<UserAssetRpsFormRow> {
    const res = await request.post<ApiEnvelope<UserAssetRpsFormRow>>('/api/user/asset/rps/update-form', body)
    return unwrap(res)
}

export async function userAssetRpsDelete(
    body: UserAssetRpsDeleteRequest
): Promise<UserAssetRpsDeleteBatchData | null> {
    const res = await request.post<ApiEnvelope<UserAssetRpsDeleteBatchData>>(
        '/api/user/asset/rps/delete',
        body
    )
    return unwrap(res) ?? null
}

export async function userAssetRpsDeleteBatchByIds(
    assetIds: number[]
): Promise<{
    successIds: number[]
    failCount: number
    failures: Array<{ id?: number | null; reason?: string }>
}> {
    const chunks = chunkRpsDeleteIds(assetIds)
    if (!chunks.length) {
        return {successIds: [], failCount: 0, failures: []}
    }

    const parts: Array<UserAssetRpsDeleteBatchData | null> = []
    for (const chunk of chunks) {
        try {
            parts.push(await userAssetRpsDelete({ids: chunk}))
        } catch (e: unknown) {
            const err = e as { msg?: string; message?: string }
            const reason = String(err?.msg || err?.message || translateGlobal('components.supporting.utils.business.rps.808279a7')).trim() || translateGlobal('components.supporting.utils.business.rps.808279a7')
            parts.push({
                total: chunk.length,
                successCount: 0,
                failCount: chunk.length,
                successIds: [],
                failures: chunk.map((id) => ({id, reason}))
            })
        }
    }

    return mergeRpsDeleteBatchResults(parts)
}

export async function userAssetRpsCreateOther(body: UserAssetRpsCreateOtherRequest): Promise<UserAssetRpsRow> {
    const res = await request.post<ApiEnvelope<UserAssetRpsRow>>('/api/user/asset/rps/create-other', body)
    return unwrap(res)
}

export async function userAssetRpsAiExtract(body: UserAssetRpsAiExtractRequest): Promise<unknown> {
    const res = await request.post<ApiEnvelope<unknown>>('/api/user/asset/rps/ai/extract', body)
    return unwrap(res)
}

export async function userRoleVoiceBind(body: {
    assetId: number
    voiceLibraryId?: number
    personalAudioAssetId?: string
    overrideSpeed?: number
    overridePitch?: number
    overrideEmotion?: string
}): Promise<RoleVoiceBindingVO> {
    const res = await request.post<ApiEnvelope<RoleVoiceBindingVO>>('/api/user/asset/rps/voice/bind', body)
    return unwrap(res)
}

export async function userRoleVoiceQuery(body: { assetId: number }): Promise<RoleVoiceBindingVO | null> {
    const res = await request.post<ApiEnvelope<RoleVoiceBindingVO | null>>(
        '/api/user/asset/rps/voice/query',
        body
    )
    return unwrap(res)
}

export async function userRoleVoiceUnbind(body: { assetId: number }): Promise<void> {
    await request.post<ApiEnvelope<unknown>>('/api/user/asset/rps/voice/unbind', body)
}
