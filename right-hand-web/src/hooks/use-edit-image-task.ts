import {translate as translateGlobal} from '@/locales'
import {
    fetchUserTaskDetailOnce,
    normalizeTaskStatus,
    shouldDeferModalTaskFollowFailure,
    TASK_SSE_TIMEOUT_MS,
    waitUserTaskSseTerminal
} from '@/hooks/use-task-sse-follow'
import type {TaskStreamResult} from '@/hooks/use-task-stream'
import type {
    EditImageCompleteData,
    FormCreationImageGenMode,
    UserAssetExtractFormGenerateCreationImageRequest
} from '@/types/business-api'
import {handleSseErrorRecharge, openRechargeModalFromInsufficientBalance} from '@/utils/api'
import {userAssetExtractFormGenerateCreationImage} from '@/utils/business-api'
import {isBenignTaskSseDisconnectMessage} from '@/utils/task-sse-silent-disconnect'
import {matchesLocalizedPattern} from '@/utils/localized-text-match'

function parseResultData(raw: unknown): EditImageCompleteData | null {
    if (raw == null) return null
    if (typeof raw === 'object' && !Array.isArray(raw)) {
        return raw as EditImageCompleteData
    }
    const s = typeof raw === 'string' ? raw.trim() : ''
    if (!s) return null
    try {
        return JSON.parse(s) as EditImageCompleteData
    } catch {
        return null
    }
}

export type EditImageTaskProgress = {
    percent?: number
    stepTitle?: string
    message?: string
    processedCount?: number
    successCount?: number
    totalCount?: number
    items?: Array<{ imageId: number; imageUrl: string }>
}

export type EditImageTaskResult =
    | {
    ok: true
    items: Array<{ imageId: number; imageUrl: string }>
    failCount?: number
    failedItems?: Array<{ index: number; message: string }>
}
    | { ok: false; errorMessage: string; deferred?: boolean }

export function formatCreationImageProgressText(p: EditImageTaskProgress): string {
    const live = String(p.message || p.stepTitle || '').trim()
    const total = p.totalCount
    const processed =
        typeof p.processedCount === 'number'
            ? p.processedCount
            : typeof p.successCount === 'number'
                ? p.successCount
                : undefined
    if (total != null && processed != null && total > 0) {
        const countText = translateGlobal('components.supporting.hooks.use.edit.image.task.d8ee049b', {
            p0: (processed) ?? '',
            p1: (total) ?? ''
        })
        return live && matchesLocalizedPattern(live, 'components.utils.match.edit_image_task.eta', 'i')
            ? `${countText} ${live}`
            : countText
    }
    return live || translateGlobal('components.supporting.hooks.use.edit.image.task.39e1a910')
}

function mapStreamProgress(raw: Record<string, unknown>): EditImageTaskProgress {
    return {
        percent: typeof raw.progress === 'number' ? raw.progress : undefined,
        stepTitle: typeof raw.stepTitle === 'string' ? raw.stepTitle : undefined,
        message: typeof raw.message === 'string' ? raw.message : undefined,
        processedCount:
            typeof raw.processedCount === 'number'
                ? raw.processedCount
                : typeof raw.currentCount === 'number'
                    ? raw.currentCount
                    : undefined,
        successCount: typeof raw.successCount === 'number' ? raw.successCount : undefined,
        totalCount: typeof raw.totalCount === 'number' ? raw.totalCount : undefined,
        items: Array.isArray(raw.items)
            ? (raw.items as Array<{ imageId: number; imageUrl: string }>)
            : undefined
    }
}

export async function runEditImageTask(payload: {
    formId: number
    genMode: FormCreationImageGenMode
    referenceImages?: string[]
    prompt: string
    modelCode: string
    aspectRatio: string
    size: string
    imageCount: number
    onProgress?: (p: EditImageTaskProgress) => void
    onSubmitted?: (p: { taskId: number }) => void
}): Promise<EditImageTaskResult> {
    const {
        formId,
        genMode,
        referenceImages,
        prompt,
        modelCode,
        aspectRatio,
        size,
        imageCount
    } = payload

    const mode = String(genMode || '').trim().toLowerCase() as FormCreationImageGenMode
    const refList = (referenceImages ?? []).map((u) => String(u || '').trim()).filter(Boolean)

    if (mode === 'edit' && refList.length === 0) {
        return {ok: false, errorMessage: translateGlobal('components.supporting.hooks.use.edit.image.task.4936ba21')}
    }

    let taskId: number
    try {
        const reqBody: UserAssetExtractFormGenerateCreationImageRequest = {
            formId,
            genMode: mode,
            prompt,
            modelCode,
            aspectRatio,
            size,
            imageCount,
            ...(refList.length > 0 ? {referenceImages: refList} : {})
        }
        const submitted = await userAssetExtractFormGenerateCreationImage(reqBody)
        taskId = Number(submitted.taskId)
        if (!Number.isFinite(taskId) || taskId <= 0) {
            return {
                ok: false,
                errorMessage: translateGlobal('components.supporting.hooks.use.edit.image.task.74aebc4d')
            }
        }
    } catch (e: unknown) {
        const err = e as { msg?: string; message?: string }
        const msg = String(err?.msg || err?.message || translateGlobal('components.supporting.hooks.use.edit.image.task.0c8567ce'))
        openRechargeModalFromInsufficientBalance(msg)
        return {ok: false, errorMessage: msg}
    }

    payload.onSubmitted?.({taskId})

    if (typeof window !== 'undefined') {
        window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
    }

    return followEditImageTask({taskId, onProgress: payload.onProgress})
}

