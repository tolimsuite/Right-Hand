import {translate as translateGlobal} from '@/locales'
import {isUserOrMediaTaskOngoing} from '@/hooks/use-task-ongoing'
import {
    fetchUserTaskDetailOnce,
    normalizeTaskStatus,
    resolveUserTaskTerminalOutcome,
    TASK_SSE_TIMEOUT_MS,
    waitUserTaskSseTerminal
} from '@/hooks/use-task-sse-follow'
import type {
    StoryboardVideoEdgeGenerateRequest,
    StoryboardVideoGenerateData,
    StoryboardVideoGenerateRequest,
    StoryboardVideoGridGenerateRequest,
    StoryboardVideoImageGenerateRequest
} from '@/types/business-api'
import {handleSseErrorRecharge, openRechargeModalFromInsufficientBalance} from '@/utils/api'
import {
    userStoryboardGenerateVideo,
    userStoryboardGenerateVideoEdge,
    userStoryboardGenerateVideoGrid,
    userStoryboardGenerateVideoImage,
    userTaskDetailCached,
    userTaskResume
} from '@/utils/business-api'
import {parseTaskPartialFailedData} from '@/utils/task-partial-failed'
import type {TaskSseProgressInput} from '@/utils/task-sse-progress-text'
import {matchesLocalizedPattern} from '@/utils/localized-text-match'

export {isUserOrMediaTaskOngoing as isStoryboardVideoTaskOngoing}

export type StoryboardVideoGenerateProgress = TaskSseProgressInput & {
    percent?: number
}

export type StoryboardVideoGenerateResult =
    | {ok: true; taskId: number; partial?: boolean; data?: unknown}
    | {ok: false; errorMessage: string; deferred?: boolean}

function terminalDataFromTaskDetail(resultData: unknown): unknown {
    if (resultData == null) return null
    if (typeof resultData === 'string') {
        const s = resultData.trim()
        if (!s) return null
        try {
            return JSON.parse(s)
        } catch {
            return null
        }
    }
    return resultData
}

function okTerminalResult(
    taskId: number,
    options?: {partial?: boolean; data?: unknown}
): StoryboardVideoGenerateResult {
    const parsed = parseTaskPartialFailedData(options?.data) ?? options?.data ?? null
    return {
        ok: true,
        taskId,
        ...(options?.partial ? {partial: true} : {}),
        ...(parsed != null ? {data: parsed} : {})
    }
}

