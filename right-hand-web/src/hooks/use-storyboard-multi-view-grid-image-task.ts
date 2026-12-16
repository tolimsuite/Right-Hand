import {translate as translateGlobal} from '@/locales'
import {
    fetchUserTaskDetailOnce,
    normalizeTaskStatus,
    shouldDeferModalTaskFollowFailure,
    TASK_SSE_TIMEOUT_MS,
    waitUserTaskSseTerminal
} from '@/hooks/use-task-sse-follow'
import type {TaskStreamResult} from '@/hooks/use-task-stream'
import type {UserStoryboardGenerateMultiViewGridImageRequest} from '@/types/business-api'
import {handleSseErrorRecharge, openRechargeModalFromInsufficientBalance} from '@/utils/api'
import {userStoryboardGenerateMultiViewGridImage} from '@/utils/business-api'
import {isBenignTaskSseDisconnectMessage} from '@/utils/task-sse-silent-disconnect'

function parseResultFromRecord(o: Record<string, unknown>): {
    imageUrl: string | null
    recordId: number | null
} {
    const u = o?.imageUrl
    const imageUrl = typeof u === 'string' && u.trim() ? u.trim() : null
    const ridRaw = o?.recordId ?? o?.genRecordId ?? o?.imageId ?? o?.id
    const recordId = ridRaw != null && Number.isFinite(Number(ridRaw)) && Number(ridRaw) > 0 ? Number(ridRaw) : null
    return {imageUrl, recordId}
}

function parseResultData(raw: unknown): {imageUrl: string | null; recordId: number | null} {
    if (raw == null) return {imageUrl: null, recordId: null}
    if (typeof raw === 'object' && !Array.isArray(raw)) {
        return parseResultFromRecord(raw as Record<string, unknown>)
    }
    const s = typeof raw === 'string' ? raw.trim() : ''
    if (!s) return {imageUrl: null, recordId: null}
    try {
        return parseResultFromRecord(JSON.parse(s) as Record<string, unknown>)
    } catch {
        return {imageUrl: null, recordId: null}
    }
}

export type StoryboardMultiViewGridImageTaskResult =
    {ok: true; imageUrl: string; recordId: number | null} | {ok: false; errorMessage: string; deferred?: boolean}

export async function runStoryboardMultiViewGridImageTask(payload: {
    storyboardId: number
    imageUrl: string
    angles: string[]
    modelCode: string
    aspectRatio?: string
    notifyGlobalTasks?: boolean
    onSubmitted?: (info: {taskId: number}) => void
    onProgress?: (p: {percent?: number; stepTitle?: string; message?: string}) => void
}): Promise<StoryboardMultiViewGridImageTaskResult> {
    const {storyboardId, imageUrl, angles, modelCode, aspectRatio, onProgress, onSubmitted} = payload
    const trimmedAngles = angles.map((a) => String(a || '').trim()).filter(Boolean)
    if (trimmedAngles.length !== 1 && trimmedAngles.length !== 9) {
        return {
            ok: false,
            errorMessage: translateGlobal(
                'components.supporting.hooks.use.storyboard.multi.view.grid.image.task.9bab7720'
            )
        }
    }
    if (trimmedAngles.length !== angles.length) {
        return {
            ok: false,
            errorMessage: translateGlobal(
                'components.supporting.hooks.use.storyboard.multi.view.grid.image.task.f7d8ac40'
            )
        }
    }

    const isNineGrid = trimmedAngles.length === 9
    const taskLabel = isNineGrid
        ? translateGlobal('components.supporting.hooks.use.storyboard.multi.view.grid.image.task.033303a1')
        : translateGlobal('components.supporting.hooks.use.storyboard.multi.view.grid.image.task.681dbb1a')
    const timeoutMs = TASK_SSE_TIMEOUT_MS

    let taskId: number
    try {
        const reqBody: UserStoryboardGenerateMultiViewGridImageRequest = {
            storyboardId,
            imageUrl,
            angles: trimmedAngles,
            modelCode,
            ...(aspectRatio ? {aspectRatio} : {})
        }
        const submitted = await userStoryboardGenerateMultiViewGridImage(reqBody)
        taskId = Number(submitted.taskId)
        if (!Number.isFinite(taskId) || taskId <= 0) {
            return {
                ok: false,
                errorMessage: translateGlobal(
                    'components.supporting.hooks.use.storyboard.multi.view.grid.image.task.74aebc4d'
                )
            }
        }
        onSubmitted?.({taskId})
    } catch (e: unknown) {
        const err = e as {msg?: string; message?: string}
        const msg = String(
            err?.msg ||
                err?.message ||
                translateGlobal('components.supporting.hooks.use.storyboard.multi.view.grid.image.task.4815509a', {
                    p0: taskLabel ?? ''
                })
        )
        openRechargeModalFromInsufficientBalance(msg)
        return {ok: false, errorMessage: msg}
    }

    if (payload.notifyGlobalTasks !== false && typeof window !== 'undefined') {
        window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
    }

    return followStoryboardMultiViewGridImageTask({taskId, taskLabel, timeoutMs, onProgress})
}