function buildEditImageSuccess(result: EditImageCompleteData | null): EditImageTaskResult | null {
    if (!result?.items?.length) return null
    return {
        ok: true,
        items: result.items,
        failCount: result.failCount,
        failedItems: result.failedItems
    }
}

function resultFromStreamTerminal(r: TaskStreamResult): EditImageTaskResult | null {
    if (r.type === 'complete' || r.type === 'partial_failed') {
        return buildEditImageSuccess(parseResultData(r.data))
    }
    return null
}

function resultFromTaskDetail(
    d: Awaited<ReturnType<typeof fetchUserTaskDetailOnce>>
): EditImageTaskResult | null {
    if (!d) return null
    const st = normalizeTaskStatus(d.status)
    if (st === 'SUCCEEDED' || st === 'PARTIAL_FAILED') {
        const hit = buildEditImageSuccess(parseResultData(d.resultData))
        if (hit) return hit
        return {ok: false, errorMessage: translateGlobal('components.supporting.hooks.use.edit.image.task.cc8e5e60')}
    }
    if (st === 'CANCELLED') {
        const hit = buildEditImageSuccess(parseResultData(d.resultData))
        if (hit) return hit
        return {ok: false, errorMessage: translateGlobal('components.supporting.hooks.use.edit.image.task.44e60ec3')}
    }
    if (st === 'FAILED') {
        return {
            ok: false,
            errorMessage: String(d.errorMessage || translateGlobal('components.supporting.hooks.use.edit.image.task.55d79574'))
        }
    }
    return null
}

export async function followEditImageTask(payload: {
    taskId: number
    onProgress?: (p: EditImageTaskProgress) => void
}): Promise<EditImageTaskResult> {
    const taskId = Number(payload.taskId)
    const {onProgress} = payload
    if (!Number.isFinite(taskId) || taskId <= 0) {
        return {ok: false, errorMessage: translateGlobal('components.supporting.hooks.use.edit.image.task.1865e4e0')}
    }

    try {
        const terminal = await waitUserTaskSseTerminal({
            taskId,
            timeoutMs: TASK_SSE_TIMEOUT_MS,
            onProgress: (p) => onProgress?.(mapStreamProgress(p as Record<string, unknown>))
        })

        if (terminal.kind === 'superseded') {
            return {ok: false, errorMessage: 'Task SSE superseded', deferred: true}
        }

        if (terminal.kind === 'timeout') {
            const recovered = resultFromTaskDetail(await fetchUserTaskDetailOnce(taskId))
            if (recovered) return recovered
            return {
                ok: false,
                errorMessage: translateGlobal('components.supporting.hooks.use.edit.image.task.472c5a95')
            }
        }

        const r = terminal.event
        const fromStream = resultFromStreamTerminal(r)
        if (fromStream) return fromStream

        if (r.type === 'error' && isBenignTaskSseDisconnectMessage(r.errorMessage)) {
            if (await shouldDeferModalTaskFollowFailure(taskId, r.errorMessage)) {
                return {ok: false, errorMessage: r.errorMessage, deferred: true}
            }
        }

        const recovered = resultFromTaskDetail(await fetchUserTaskDetailOnce(taskId))
        if (recovered) return recovered

        if (r.type === 'error') {
            const msg = r.errorMessage || translateGlobal('components.supporting.hooks.use.edit.image.task.55d79574')
            if (await shouldDeferModalTaskFollowFailure(taskId, msg)) {
                return {ok: false, errorMessage: msg, deferred: true}
            }
            handleSseErrorRecharge(r.errorData, msg)
            return {ok: false, errorMessage: msg}
        }

        if (r.type === 'cancelled') {
            return {
                ok: false,
                errorMessage: r.message || translateGlobal('components.supporting.hooks.use.edit.image.task.44e60ec3')
            }
        }

        return {ok: false, errorMessage: translateGlobal('components.supporting.hooks.use.edit.image.task.054c5146')}
    } catch (e: unknown) {
        const msg = String((e as Error)?.message || translateGlobal('components.supporting.hooks.use.edit.image.task.b8d7370e'))
        if (await shouldDeferModalTaskFollowFailure(taskId, msg)) {
            return {ok: false, errorMessage: msg, deferred: true}
        }
        const recovered = resultFromTaskDetail(await fetchUserTaskDetailOnce(taskId))
        if (recovered) return recovered
        openRechargeModalFromInsufficientBalance(msg)
        return {ok: false, errorMessage: msg}
    }
}
