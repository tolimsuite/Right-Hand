import {translate as translateGlobal} from '@/locales'
import {
    fetchUserTaskDetailOnce,
    isOngoingUserTaskStatus,
    normalizeTaskStatus,
    shouldDeferModalTaskFollowFailure,
    TASK_SSE_TIMEOUT_MS,
    waitUserTaskSseTerminal
} from '@/hooks/use-task-sse-follow'
import type {StoryboardGenerateImageData} from '@/types/business-api'
import {handleSseErrorRecharge, openRechargeModalFromInsufficientBalance} from '@/utils/api'
import {userTaskResume} from '@/utils/business-api'
import {type ProjectEpisodeContext} from '@/utils/storyboard-record-batch'
import {
    getTaskBackgroundRunningMessage,
    shouldPreferSseBusinessTerminalOverOngoingDetail
} from '@/utils/task-sse-silent-disconnect'
import {
    dispatchStoryboardImageGenSseTerminal,
    emitStoryboardImageCompleteProgress,
    fetchRecordFileUrl,
    resultFromStreamTerminal,
    resultFromTaskDetail,
    type StoryboardImageBatchGenerateResult,
    type StoryboardImageGenerateProgress,
    type StoryboardImageGenerateResult,
    submitAndFollowStoryboardImageBatchTask
} from '@/hooks/storyboard-image-generate-task-core'

export async function followStoryboardImageBatchGenerateTask(payload: {
    taskId: number
    onProgress?: (p: StoryboardImageGenerateProgress) => void
}): Promise<StoryboardImageBatchGenerateResult> {
    const taskId = Number(payload.taskId)
    const {onProgress} = payload

    if (!Number.isFinite(taskId) || taskId <= 0) {
        return {
            ok: false,
            errorMessage: translateGlobal('components.supporting.hooks.storyboard.image.generate.task.follow.1865e4e0')
        }
    }

    try {
        const terminal = await waitUserTaskSseTerminal({
            taskId,
            timeoutMs: TASK_SSE_TIMEOUT_MS,
            onProgress: (p) => {
                onProgress?.({
                    taskId,
                    percent: p.percent,
                    stepTitle: p.stepTitle,
                    message: p.message
                })
            }
        })

        if (terminal.kind === 'superseded') {
            return {ok: false, errorMessage: 'Task SSE superseded', deferred: true}
        }

        if (terminal.kind === 'timeout') {
            const detail = await fetchUserTaskDetailOnce(taskId)
            const st = normalizeTaskStatus(detail?.status)
            if (st === 'SUCCEEDED' || st === 'PARTIAL_FAILED') {
                return {ok: true, taskId, partial: st === 'PARTIAL_FAILED'}
            }
            if (isOngoingUserTaskStatus(st)) {
                return {ok: false, errorMessage: getTaskBackgroundRunningMessage()}
            }
            if (st === 'CANCELLED')
                return {
                    ok: false,
                    errorMessage: translateGlobal(
                        'components.supporting.hooks.storyboard.image.generate.task.follow.44e60ec3'
                    )
                }
            if (st === 'FAILED') {
                const msg = String(
                    detail?.errorMessage ||
                        translateGlobal('components.supporting.hooks.storyboard.image.generate.task.follow.f133f05a')
                )
                openRechargeModalFromInsufficientBalance(msg)
                return {ok: false, errorMessage: msg}
            }
            return {
                ok: false,
                errorMessage: translateGlobal(
                    'components.supporting.hooks.storyboard.image.generate.task.follow.f2d63397'
                )
            }
        }

        const r = terminal.event
        if (r.type === 'complete' || r.type === 'partial_failed') {
            emitStoryboardImageCompleteProgress(onProgress, {taskId, storyboardId: 0, data: r.data})
        }
        if (r.type === 'complete') {
            return {ok: true, taskId}
        }
        if (r.type === 'partial_failed') {
            return {ok: true, taskId, partial: true}
        }

        const detail = await fetchUserTaskDetailOnce(taskId)
        const st = normalizeTaskStatus(detail?.status)
        if (st === 'SUCCEEDED' || st === 'PARTIAL_FAILED') {
            return {ok: true, taskId, partial: st === 'PARTIAL_FAILED'}
        }
        if (isOngoingUserTaskStatus(st) && !shouldPreferSseBusinessTerminalOverOngoingDetail(r)) {
            return {ok: false, errorMessage: getTaskBackgroundRunningMessage()}
        }

        if (r.type === 'error') {
            const msg =
                r.errorMessage ||
                String(
                    detail?.errorMessage ||
                        translateGlobal('components.supporting.hooks.storyboard.image.generate.task.follow.f133f05a')
                )
            handleSseErrorRecharge(r.errorData, msg)
            dispatchStoryboardImageGenSseTerminal({taskId, ok: false, errorMessage: msg})
            return {ok: false, errorMessage: msg}
        }

        if (r.type === 'cancelled') {
            const msg =
                r.message ||
                translateGlobal('components.supporting.hooks.storyboard.image.generate.task.follow.44e60ec3')
            dispatchStoryboardImageGenSseTerminal({taskId, ok: false, errorMessage: msg})
            return {ok: false, errorMessage: msg}
        }

        if (st === 'FAILED') {
            const msg = String(
                detail?.errorMessage ||
                    translateGlobal('components.supporting.hooks.storyboard.image.generate.task.follow.f133f05a')
            )
            openRechargeModalFromInsufficientBalance(msg)
            dispatchStoryboardImageGenSseTerminal({taskId, ok: false, errorMessage: msg})
            return {ok: false, errorMessage: msg}
        }

        const batchFallbackMsg = String(
            detail?.errorMessage ||
                translateGlobal('components.supporting.hooks.storyboard.image.generate.task.follow.47a372cc')
        )
        dispatchStoryboardImageGenSseTerminal({taskId, ok: false, errorMessage: batchFallbackMsg})
        return {ok: false, errorMessage: batchFallbackMsg}
    } catch (e: unknown) {
        const msg = String(
            (e as Error)?.message ||
                translateGlobal('components.supporting.hooks.storyboard.image.generate.task.follow.cc054635')
        )
        try {
            const detail = await fetchUserTaskDetailOnce(taskId)
            if (isOngoingUserTaskStatus(detail?.status)) {
                return {ok: false, errorMessage: getTaskBackgroundRunningMessage()}
            }
        } catch {}
        openRechargeModalFromInsufficientBalance(msg)
        dispatchStoryboardImageGenSseTerminal({taskId, ok: false, errorMessage: msg})
        return {ok: false, errorMessage: msg}
    }
}