function buildGridSuccess(parsed: {
    imageUrl: string | null
    recordId: number | null
}): StoryboardMultiViewGridImageTaskResult | null {
    if (!parsed.imageUrl) return null
    return {ok: true, imageUrl: parsed.imageUrl, recordId: parsed.recordId}
}

function resultFromStreamTerminal(r: TaskStreamResult): StoryboardMultiViewGridImageTaskResult | null {
    if (r.type !== 'complete') return null
    return buildGridSuccess(parseResultData(r.data))
}

function resultFromTaskDetail(
    d: Awaited<ReturnType<typeof fetchUserTaskDetailOnce>>,
    taskLabel: string
): StoryboardMultiViewGridImageTaskResult | null {
    if (!d) return null
    const st = normalizeTaskStatus(d.status)
    if (st === 'SUCCEEDED') {
        const hit = buildGridSuccess(parseResultData(d.resultData))
        if (hit) return hit
        return {
            ok: false,
            errorMessage: translateGlobal(
                'components.supporting.hooks.use.storyboard.multi.view.grid.image.task.2725359e'
            )
        }
    }
    if (st === 'CANCELLED') {
        return {
            ok: false,
            errorMessage: translateGlobal(
                'components.supporting.hooks.use.storyboard.multi.view.grid.image.task.44e60ec3'
            )
        }
    }
    if (st === 'FAILED') {
        return {
            ok: false,
            errorMessage: String(
                d.errorMessage ||
                    translateGlobal('components.supporting.hooks.use.storyboard.multi.view.grid.image.task.05bb8501', {
                        p0: taskLabel ?? ''
                    })
            )
        }
    }
    return null
}

export async function followStoryboardMultiViewGridImageTask(payload: {
    taskId: number
    taskLabel: string
    timeoutMs: number
    onProgress?: (p: {percent?: number; stepTitle?: string; message?: string}) => void
}): Promise<StoryboardMultiViewGridImageTaskResult> {
    const {taskId, taskLabel, timeoutMs, onProgress} = payload

    try {
        const terminal = await waitUserTaskSseTerminal({taskId, timeoutMs, onProgress})

        if (terminal.kind === 'superseded') {
            return {ok: false, errorMessage: 'Task SSE superseded', deferred: true}
        }

        if (terminal.kind === 'timeout') {
            const recovered = resultFromTaskDetail(await fetchUserTaskDetailOnce(taskId), taskLabel)
            if (recovered) return recovered
            return {
                ok: false,
                errorMessage: translateGlobal(
                    'components.supporting.hooks.use.storyboard.multi.view.grid.image.task.5dac0ef6',
                    {p0: taskLabel ?? ''}
                )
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

        const recovered = resultFromTaskDetail(await fetchUserTaskDetailOnce(taskId), taskLabel)
        if (recovered) return recovered

        if (r.type === 'error') {
            const msg =
                r.errorMessage ||
                translateGlobal('components.supporting.hooks.use.storyboard.multi.view.grid.image.task.05bb8501', {
                    p0: taskLabel ?? ''
                })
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
                    translateGlobal('components.supporting.hooks.use.storyboard.multi.view.grid.image.task.44e60ec3')
            }
        }

        return {
            ok: false,
            errorMessage: translateGlobal(
                'components.supporting.hooks.use.storyboard.multi.view.grid.image.task.9ac85893',
                {p0: taskLabel ?? ''}
            )
        }
    } catch (e: unknown) {
        const msg = String(
            (e as Error)?.message ||
                translateGlobal('components.supporting.hooks.use.storyboard.multi.view.grid.image.task.2687bdd8', {
                    p0: taskLabel ?? ''
                })
        )
        if (await shouldDeferModalTaskFollowFailure(taskId, msg)) {
            return {ok: false, errorMessage: msg, deferred: true}
        }
        const recovered = resultFromTaskDetail(await fetchUserTaskDetailOnce(taskId), taskLabel)
        if (recovered) return recovered
        openRechargeModalFromInsufficientBalance(msg)
        return {ok: false, errorMessage: msg}
    }
}
