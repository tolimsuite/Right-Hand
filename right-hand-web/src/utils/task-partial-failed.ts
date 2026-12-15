import {translate as translateGlobal} from '@/locales'
import type {BillingQuoteRequest} from '@/types/business-api'
import {userTaskResume} from '@/utils/business-api'
import {parseTaskResultPayload} from '@/utils/task-chain-outcome'
import {shouldOpenUserRechargeFromSseError} from '@/utils/insufficient-balance-recharge'
import {AUTH_TOKEN_STORAGE_KEY} from '@/stores/canvas/storage-keys'

export interface TaskPartialFailedItem {
    batchIndex?: number
    batchId?: number
    sceneId?: number
    scene_id?: number
    sceneName?: string
    message?: string
    reason?: string
    userMessage?: string
    errorMessage?: string

    [key: string]: unknown
}

export interface TaskVideoBatchSuccessItem {
    storyboardId: number
    recordId: number
    videoUrl: string
}

export interface TaskPartialFailedData {
    totalCount?: number
    successCount?: number
    failCount?: number
    successItems?: unknown[]
    failedItems?: TaskPartialFailedItem[]
    needsUserRecharge?: boolean
    items?: TaskVideoBatchSuccessItem[]
    recordIds?: number[]
    shots?: Array<{
        storyboardId?: number
        successCount?: number
        recordIds?: number[]
        [key: string]: unknown
    }>
    totalSubtasks?: number
    chainChildTaskIds?: number[]
    chainChildTaskId?: number | null
    chainChildTaskType?: string | null
    chainFailed?: boolean
    chainMessage?: string
}

export function normUserTaskType(ty: unknown): string {
    return String(ty ?? '')
        .trim()
        .toLowerCase()
        .replace(/-/g, '_')
}

export function isUserTaskStatusPartialFailed(status: unknown): boolean {
    return String(status ?? '').toUpperCase() === 'PARTIAL_FAILED'
}

export function isUserTaskStatusCancelled(status: unknown): boolean {
    return String(status ?? '').toUpperCase() === 'CANCELLED'
}

export function isCancelledResumableTask(task: { taskType?: unknown; status?: unknown }): boolean {
    return isUserTaskStatusCancelled(task.status) && isPartialFailedResumableTaskType(task.taskType)
}

export function isPartialFailedResumableTaskType(ty: unknown): boolean {
    const n = normUserTaskType(ty)
    return (
        isStep3ResumableTaskType(n) ||
        n === 'storyboard_script_batch' ||
        n === 'storyboard_image_prompt_batch' ||
        n === 'storyboard_video_prompt_batch' ||
        n === 'storyboard_video_generate' ||
        n === 'storyboard_image_generate' ||
        n === 'storyboard_image_batch'
    )
}

export function isStep3ResumableTaskType(ty: unknown): boolean {
    const n = normUserTaskType(ty)
    return n === 'asset_extract' || n === 'form_generate_batch' || n === 'form_image_batch'
}

export function isStoryboardVideoGenerateResumableStatus(status: unknown): boolean {
    const s = String(status ?? '').toUpperCase()
    return s === 'PARTIAL_FAILED' || s === 'FAILED'
}

export function isStoryboardVideoGenerateTaskType(ty: unknown): boolean {
    return normUserTaskType(ty) === 'storyboard_video_generate'
}

export function isStoryboardImageGenerateTaskType(ty: unknown): boolean {
    const n = normUserTaskType(ty)
    return n === 'storyboard_image_generate' || n === 'storyboard_image_batch'
}

export function isStoryboardImageGenerateResumableStatus(status: unknown): boolean {
    const s = String(status ?? '').toUpperCase()
    return s === 'PARTIAL_FAILED' || s === 'FAILED'
}

export function parseVideoBatchSuccessItems(data: unknown): TaskVideoBatchSuccessItem[] {
    if (!data || typeof data !== 'object' || Array.isArray(data)) return []
    const o = data as Record<string, unknown>
    const rawItems = Array.isArray(o.items) ? o.items : []
    const out: TaskVideoBatchSuccessItem[] = []
    const seen = new Set<number>()
    for (const raw of rawItems) {
        if (!raw || typeof raw !== 'object' || Array.isArray(raw)) continue
        const item = raw as Record<string, unknown>
        const storyboardId = Number(item.storyboardId)
        const recordId = Number(item.recordId)
        const videoUrl = String(item.videoUrl ?? '').trim()
        if (!Number.isFinite(storyboardId) || storyboardId <= 0) continue
        if (!Number.isFinite(recordId) || recordId <= 0) continue
        if (!videoUrl) continue
        if (seen.has(storyboardId)) continue
        seen.add(storyboardId)
        out.push({storyboardId, recordId, videoUrl})
    }
    return out
}

