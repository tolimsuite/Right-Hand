import {translate as translateGlobal} from '@/locales'
import {useCreationStore} from '@/stores/canvas/creation'
import type {UserAssetRpsFormUseBatchData} from '@/types/business-api'
import {userAssetRpsFormUnuse, userAssetRpsFormUse} from '@/utils/business-api'
import {normUserTaskType} from '@/utils/task-partial-failed'

export const FORM_IMAGE_AUTO_USE_TASK_TYPES = new Set([
    'form_image',
    'form_image_batch',
    'form_multi_view',
    'form_multi_grid',
    'form_card_image',
    'form_edit_chat'
])

export function isFormImageAutoUseTaskType(taskType: unknown): boolean {
    return FORM_IMAGE_AUTO_USE_TASK_TYPES.has(normUserTaskType(taskType))
}

export function isFormCardImageTaskType(taskType: unknown): boolean {
    const n = normUserTaskType(taskType)
    return n === 'form_card_image' || n === 'form_card_image_batch'
}

function pickPositiveImageIds(v: unknown): number[] {
    if (!Array.isArray(v)) return []
    return v.map((x) => Number(x)).filter((n) => Number.isFinite(n) && n > 0)
}

export function parseImageIdsFromTaskInputSnapshot(raw: unknown): number[] {
    if (raw == null) return []
    const s = typeof raw === 'string' ? raw.trim() : ''
    if (!s) return []
    try {
        const o = JSON.parse(s) as Record<string, unknown>
        const direct = pickPositiveImageIds(o.imageIds ?? o.image_ids)
        if (direct.length) return direct
        const body = o.body
        if (body && typeof body === 'object' && !Array.isArray(body)) {
            const b = body as Record<string, unknown>
            const nested = pickPositiveImageIds(b.imageIds ?? b.image_ids)
            if (nested.length) return nested
        }
        const single = Number(o.imageId ?? o.image_id)
        if (Number.isFinite(single) && single > 0) return [single]
    } catch {
    }
    const m = s.match(/"imageIds"\s*:\s*\[([^\]]*)\]/)
    if (m?.[1]) {
        return pickPositiveImageIds(
            m[1]
                .split(',')
                .map((x) => x.replace(/[^\d]/g, ''))
                .filter(Boolean)
        )
    }
    const m2 = s.match(/"imageId"\s*:\s*(\d+)/)
    if (m2?.[1]) return [Number(m2[1])]
    return []
}

function parseCompletePayload(data: unknown): Record<string, unknown> | null {
    if (data == null) return null
    if (typeof data === 'string') {
        const text = data.trim()
        if (!text) return null
        try {
            const parsed = JSON.parse(text) as unknown
            return typeof parsed === 'object' && parsed != null && !Array.isArray(parsed)
                ? (parsed as Record<string, unknown>)
                : null
        } catch {
            return null
        }
    }
    if (typeof data === 'object' && !Array.isArray(data)) {
        return data as Record<string, unknown>
    }
    return null
}

function pickImageId(raw: unknown): number | null {
    if (raw == null || typeof raw !== 'object' || Array.isArray(raw)) return null
    const rec = raw as Record<string, unknown>
    const idRaw = rec.imageId ?? rec.image_id ?? rec.id ?? rec.cardImageId ?? rec.card_image_id
    const n = Number(idRaw)
    return Number.isFinite(n) && n > 0 ? n : null
}

function pickSettingCardImageId(raw: unknown): number | null {
    if (raw == null || typeof raw !== 'object' || Array.isArray(raw)) return null
    const rec = raw as Record<string, unknown>
    const idRaw =
        rec.cardImageId ??
        rec.card_image_id ??
        rec.imageId ??
        rec.image_id ??
        rec.id
    const n = Number(idRaw)
    return Number.isFinite(n) && n > 0 ? n : null
}

export function extractSettingCardImageIdsFromTaskCompleteData(data: unknown): number[] {
    const o = parseCompletePayload(data)
    if (!o) return []

    const ids: number[] = []
    const push = (id: number | null) => {
        if (id != null && !ids.includes(id)) ids.push(id)
    }

    const successItems = Array.isArray(o.successItems) ? o.successItems : []
    for (const item of successItems) {
        push(pickSettingCardImageId(item))
    }

    if (!ids.length) {
        push(pickSettingCardImageId(o))
    }

    return ids.length ? ids : extractImageIdsFromTaskCompleteData(data)
}