export async function resumeStoryboardImageGenerateTask(payload: {
    taskId: number
    onProgress?: (p: StoryboardImageGenerateProgress) => void
}): Promise<StoryboardImageBatchGenerateResult> {
    const taskId = Number(payload.taskId)
    if (!Number.isFinite(taskId) || taskId <= 0) {
        return {
            ok: false,
            errorMessage: translateGlobal('components.supporting.hooks.storyboard.image.generate.task.follow.1865e4e0')
        }
    }
    return submitAndFollowStoryboardImageBatchTask({
        submit: () => userTaskResume({taskId}) as Promise<StoryboardGenerateImageData>,
        followTask: followStoryboardImageBatchGenerateTask,
        onProgress: payload.onProgress,
        progressMessage: translateGlobal('components.supporting.hooks.storyboard.image.generate.task.follow.ddb55890'),
        submitErrorMessage: translateGlobal(
            'components.supporting.hooks.storyboard.image.generate.task.follow.ef3746fd'
        )
    })
}

export async function followStoryboardImageGenerateTask(payload: {
    taskId: number
    storyboardId: number
    recordId?: number | null
    projectEpisode?: ProjectEpisodeContext | null
    onProgress?: (p: StoryboardImageGenerateProgress) => void
}): Promise<StoryboardImageGenerateResult> {
    const taskId = Number(payload.taskId)
    const storyboardId = Number(payload.storyboardId)
    const recordId =
        payload.recordId != null && Number.isFinite(Number(payload.recordId)) && Number(payload.recordId) > 0
            ? Number(payload.recordId)
            : null
    const {onProgress, projectEpisode} = payload
    const ctx = {taskId, storyboardId, recordId, projectEpisode}

    if (!Number.isFinite(taskId) || taskId <= 0) {
        return {
            ok: false,
            errorMessage: translateGlobal('components.supporting.hooks.storyboard.image.generate.task.follow.1865e4e0')
        }
    }

    try {
        const terminal = await waitUserTaskSseTerminal({
            taskId,
            timeoutMs: TASK_SSE_TIMEOUT_MS,
            onProgress: (p) => {
                onProgress?.({
                    percent: p.percent,
                    stepTitle: p.stepTitle,
                    message: p.message,
                    taskId,
                    recordId
                })
            }
        })

        if (terminal.kind === 'superseded') {
            return {ok: false, errorMessage: 'Task SSE superseded', deferred: true}
        }

        if (terminal.kind === 'timeout') {
            if (recordId != null && Number.isFinite(storyboardId) && storyboardId > 0) {
                const url = await fetchRecordFileUrl(projectEpisode, storyboardId, recordId)
                if (url) return {ok: true, taskId, recordId, imageUrl: url}
            }
            const recovered = await resultFromTaskDetail(await fetchUserTaskDetailOnce(taskId), ctx)
            if (recovered) {
                if (recovered.ok) {
                    emitStoryboardImageCompleteProgress(onProgress, {
                        taskId,
                        storyboardId,
                        data: {
                            recordId: recovered.recordId,
                            recordIds: recovered.recordIds,
                            imageUrl: recovered.imageUrl,
                            items: recovered.items
                        },
                        fallbackRecordId: recordId
                    })
                }
                return recovered
            }
            return {
                ok: false,
                errorMessage: translateGlobal(
                    'components.supporting.hooks.storyboard.image.generate.task.follow.f2d63397'
                )
            }
        }

        const r = terminal.event
        if (r.type === 'error' && (await shouldDeferModalTaskFollowFailure(taskId, r.errorMessage))) {
            return {ok: false, errorMessage: r.errorMessage, deferred: true}
        }
        if (r.type === 'complete' || r.type === 'partial_failed') {
            emitStoryboardImageCompleteProgress(onProgress, {
                taskId,
                storyboardId,
                data: r.data,
                fallbackRecordId: recordId
            })
        }
        const fromStream = await resultFromStreamTerminal(r, ctx)
        if (fromStream) return fromStream

        const recovered = await resultFromTaskDetail(await fetchUserTaskDetailOnce(taskId), ctx)
        if (recovered) {
            if (recovered.ok) {
                emitStoryboardImageCompleteProgress(onProgress, {
                    taskId,
                    storyboardId,
                    data: {
                        recordId: recovered.recordId,
                        recordIds: recovered.recordIds,
                        imageUrl: recovered.imageUrl,
                        items: recovered.items
                    },
                    fallbackRecordId: recordId
                })
            } else {
                dispatchStoryboardImageGenSseTerminal({
                    taskId,
                    storyboardId,
                    ok: false,
                    errorMessage:
                        'errorMessage' in recovered
                            ? recovered.errorMessage
                            : translateGlobal(
                                  'components.supporting.hooks.storyboard.image.generate.task.follow.f133f05a'
                              )
                })
            }
            return recovered
        }

        if (r.type === 'error') {
            const msg =
                r.errorMessage ||
                translateGlobal('components.supporting.hooks.storyboard.image.generate.task.follow.f133f05a')
            handleSseErrorRecharge(r.errorData, msg)
            dispatchStoryboardImageGenSseTerminal({
                taskId,
                storyboardId,
                ok: false,
                errorMessage: msg
            })
            return {ok: false, errorMessage: msg}
        }

        if (r.type === 'cancelled') {
            const msg =
                r.message ||
                translateGlobal('components.supporting.hooks.storyboard.image.generate.task.follow.44e60ec3')
            dispatchStoryboardImageGenSseTerminal({
                taskId,
                storyboardId,
                ok: false,
                errorMessage: msg
            })
            return {ok: false, errorMessage: msg}
        }

        if (recordId != null && Number.isFinite(storyboardId) && storyboardId > 0) {
            const url = await fetchRecordFileUrl(projectEpisode, storyboardId, recordId)
            if (url) return {ok: true, taskId, recordId, imageUrl: url}
        }

        const fallbackMsg = translateGlobal(
            'components.supporting.hooks.storyboard.image.generate.task.follow.47a372cc'
        )
        dispatchStoryboardImageGenSseTerminal({
            taskId,
            storyboardId,
            ok: false,
            errorMessage: fallbackMsg
        })
        return {ok: false, errorMessage: fallbackMsg}
    } catch (e: unknown) {
        if (recordId != null && Number.isFinite(storyboardId) && storyboardId > 0) {
            const url = await fetchRecordFileUrl(projectEpisode, storyboardId, recordId)
            if (url) return {ok: true, taskId, recordId, imageUrl: url}
        }
        const msg = String(
            (e as Error)?.message ||
                translateGlobal('components.supporting.hooks.storyboard.image.generate.task.follow.cc054635')
        )
        openRechargeModalFromInsufficientBalance(msg)
        dispatchStoryboardImageGenSseTerminal({
            taskId,
            storyboardId,
            ok: false,
            errorMessage: msg
        })
        return {ok: false, errorMessage: msg}
    }
}