export function resolveVideoBatchFailedStoryboardIds(
    data: unknown,
    targetStoryboardIds: number[],
    successItems?: TaskVideoBatchSuccessItem[]
): Set<number> {
    const failed = new Set<number>()
    const o =
        data && typeof data === 'object' && !Array.isArray(data)
            ? (data as Record<string, unknown>)
            : null
    const failedItems = Array.isArray(o?.failedItems) ? o!.failedItems : []
    for (const raw of failedItems) {
        if (!raw || typeof raw !== 'object' || Array.isArray(raw)) continue
        const sid = Number((raw as Record<string, unknown>).storyboardId)
        if (Number.isFinite(sid) && sid > 0) failed.add(sid)
    }
    if (failed.size) return failed

    const successIds = new Set(
        (successItems ?? parseVideoBatchSuccessItems(data)).map((x) => x.storyboardId)
    )
    const shots = Array.isArray(o?.shots) ? o!.shots : []
    for (const raw of shots) {
        if (!raw || typeof raw !== 'object' || Array.isArray(raw)) continue
        const shot = raw as Record<string, unknown>
        const sid = Number(shot.storyboardId)
        if (!Number.isFinite(sid) || sid <= 0) continue
        const successCount = Number(shot.successCount)
        if (Number.isFinite(successCount) && successCount <= 0) failed.add(sid)
    }
    if (failed.size) {
        for (const sid of successIds) failed.delete(sid)
        return failed
    }

    const successCount = Number(o?.successCount)
    const failCount = Number(o?.failCount)
    const hasCountEvidence =
        (Number.isFinite(successCount) && successCount >= 0) ||
        (Number.isFinite(failCount) && failCount > 0)
    if (!successIds.size && !hasCountEvidence) return failed

    for (const sid of targetStoryboardIds) {
        if (!successIds.has(sid)) failed.add(sid)
    }
    return failed
}

export function parseTaskPartialFailedData(data: unknown, fallbackMessage?: string): TaskPartialFailedData | null {
    const o = parseTaskResultPayload(data)
    if (!o) return null
    const num = (v: unknown) => {
        const n = Number(v)
        return Number.isFinite(n) ? n : undefined
    }
    const chainChildTaskIds = Array.isArray(o.chainChildTaskIds)
        ? [
            ...new Set(
                o.chainChildTaskIds.map((v) => Number(v)).filter((n) => Number.isFinite(n) && n > 0)
            )
        ]
        : undefined
    const chainChildTaskId = num(o.chainChildTaskId) ?? null
    const videoItems = parseVideoBatchSuccessItems(o)
    const recordIds = Array.isArray(o.recordIds)
        ? [...new Set(o.recordIds.map((v) => Number(v)).filter((n) => Number.isFinite(n) && n > 0))]
        : undefined
    const shots = Array.isArray(o.shots) ? (o.shots as TaskPartialFailedData['shots']) : undefined
    return {
        totalCount: num(o.totalCount) ?? num(o.totalSubtasks),
        successCount: num(o.successCount),
        failCount: num(o.failCount),
        successItems: Array.isArray(o.successItems) ? o.successItems : undefined,
        failedItems: Array.isArray(o.failedItems)
            ? (o.failedItems as TaskPartialFailedItem[])
            : undefined,
        ...(o.needsUserRecharge === true || shouldOpenUserRechargeFromSseError(o, String(o.message ?? o.reason ?? fallbackMessage ?? ''))
            ? {needsUserRecharge: true} : {}),
        ...(videoItems.length ? {items: videoItems} : {}),
        ...(recordIds?.length ? {recordIds} : {}),
        ...(shots?.length ? {shots} : {}),
        ...(num(o.totalSubtasks) != null ? {totalSubtasks: num(o.totalSubtasks)} : {}),
        ...(chainChildTaskIds?.length ? {chainChildTaskIds} : {}),
        ...(chainChildTaskId != null ? {chainChildTaskId} : {}),
        ...(typeof o.chainChildTaskType === 'string'
            ? {chainChildTaskType: o.chainChildTaskType}
            : {}),
        ...(o.chainFailed === true ? {chainFailed: true} : {}),
        ...(typeof o.chainMessage === 'string' && o.chainMessage.trim()
            ? {chainMessage: o.chainMessage.trim()}
            : {})
    }
}