export async function followStoryboardVideoGenerateTask(payload: {
    taskId: number
    onProgress?: (p: StoryboardVideoGenerateProgress) => void
}): Promise<StoryboardVideoGenerateResult> {
    const taskId = Number(payload.taskId)
    const {onProgress} = payload

    if (!Number.isFinite(taskId) || taskId <= 0) {
        return {
            ok: false,
            errorMessage: translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.1865e4e0')
        }
    }

    onProgress?.({
        taskId,
        message: translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.cfc8de65'),
        stepTitle: translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.cfc8de65')
    })

    try {
        const cachedDetail = await userTaskDetailCached(taskId)
        const initialProgress: TaskSseProgressInput | null = cachedDetail?.eta
            ? {
                  taskId,
                  status: cachedDetail.status,
                  progress: cachedDetail.eta.displayProgress,
                  eta: cachedDetail.eta
              }
            : null
        if (cachedDetail) {
            const st = normalizeTaskStatus(cachedDetail.status)
            if (st === 'SUCCEEDED' || st === 'PARTIAL_FAILED') {
                return okTerminalResult(taskId, {
                    partial: st === 'PARTIAL_FAILED',
                    data: terminalDataFromTaskDetail(cachedDetail.resultData)
                })
            }
            if (st === 'CANCELLED') {
                return {
                    ok: false,
                    errorMessage: translateGlobal(
                        'components.supporting.hooks.use.storyboard.video.generate.task.44e60ec3'
                    )
                }
            }
            if (st === 'FAILED') {
                const msg = String(
                    cachedDetail.errorMessage ||
                        translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.574ce1f3')
                )
                openRechargeModalFromInsufficientBalance(msg)
                return {ok: false, errorMessage: msg}
            }
        }

        const terminal = await waitUserTaskSseTerminal({
            taskId,
            timeoutMs: TASK_SSE_TIMEOUT_MS,
            initialProgress,
            onProgress: (p) => {
                onProgress?.({
                    ...p,
                    taskId,
                    percent: p.percent
                })
            }
        })

        if (terminal.kind === 'superseded') {
            return {
                ok: false,
                deferred: true,
                errorMessage: 'Task SSE superseded'
            }
        }

        if (terminal.kind === 'timeout') {
            const detail = await fetchUserTaskDetailOnce(taskId)
            const resolved = await resolveUserTaskTerminalOutcome(taskId, {force: true})
            if (resolved.kind === 'succeeded' || resolved.kind === 'partial_failed') {
                return okTerminalResult(taskId, {
                    partial: resolved.kind === 'partial_failed',
                    data: terminalDataFromTaskDetail(detail?.resultData)
                })
            }
            if (resolved.kind === 'cancelled') {
                return {
                    ok: false,
                    errorMessage:
                        resolved.message ||
                        translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.44e60ec3')
                }
            }
            if (resolved.kind === 'failed') {
                const msg =
                    resolved.errorMessage ||
                    translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.574ce1f3')
                openRechargeModalFromInsufficientBalance(msg)
                return {ok: false, errorMessage: msg}
            }
            const ongoing = await isUserOrMediaTaskOngoing(taskId)
            if (!ongoing) return okTerminalResult(taskId, {data: terminalDataFromTaskDetail(detail?.resultData)})
            return {
                ok: false,
                deferred: true,
                errorMessage: translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.bfdaaaa7')
            }
        }

        const r = terminal.event
        if (r.type === 'complete' || r.type === 'partial_failed') {
            return okTerminalResult(taskId, {
                partial: r.type === 'partial_failed',
                data: r.data
            })
        }

        const detail = await fetchUserTaskDetailOnce(taskId)
        const st = normalizeTaskStatus(detail?.status)
        if (st === 'SUCCEEDED' || st === 'PARTIAL_FAILED') {
            return okTerminalResult(taskId, {
                partial: st === 'PARTIAL_FAILED',
                data: terminalDataFromTaskDetail(detail?.resultData)
            })
        }

        if (r.type === 'error') {
            const msg =
                r.errorMessage ||
                String(
                    detail?.errorMessage ||
                        translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.574ce1f3')
                )
            handleSseErrorRecharge(r.errorData, msg)
            return {ok: false, errorMessage: msg}
        }

        if (r.type === 'cancelled') {
            return {
                ok: false,
                errorMessage:
                    r.message ||
                    translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.44e60ec3')
            }
        }

        if (st === 'FAILED') {
            const msg = String(
                detail?.errorMessage ||
                    translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.574ce1f3')
            )
            openRechargeModalFromInsufficientBalance(msg)
            return {ok: false, errorMessage: msg}
        }

        return {
            ok: false,
            errorMessage: String(
                detail?.errorMessage ||
                    translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.d580a57f')
            )
        }
    } catch (e: unknown) {
        const msg = String(
            (e as Error)?.message ||
                translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.7819ea59')
        )
        const name = String((e as {name?: string})?.name || '')
        if (
            name === 'AbortError' ||
            matchesLocalizedPattern(msg, 'components.utils.match.video_generate_task.aborted', 'i')
        ) {
            return {
                ok: false,
                deferred: true,
                errorMessage: translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.bfdaaaa7')
            }
        }
        openRechargeModalFromInsufficientBalance(msg)
        return {ok: false, errorMessage: msg}
    }
}

async function submitAndFollowStoryboardVideoTask(payload: {
    submit: () => Promise<StoryboardVideoGenerateData>
    onProgress?: (p: StoryboardVideoGenerateProgress) => void
    onSubmitted?: (p: {taskId: number}) => void
    notifyGlobalTasks?: boolean
    progressMessage: string
    submitErrorMessage: string
}): Promise<StoryboardVideoGenerateResult> {
    const {submit, onProgress, onSubmitted, progressMessage, submitErrorMessage} = payload

    let submitted: StoryboardVideoGenerateData
    try {
        submitted = await submit()
    } catch (e: unknown) {
        const err = e as {msg?: string; message?: string}
        const msg = String(err?.msg || err?.message || submitErrorMessage)
        openRechargeModalFromInsufficientBalance(msg)
        return {ok: false, errorMessage: msg}
    }

    const items = submitted?.items ?? []
    const acceptedItems = items.filter((item) => item.accepted)
    const rejectedItems = items.filter((item) => !item.accepted)
    if (items.length > 0 && acceptedItems.length === 0) {
        const reason =
            rejectedItems
                .map((item) => item.reason)
                .filter(Boolean)
                .join(translateGlobal('components.shared.9b091a81')) ||
            translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.38a7a2a9')
        return {ok: false, errorMessage: reason}
    }

    const taskId = Number(submitted?.taskId)
    if (!Number.isFinite(taskId) || taskId <= 0) {
        const reason = rejectedItems
            .map((item) => item.reason)
            .filter(Boolean)
            .join(translateGlobal('components.shared.9b091a81'))
        return {
            ok: false,
            errorMessage:
                reason || translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.d8affc76')
        }
    }

    onSubmitted?.({taskId})

    if (payload.notifyGlobalTasks !== false && typeof window !== 'undefined') {
        window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
    }

    const submitStatus = String(submitted.status || '').toUpperCase()
    if (submitStatus === 'SUCCEEDED' || submitStatus === 'PARTIAL_FAILED') {
        return {ok: true, taskId}
    }
    if (submitStatus === 'FAILED') {
        return {
            ok: false,
            errorMessage: translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.574ce1f3')
        }
    }

    onProgress?.({
        taskId,
        message: progressMessage,
        stepTitle: progressMessage
    })

    return followStoryboardVideoGenerateTask({taskId, onProgress})
}