export function extractSourceImageIdsFromSettingCardComplete(data: unknown): number[] {
    const o = parseCompletePayload(data)
    if (!o) return []

    const ids: number[] = []
    const push = (id: number | null) => {
        if (id != null && !ids.includes(id)) ids.push(id)
    }

    const pickSource = (raw: unknown): number | null => {
        if (raw == null || typeof raw !== 'object' || Array.isArray(raw)) return null
        const rec = raw as Record<string, unknown>
        const idRaw = rec.sourceImageId ?? rec.source_image_id ?? rec.imageId ?? rec.image_id
        const n = Number(idRaw)
        return Number.isFinite(n) && n > 0 ? n : null
    }

    const successItems = Array.isArray(o.successItems) ? o.successItems : []
    for (const item of successItems) {
        push(pickSource(item))
    }

    push(pickSource(o))
    return ids
}

export function extractImageIdsFromTaskCompleteData(data: unknown): number[] {
    const o = parseCompletePayload(data)
    if (!o) return []

    const ids: number[] = []
    const push = (id: number | null) => {
        if (id != null && !ids.includes(id)) ids.push(id)
    }

    const successItems = Array.isArray(o.successItems) ? o.successItems : []
    for (const item of successItems) {
        push(pickImageId(item))
    }

    const items = Array.isArray(o.items) ? o.items : []
    for (const item of items) {
        push(pickImageId(item))
    }

    const imageIds = Array.isArray(o.imageIds) ? o.imageIds : []
    for (const raw of imageIds) {
        const n = Number(raw)
        push(Number.isFinite(n) && n > 0 ? n : null)
    }

    push(pickImageId(o))

    return ids
}

export function resolveFormUseProjectId(explicit?: number): number | null {
    if (explicit != null && Number.isFinite(explicit) && explicit > 0) return explicit
    try {
        const store = useCreationStore.getState()
        const pid = Number(store.currentProjectId)
        return Number.isFinite(pid) && pid > 0 ? pid : null
    } catch {
        return null
    }
}

export function isFormImageBatchIdSucceeded(
    data: UserAssetRpsFormUseBatchData | null | undefined,
    imageId: number
): { ok: boolean; reason?: string } {
    const id = Number(imageId)
    if (!Number.isFinite(id) || id <= 0) return {
        ok: false,
        reason: translateGlobal('components.supporting.utils.form.image.auto.use.4205f2a9')
    }
    if (!data) return {ok: true}
    const successIds = (data.successIds ?? []).map(Number).filter((n) => Number.isFinite(n) && n > 0)
    if (successIds.includes(id)) return {ok: true}
    const failure = (data.failures ?? []).find((f) => Number(f?.id) === id)
    if (failure) {
        return {
            ok: false,
            reason: String(failure.reason || '').trim() || translateGlobal('components.supporting.utils.form.image.auto.use.239244d4')
        }
    }
    const failCount = Number(data.failCount)
    const successCount = Number(data.successCount)
    if (Number.isFinite(failCount) && failCount > 0 && !(Number.isFinite(successCount) && successCount > 0)) {
        const firstReason = String(data.failures?.[0]?.reason || '').trim()
        return {
            ok: false,
            reason: firstReason || translateGlobal('components.supporting.utils.form.image.auto.use.239244d4')
        }
    }
    return {ok: true}
}

export async function setFormImageInUse(
    imageId: number,
    options?: { projectId?: number }
): Promise<boolean> {
    const projectId = resolveFormUseProjectId(options?.projectId)
    const id = Number(imageId)
    if (!projectId || !Number.isFinite(id) || id <= 0) return false
    try {
        const data = await userAssetRpsFormUse({projectId, imageId: id})
        return isFormImageBatchIdSucceeded(data, id).ok
    } catch {
        return false
    }
}