export function extractSceneIdsFromPartialFailed(data?: TaskPartialFailedData | null): number[] {
    if (!data?.failedItems?.length) return []
    const ids = new Set<number>()
    for (const item of data.failedItems) {
        const raw = item.sceneId ?? item.scene_id ?? item.batchId ?? item.batch_id
        const n = Number(raw)
        if (Number.isFinite(n) && n > 0) ids.add(n)
    }
    return [...ids]
}

export function taskPartialFailedNeedsUserRecharge(data?: TaskPartialFailedData | null): boolean {
    return Boolean(data?.needsUserRecharge || data?.failedItems?.some(item =>
        shouldOpenUserRechargeFromSseError(item, item.message || item.reason)))
}

export function formatPartialFailedMessage(
    data?: TaskPartialFailedData | null,
    fallback?: string,
    action = translateGlobal('components.supporting.utils.task.partial.failed.8832a118')
): string {
    if (!data) return fallback || translateGlobal('components.supporting.utils.task.partial.failed.9599c0e9')
    const s = data.successCount
    const f = data.failCount
    const t = data.totalCount
    const reasons = [...new Set((data.failedItems ?? [])
        .map((item) => String(item.userMessage || item.errorMessage || item.message || item.reason || '').trim())
        .filter(Boolean))].slice(0, 2)
    const detail = reasons.length
        ? `${translateGlobal('components.shared.5badf6b4')}${reasons.join(translateGlobal('components.shared.9b091a81')).slice(0, 240)}`
        : ''
    if (s != null && f != null && t != null) {
        return translateGlobal('components.supporting.utils.task.partial.failed.6906e7a3', {
            p0: (s) ?? '',
            p1: (t) ?? '',
            p2: (f) ?? '',
            p3: (detail) ?? '',
            p4: (action) ?? ''
        })
    }
    return `${fallback || translateGlobal('components.supporting.utils.task.partial.failed.9599c0e9')}${detail}`
}

export function taskTypeLabelForResume(ty: unknown): string {
    const n = normUserTaskType(ty)
    if (n === 'asset_extract') return translateGlobal('components.supporting.utils.task.partial.failed.cd9db761')
    if (n === 'form_generate_batch') return translateGlobal('components.supporting.utils.task.partial.failed.4cb83d70')
    if (n === 'form_image_batch') return translateGlobal('components.supporting.utils.task.partial.failed.564a18c4')
    if (n === 'storyboard_script_batch') return translateGlobal('components.supporting.utils.task.partial.failed.731a39f7')
    if (n === 'storyboard_image_prompt_batch') return translateGlobal('components.supporting.utils.task.partial.failed.b5ea1a01')
    if (n === 'storyboard_video_prompt_batch') return translateGlobal('components.supporting.utils.task.partial.failed.06f5ee81')
    if (n === 'storyboard_video_generate') return translateGlobal('components.supporting.utils.task.partial.failed.a2ca9b5e')
    if (n === 'storyboard_audio_generate') return translateGlobal('components.supporting.utils.task.partial.failed.dbd6a278')
    if (n === 'storyboard_image_generate' || n === 'storyboard_image_batch') return translateGlobal('components.supporting.utils.task.partial.failed.f000e50c')
    return String(ty || translateGlobal('components.supporting.utils.task.partial.failed.f8ab5f1c'))
}

const taskResumeInflight = new Map<string, Promise<{ taskId: number; totalBatches?: number; totalShots?: number }>>()

export async function resumeUserTask(
    taskId: number,
    taskType: unknown
): Promise<{ taskId: number; totalBatches?: number; totalShots?: number }> {
    const n = normUserTaskType(taskType)
    if (!isPartialFailedResumableTaskType(n)) {
        throw new Error(translateGlobal('components.supporting.utils.task.partial.failed.84c683e0'))
    }
    const session = typeof window === 'undefined' ? '' : window.localStorage.getItem(AUTH_TOKEN_STORAGE_KEY) || ''
    const key = `${session}:${taskId}`
    const existing = taskResumeInflight.get(key)
    if (existing) return existing
    const pending = userTaskResume({taskId})
        .then((r) => ({taskId: r.taskId, totalBatches: r.totalBatches, totalShots: r.totalShots}))
        .finally(() => {
            if (taskResumeInflight.get(key) === pending) taskResumeInflight.delete(key)
        })
    taskResumeInflight.set(key, pending)
    return pending
}

export function buildTaskResumeBillingRequest(taskId: unknown): BillingQuoteRequest | null {
    const id = Number(taskId)
    if (!Number.isFinite(id) || id <= 0) return null
    return {
        quoteType: 'TASK_RESUME',
        payload: {taskId: id},
        quantity: 1
    }
}
