import {translate as translateGlobal} from '@/locales'
import {
    fetchUserTaskDetailOnce,
    normalizeTaskStatus,
    shouldDeferModalTaskFollowFailure,
    TASK_SSE_TIMEOUT_MS,
    waitUserTaskSseTerminal
} from '@/hooks/use-task-sse-follow'
import type {TaskStreamResult} from '@/hooks/use-task-stream'
import type {StoryboardUpscaleCompleteData, UserStoryboardGenerateUpscaleRequest} from '@/types/business-api'
import type {EnhanceImageMode} from '@/types/enhance-image-mode'
import {handleSseErrorRecharge, openRechargeModalFromInsufficientBalance} from '@/utils/api'
import {userStoryboardGenerateUpscale} from '@/utils/business-api'
import {isBenignTaskSseDisconnectMessage} from '@/utils/task-sse-silent-disconnect'

function parseUpscaleResult(raw: unknown): {
    imageUrl: string | null
    recordId: number | null
} {
    if (raw == null) return {imageUrl: null, recordId: null}
    if (typeof raw === 'object' && !Array.isArray(raw)) {
        const o = raw as StoryboardUpscaleCompleteData
        const imageUrl = typeof o?.imageUrl === 'string' && o.imageUrl.trim() ? o.imageUrl.trim() : null
        const ridRaw = o?.recordId ?? o?.genRecordId ?? o?.imageId
        const recordId = ridRaw != null && Number.isFinite(Number(ridRaw)) && Number(ridRaw) > 0 ? Number(ridRaw) : null
        return {imageUrl, recordId}
    }
    const s = typeof raw === 'string' ? raw.trim() : ''
    if (!s) return {imageUrl: null, recordId: null}
    try {
        const o = JSON.parse(s) as StoryboardUpscaleCompleteData
        const imageUrl = typeof o?.imageUrl === 'string' && o.imageUrl.trim() ? o.imageUrl.trim() : null
        const ridRaw = o?.recordId ?? o?.genRecordId ?? o?.imageId
        const recordId = ridRaw != null && Number.isFinite(Number(ridRaw)) && Number(ridRaw) > 0 ? Number(ridRaw) : null
        return {imageUrl, recordId}
    } catch {
        return {imageUrl: null, recordId: null}
    }
}

export function storyboardUpscaleResolutionForMode(mode: EnhanceImageMode): string {
    if (mode === 'redraw_ultra') return '8K'
    return '2K'
}

export type StoryboardImageUpscaleTaskResult =
    {ok: true; imageUrl: string; recordId: number | null} | {ok: false; errorMessage: string; deferred?: boolean}

function buildUpscaleSuccess(parsed: {
    imageUrl: string | null
    recordId: number | null
}): StoryboardImageUpscaleTaskResult | null {
    if (!parsed.imageUrl) return null
    return {ok: true, imageUrl: parsed.imageUrl, recordId: parsed.recordId}
}

function resultFromStreamTerminal(r: TaskStreamResult): StoryboardImageUpscaleTaskResult | null {
    if (r.type !== 'complete') return null
    return buildUpscaleSuccess(parseUpscaleResult(r.data))
}

function resultFromTaskDetail(
    d: Awaited<ReturnType<typeof fetchUserTaskDetailOnce>>
): StoryboardImageUpscaleTaskResult | null {
    if (!d) return null
    const st = normalizeTaskStatus(d.status)
    if (st === 'SUCCEEDED') {
        const hit = buildUpscaleSuccess(parseUpscaleResult(d.resultData))
        if (hit) return hit
        return {
            ok: false,
            errorMessage: translateGlobal('components.supporting.hooks.use.storyboard.image.upscale.task.2725359e')
        }
    }
    if (st === 'CANCELLED') {
        return {
            ok: false,
            errorMessage: translateGlobal('components.supporting.hooks.use.storyboard.image.upscale.task.44e60ec3')
        }
    }
    if (st === 'FAILED') {
        return {
            ok: false,
            errorMessage: String(
                d.errorMessage ||
                    translateGlobal('components.supporting.hooks.use.storyboard.image.upscale.task.be14e1d4')
            )
        }
    }
    return null
}

