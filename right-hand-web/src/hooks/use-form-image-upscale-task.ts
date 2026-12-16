import {translate as translateGlobal} from '@/locales'
import {
    fetchUserTaskDetailOnce,
    normalizeTaskStatus,
    shouldDeferModalTaskFollowFailure,
    TASK_SSE_TIMEOUT_MS,
    waitUserTaskSseTerminal
} from '@/hooks/use-task-sse-follow'
import type {TaskStreamResult} from '@/hooks/use-task-stream'
import type {EnhanceImageMode} from '@/types/enhance-image-mode'
import {handleSseErrorRecharge, openRechargeModalFromInsufficientBalance} from '@/utils/api'
import {userAssetRpsFormImageUpscale} from '@/utils/business-api'
import {isBenignTaskSseDisconnectMessage} from '@/utils/task-sse-silent-disconnect'

export type FormImageUpscaleResult =
    {ok: true; imageUrl: string} | {ok: false; errorMessage: string; deferred?: boolean}

export function upscaleApiParamsForEnhanceMode(mode: EnhanceImageMode): {
    resolution?: string
} {
    if (mode === 'redraw_ultra') {
        return {resolution: '8k'}
    }
    return {resolution: '2k'}
}

function parseResultDataImageUrl(raw: unknown): string | null {
    if (raw == null) return null
    if (typeof raw === 'object' && !Array.isArray(raw)) {
        const o = raw as Record<string, unknown>
        const u = o.imageUrl ?? o.image_url ?? o.url
        if (typeof u === 'string' && u.trim()) return u.trim()
    }
    const s = typeof raw === 'string' ? raw.trim() : ''
    if (!s) return null
    try {
        const o = JSON.parse(s) as {imageUrl?: string; image_url?: string; url?: string}
        const u = o?.imageUrl ?? o?.image_url ?? o?.url
        return typeof u === 'string' && u.trim() ? u.trim() : null
    } catch {
        return null
    }
}

function resultFromStreamTerminal(r: TaskStreamResult): FormImageUpscaleResult | null {
    if (r.type !== 'complete') return null
    const url = parseResultDataImageUrl(r.data)
    return url ? {ok: true, imageUrl: url} : null
}

function resultFromTaskDetail(d: Awaited<ReturnType<typeof fetchUserTaskDetailOnce>>): FormImageUpscaleResult | null {
    if (!d) return null
    const st = normalizeTaskStatus(d.status)
    if (st === 'SUCCEEDED') {
        const url = parseResultDataImageUrl(d.resultData)
        return url ? {ok: true, imageUrl: url} : null
    }
    if (st === 'FAILED') {
        return {
            ok: false,
            errorMessage: String(
                d.errorMessage || translateGlobal('components.supporting.hooks.use.form.image.upscale.task.be14e1d4')
            )
        }
    }
    if (st === 'CANCELLED') {
        return {
            ok: false,
            errorMessage: String(
                d.errorMessage || translateGlobal('components.supporting.hooks.use.form.image.upscale.task.44e60ec3')
            )
        }
    }
    return null
}

export async function runFormImageUpscaleTask(payload: {
    imageId: number
    modelCode: string
    resolution?: string
    mode?: EnhanceImageMode
    onProgress?: (p: {percent?: number; stepTitle?: string; message?: string}) => void
    onSubmitted?: (p: {taskId: number}) => void
}): Promise<FormImageUpscaleResult> {
    const {imageId, modelCode, onProgress} = payload
    const code = String(modelCode || '').trim()
    if (!code) {
        return {
            ok: false,
            errorMessage: translateGlobal('components.supporting.hooks.use.form.image.upscale.task.5fbcbf3f')
        }
    }

    const explicit = String(payload.resolution || '').trim()
    const {resolution} = explicit
        ? {resolution: explicit}
        : upscaleApiParamsForEnhanceMode(payload.mode || 'redraw_ultra')

    let taskId: number
    try {
        const submitted = await userAssetRpsFormImageUpscale({imageId, modelCode: code, resolution})
        taskId = Number(submitted.taskId)
        if (!Number.isFinite(taskId) || taskId <= 0) {
            return {
                ok: false,
                errorMessage: translateGlobal('components.supporting.hooks.use.form.image.upscale.task.74aebc4d')
            }
        }
    } catch (e: unknown) {
        const err = e as {msg?: string; message?: string}
        const msg = String(
            err?.msg ||
                err?.message ||
                translateGlobal('components.supporting.hooks.use.form.image.upscale.task.8e647f41')
        )
        openRechargeModalFromInsufficientBalance(msg)
        return {ok: false, errorMessage: msg}
    }

    payload.onSubmitted?.({taskId})

    if (typeof window !== 'undefined') {
        window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
    }

    return followFormImageUpscaleTask({taskId, onProgress})
}

export async function followFormImageUpscaleTask(payload: {
    taskId: number
    onProgress?: (p: {percent?: number; stepTitle?: string; message?: string}) => void
}): Promise<FormImageUpscaleResult> {
    const taskId = Number(payload.taskId)
    const {onProgress} = payload
    if (!Number.isFinite(taskId) || taskId <= 0) {
        return {
            ok: false,
            errorMessage: translateGlobal('components.supporting.hooks.use.form.image.upscale.task.1865e4e0')
        }
    }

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
                errorMessage: translateGlobal('components.supporting.hooks.use.form.image.upscale.task.db37d53b')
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
                r.errorMessage || translateGlobal('components.supporting.hooks.use.form.image.upscale.task.be14e1d4')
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
                    r.message || translateGlobal('components.supporting.hooks.use.form.image.upscale.task.44e60ec3')
            }
        }

        return {
            ok: false,
            errorMessage: translateGlobal('components.supporting.hooks.use.form.image.upscale.task.7ea7711b')
        }
    } catch (e: unknown) {
        const msg = String(
            (e as Error)?.message || translateGlobal('components.supporting.hooks.use.form.image.upscale.task.27ac9c01')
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
