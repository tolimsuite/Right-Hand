import {translate as translateGlobal} from '@/locales'
import {
    fetchUserTaskDetailOnce,
    normalizeTaskStatus,
    shouldDeferModalTaskFollowFailure,
    TASK_SSE_TIMEOUT_MS,
    waitUserTaskSseTerminal
} from '@/hooks/use-task-sse-follow'
import type {TaskStreamResult} from '@/hooks/use-task-stream'
import type {EditImageCompleteData, UserStoryboardGenerateEditImageRequest} from '@/types/business-api'
import {handleSseErrorRecharge, openRechargeModalFromInsufficientBalance} from '@/utils/api'
import {userStoryboardGenerateEditImage} from '@/utils/business-api'
import {isBenignTaskSseDisconnectMessage} from '@/utils/task-sse-silent-disconnect'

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

export type StoryboardEditImageTaskResult =
    | {
          ok: true
          items: Array<{imageId: number; imageUrl: string; recordId?: number}>
          failCount?: number
          failedItems?: Array<{index: number; message: string}>
      }
    | {ok: false; errorMessage: string; deferred?: boolean}

export async function runStoryboardEditImageTask(payload: {
    storyboardId: number
    referenceImage: string
    prompt: string
    modelCode: string
    aspectRatio: string
    size: string
    imageCount: number
    notifyGlobalTasks?: boolean
    onSubmitted?: (info: {taskId: number}) => void
    onProgress?: (p: {
        percent?: number
        stepTitle?: string
        message?: string
        successCount?: number
        totalCount?: number
        items?: Array<{imageId: number; imageUrl: string; recordId?: number}>
    }) => void
}): Promise<StoryboardEditImageTaskResult> {
    const {storyboardId, referenceImage, prompt, modelCode, aspectRatio, size, imageCount, onSubmitted, onProgress} =
        payload

    let taskId: number
    try {
        const reqBody: UserStoryboardGenerateEditImageRequest = {
            storyboardId,
            referenceImage,
            prompt,
            modelCode,
            aspectRatio,
            size,
            imageCount
        }
        const submitted = await userStoryboardGenerateEditImage(reqBody)
        taskId = Number(submitted.taskId)
        if (!Number.isFinite(taskId) || taskId <= 0) {
            return {
                ok: false,
                errorMessage: translateGlobal('components.supporting.hooks.use.storyboard.edit.image.task.74aebc4d')
            }
        }
        onSubmitted?.({taskId})
    } catch (e: unknown) {
        const err = e as {msg?: string; message?: string}
        const msg = String(
            err?.msg ||
                err?.message ||
                translateGlobal('components.supporting.hooks.use.storyboard.edit.image.task.85b81297')
        )
        openRechargeModalFromInsufficientBalance(msg)
        return {ok: false, errorMessage: msg}
    }

    if (payload.notifyGlobalTasks !== false && typeof window !== 'undefined') {
        window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
    }

    return followStoryboardEditImageTask({taskId, onProgress})
}

function buildEditSuccess(result: EditImageCompleteData | null): StoryboardEditImageTaskResult | null {
    if (!result?.items?.length) return null
    return {
        ok: true,
        items: result.items,
        failCount: result.failCount,
        failedItems: result.failedItems
    }
}

function emitEditImageCompleteProgress(
    onProgress:
        | ((p: {
              percent?: number
              stepTitle?: string
              message?: string
              successCount?: number
              totalCount?: number
              items?: Array<{imageId: number; imageUrl: string; recordId?: number}>
          }) => void)
        | undefined,
    data: unknown
) {
    if (!onProgress) return
    const parsed = parseResultData(data)
    if (!parsed?.items?.length) return
    onProgress({
        successCount: parsed.items.length,
        totalCount: parsed.imageCount ?? parsed.items.length,
        items: parsed.items,
        message: translateGlobal('components.supporting.hooks.use.storyboard.edit.image.task.b3e8f1f6'),
        stepTitle: translateGlobal('components.supporting.hooks.use.storyboard.edit.image.task.b3e8f1f6')
    })
}

function resultFromStreamTerminal(r: TaskStreamResult): StoryboardEditImageTaskResult | null {
    if (r.type === 'complete' || r.type === 'partial_failed') {
        return buildEditSuccess(parseResultData(r.data))
    }
    return null
}

function resultFromTaskDetail(
    d: Awaited<ReturnType<typeof fetchUserTaskDetailOnce>>
): StoryboardEditImageTaskResult | null {
    if (!d) return null
    const st = normalizeTaskStatus(d.status)
    if (st === 'SUCCEEDED') {
        const hit = buildEditSuccess(parseResultData(d.resultData))
        if (hit) return hit
        return {
            ok: false,
            errorMessage: translateGlobal('components.supporting.hooks.use.storyboard.edit.image.task.cc8e5e60')
        }
    }
    if (st === 'CANCELLED') {
        const hit = buildEditSuccess(parseResultData(d.resultData))
        if (hit) return hit
        return {
            ok: false,
            errorMessage: translateGlobal('components.supporting.hooks.use.storyboard.edit.image.task.44e60ec3')
        }
    }
    if (st === 'FAILED') {
        return {
            ok: false,
            errorMessage: String(
                d.errorMessage || translateGlobal('components.supporting.hooks.use.storyboard.edit.image.task.0c5c29c4')
            )
        }
    }
    return null
}

export async function followStoryboardEditImageTask(payload: {
    taskId: number
    onProgress?: (p: {
        percent?: number
        stepTitle?: string
        message?: string
        successCount?: number
        totalCount?: number
        items?: Array<{imageId: number; imageUrl: string; recordId?: number}>
    }) => void
}): Promise<StoryboardEditImageTaskResult> {
    const taskId = Number(payload.taskId)
    const {onProgress} = payload

    try {
        const terminal = await waitUserTaskSseTerminal({
            taskId,
            timeoutMs: TASK_SSE_TIMEOUT_MS,
            onProgress: (p) => onProgress?.(p)
        })

        if (terminal.kind === 'superseded') {
            return {ok: false, errorMessage: 'Task SSE superseded', deferred: true}
        }

        if (terminal.kind === 'timeout') {
            const recovered = resultFromTaskDetail(await fetchUserTaskDetailOnce(taskId))
            if (recovered) return recovered
            return {
                ok: false,
                errorMessage: translateGlobal('components.supporting.hooks.use.storyboard.edit.image.task.7f555712')
            }
        }

        const r = terminal.event
        if (r.type === 'complete' || r.type === 'partial_failed') {
            emitEditImageCompleteProgress(onProgress, r.data)
        }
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
                r.errorMessage || translateGlobal('components.supporting.hooks.use.storyboard.edit.image.task.0c5c29c4')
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
                    r.message || translateGlobal('components.supporting.hooks.use.storyboard.edit.image.task.44e60ec3')
            }
        }

        return {
            ok: false,
            errorMessage: translateGlobal('components.supporting.hooks.use.storyboard.edit.image.task.48d7b757')
        }
    } catch (e: unknown) {
        const msg = String(
            (e as Error)?.message ||
                translateGlobal('components.supporting.hooks.use.storyboard.edit.image.task.a6d8b193')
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