export async function unsetFormImageInUse(
    imageId: number,
    options?: { projectId?: number }
): Promise<{ ok: boolean; reason?: string }> {
    const projectId = resolveFormUseProjectId(options?.projectId)
    const id = Number(imageId)
    if (!Number.isFinite(id) || id <= 0) return {
        ok: false,
        reason: translateGlobal('components.supporting.utils.form.image.auto.use.4205f2a9')
    }
    try {
        const body =
            projectId != null
                ? {projectId, imageId: id, id}
                : {imageId: id, id}
        const data = await userAssetRpsFormUnuse(body)
        return isFormImageBatchIdSucceeded(data, id)
    } catch (e: unknown) {
        const err = e as { msg?: string; message?: string }
        return {
            ok: false,
            reason: err?.msg || err?.message || translateGlobal('components.supporting.utils.form.image.auto.use.113ad52b')
        }
    }
}

export interface ClaimFormImagesOptions {
    projectId?: number
    singleSelection?: boolean
}

export function resolveFormImageClaimIds(
    imageIds: number[],
    singleSelection = false
): number[] {
    const validIds = imageIds
        .map((imageId) => Number(imageId))
        .filter((imageId) => Number.isFinite(imageId) && imageId > 0)
    if (singleSelection) return validIds.length > 0 ? [validIds[validIds.length - 1]!] : []
    return [...new Set(validIds)]
}

export async function claimFormImagesByIds(
    imageIds: number[],
    options?: ClaimFormImagesOptions
): Promise<{ successIds: number[]; failCount: number }> {
    const targetIds = resolveFormImageClaimIds(imageIds, options?.singleSelection)
    if (!targetIds.length) return {successIds: [], failCount: 0}

    const projectId = resolveFormUseProjectId(options?.projectId)
    if (!projectId) return {successIds: [], failCount: targetIds.length}

    const successIds: number[] = []
    let failCount = 0

    for (const imageId of targetIds) {
        try {
            const data = await userAssetRpsFormUse({projectId, imageId})
            const result = isFormImageBatchIdSucceeded(data, imageId)
            if (result.ok) successIds.push(imageId)
            else failCount += 1
        } catch {
            failCount += 1
        }
    }

    return {successIds, failCount}
}

export async function claimFormImagesFromTaskComplete(
    taskType: unknown,
    completeData: unknown,
    options?: ClaimFormImagesOptions
): Promise<number[]> {
    if (!isFormImageAutoUseTaskType(taskType)) return []
    const imageIds = extractFormImageAutoUseIds(taskType, completeData)
    if (!imageIds.length) return []
    const {successIds} = await claimFormImagesByIds(imageIds, options)
    return successIds
}

export function extractFormImageAutoUseIds(taskType: unknown, completeData: unknown): number[] {
    if (!isFormImageAutoUseTaskType(taskType)) return []
    return isFormCardImageTaskType(taskType)
        ? extractSettingCardImageIdsFromTaskCompleteData(completeData)
        : extractImageIdsFromTaskCompleteData(completeData)
}

type FormImageTaskClaimState = {
    claimedIds: Set<number>
    tail: Promise<void>
}

export function createFormImageTaskClaimOwner() {
    const stateByTaskId = new Map<number, FormImageTaskClaimState>()
    const maxRetainedTasks = 100

    const trimSettledTasks = () => {
        while (stateByTaskId.size > maxRetainedTasks) {
            const oldestTaskId = stateByTaskId.keys().next().value as number | undefined
            if (oldestTaskId == null) return
            stateByTaskId.delete(oldestTaskId)
        }
    }

    return {
        claim: async (
            taskId: unknown,
            taskType: unknown,
            completeData: unknown,
            options?: ClaimFormImagesOptions
        ) => {
            const id = Number(taskId)
            const imageIds = extractFormImageAutoUseIds(taskType, completeData)
            if (!Number.isFinite(id) || id <= 0 || imageIds.length === 0) return []

            let state = stateByTaskId.get(id)
            if (!state) {
                state = {claimedIds: new Set<number>(), tail: Promise.resolve()}
                stateByTaskId.set(id, state)
                trimSettledTasks()
            }

            const currentState = state
            const run = currentState.tail
                .catch(() => undefined)
                .then(async () => {
                    const pendingIds = imageIds.filter((imageId) => !currentState.claimedIds.has(imageId))
                    if (pendingIds.length === 0) return
                    const {successIds} = await claimFormImagesByIds(pendingIds, options)
                    for (const successId of successIds) currentState.claimedIds.add(successId)
                })
            currentState.tail = run
            await run
            return imageIds.filter((imageId) => currentState.claimedIds.has(imageId))
        }
    }
}