export async function followStoryboardImageUpscaleTask(payload: {
    taskId: number
    onProgress?: (p: {percent?: number; stepTitle?: string; message?: string}) => void
}): Promise<StoryboardImageUpscaleTaskResult> {
    const taskId = Number(payload.taskId)
    const {onProgress} = payload

    try {
        const terminal = await waitUserTaskSseTerminal({
            taskId,
            timeoutMs: TASK_SSE_TIMEOUT_MS,
            onProgress
        })

        if (terminal.kind === 'superseded') {
            return {ok: false, errorMessage: 'Task SSE superseded', deferred: true}
        }

        if (terminal.kind === 'timeout') {
            const recovered = resultFromTaskDetail(await fetchUserTaskDetailOnce(taskId))
            if (recovered) return recovered
            return {
                ok: false,
                errorMessage: translateGlobal('components.supporting.hooks.use.storyboard.image.upscale.task.db37d53b')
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
            const msg =
                r.errorMessage ||
                translateGlobal('components.supporting.hooks.use.storyboard.image.upscale.task.be14e1d4')
            if (await shouldDeferModalTaskFollowFailure(taskId, msg)) {
                return {ok: false, errorMessage: msg, deferred: true}
            }
            handleSseErrorRecharge(r.errorData, msg)
            return {ok: false, errorMessage: msg}
        }

        if (r.type === 'cancelled') {
            return {
                ok: false,
                errorMessage:
                    r.message ||
                    translateGlobal('components.supporting.hooks.use.storyboard.image.upscale.task.44e60ec3')
            }
        }

        return {
            ok: false,
            errorMessage: translateGlobal('components.supporting.hooks.use.storyboard.image.upscale.task.7ea7711b')
        }
    } catch (e: unknown) {
        const msg = String(
            (e as Error)?.message ||
                translateGlobal('components.supporting.hooks.use.storyboard.image.upscale.task.27ac9c01')
        )
        if (await shouldDeferModalTaskFollowFailure(taskId, msg)) {
            return {ok: false, errorMessage: msg, deferred: true}
        }
        const recovered = resultFromTaskDetail(await fetchUserTaskDetailOnce(taskId))
        if (recovered) return recovered
        openRechargeModalFromInsufficientBalance(msg)
        return {ok: false, errorMessage: msg}
    }
}

export async function runStoryboardImageUpscaleTask(payload: {
    genRecordId: number
    modelCode: string
    resolution?: string
    mode?: EnhanceImageMode
    notifyGlobalTasks?: boolean
    onSubmitted?: (info: {taskId: number}) => void
    onProgress?: (p: {percent?: number; stepTitle?: string; message?: string}) => void
}): Promise<StoryboardImageUpscaleTaskResult> {
    const {genRecordId, modelCode, onProgress, onSubmitted} = payload
    const explicit = String(payload.resolution || '').trim()
    const resolution = explicit || storyboardUpscaleResolutionForMode(payload.mode || 'redraw_ultra')

    let taskId: number
    try {
        const reqBody: UserStoryboardGenerateUpscaleRequest = {
            genRecordId,
            modelCode,
            resolution
        }
        const submitted = await userStoryboardGenerateUpscale(reqBody)
        taskId = Number(submitted.taskId)
        if (!Number.isFinite(taskId) || taskId <= 0) {
            return {
                ok: false,
                errorMessage: translateGlobal('components.supporting.hooks.use.storyboard.image.upscale.task.74aebc4d')
            }
        }
        onSubmitted?.({taskId})
    } catch (e: unknown) {
        const err = e as {msg?: string; message?: string}
        const msg = String(
            err?.msg ||
                err?.message ||
                translateGlobal('components.supporting.hooks.use.storyboard.image.upscale.task.8e647f41')
        )
        openRechargeModalFromInsufficientBalance(msg)
        return {ok: false, errorMessage: msg}
    }

    if (payload.notifyGlobalTasks !== false && typeof window !== 'undefined') {
        window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
    }

    return followStoryboardImageUpscaleTask({taskId, onProgress})
}