export async function runStoryboardImageVideoGenerateTask(payload: {
    body: StoryboardVideoImageGenerateRequest
    onProgress?: (p: StoryboardVideoGenerateProgress) => void
    onSubmitted?: (p: {taskId: number}) => void
    notifyGlobalTasks?: boolean
}): Promise<StoryboardVideoGenerateResult> {
    return submitAndFollowStoryboardVideoTask({
        submit: () => userStoryboardGenerateVideoImage(payload.body),
        onProgress: payload.onProgress,
        onSubmitted: payload.onSubmitted,
        notifyGlobalTasks: payload.notifyGlobalTasks,
        progressMessage: translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.a05f89f0'),
        submitErrorMessage: translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.ab15e593')
    })
}

export async function runStoryboardMultiVideoGenerateTask(payload: {
    body: StoryboardVideoGenerateRequest
    onProgress?: (p: StoryboardVideoGenerateProgress) => void
    onSubmitted?: (p: {taskId: number}) => void
    notifyGlobalTasks?: boolean
}): Promise<StoryboardVideoGenerateResult> {
    return submitAndFollowStoryboardVideoTask({
        submit: () => userStoryboardGenerateVideo(payload.body),
        onProgress: payload.onProgress,
        onSubmitted: payload.onSubmitted,
        notifyGlobalTasks: payload.notifyGlobalTasks,
        progressMessage: translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.cf16cea5'),
        submitErrorMessage: translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.5e2678c5')
    })
}

export async function runStoryboardEdgeVideoGenerateTask(payload: {
    body: StoryboardVideoEdgeGenerateRequest
    onProgress?: (p: StoryboardVideoGenerateProgress) => void
    onSubmitted?: (p: {taskId: number}) => void
    notifyGlobalTasks?: boolean
}): Promise<StoryboardVideoGenerateResult> {
    return submitAndFollowStoryboardVideoTask({
        submit: () => userStoryboardGenerateVideoEdge(payload.body),
        onProgress: payload.onProgress,
        onSubmitted: payload.onSubmitted,
        notifyGlobalTasks: payload.notifyGlobalTasks,
        progressMessage: translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.cba5174a'),
        submitErrorMessage: translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.f23675e1')
    })
}

export async function runStoryboardGridVideoGenerateTask(payload: {
    body: StoryboardVideoGridGenerateRequest
    onProgress?: (p: StoryboardVideoGenerateProgress) => void
    onSubmitted?: (p: {taskId: number}) => void
    notifyGlobalTasks?: boolean
}): Promise<StoryboardVideoGenerateResult> {
    return submitAndFollowStoryboardVideoTask({
        submit: () => userStoryboardGenerateVideoGrid(payload.body),
        onProgress: payload.onProgress,
        onSubmitted: payload.onSubmitted,
        notifyGlobalTasks: payload.notifyGlobalTasks,
        progressMessage: translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.4bbc66a9'),
        submitErrorMessage: translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.cb0a038f')
    })
}

export async function resumeStoryboardVideoGenerateTask(payload: {
    taskId: number
    onProgress?: (p: StoryboardVideoGenerateProgress) => void
}): Promise<StoryboardVideoGenerateResult> {
    const taskId = Number(payload.taskId)
    if (!Number.isFinite(taskId) || taskId <= 0) {
        return {
            ok: false,
            errorMessage: translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.1865e4e0')
        }
    }
    return submitAndFollowStoryboardVideoTask({
        submit: () => userTaskResume({taskId}) as Promise<StoryboardVideoGenerateData>,
        onProgress: payload.onProgress,
        progressMessage: translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.1e072dbd'),
        submitErrorMessage: translateGlobal('components.supporting.hooks.use.storyboard.video.generate.task.791b14e7')
    })
}

export const runStoryboardI2vGenerateTask = runStoryboardMultiVideoGenerateTask
