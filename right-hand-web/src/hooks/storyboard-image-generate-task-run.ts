import {translate as translateGlobal} from '@/locales'
import type {StoryboardGenerateImageData, StoryboardGenerateImageRequest} from '@/types/business-api'
import {openRechargeModalFromInsufficientBalance} from '@/utils/api'
import {userStoryboardGenerateImage} from '@/utils/business-api'
import {type ProjectEpisodeContext} from '@/utils/storyboard-record-batch'
import {
    buildStoryboardImageSuccess,
    emitStoryboardImageCompleteProgress,
    parseCompleteData,
    type StoryboardImageGenerateProgress,
    type StoryboardImageGenerateResult,
    validateSubmitItems
} from '@/hooks/storyboard-image-generate-task-core'
import {followStoryboardImageGenerateTask} from '@/hooks/storyboard-image-generate-task-follow'

export async function runStoryboardImageGenerateTask(payload: {
    body: StoryboardGenerateImageRequest
    projectEpisode?: ProjectEpisodeContext | null
    onProgress?: (p: StoryboardImageGenerateProgress) => void
    onSubmitted?: (p: {taskId: number; recordId: number | null}) => void
    notifyGlobalTasks?: boolean
}): Promise<StoryboardImageGenerateResult> {
    const {body, onProgress, onSubmitted, projectEpisode} = payload
    const storyboardId = Number(body.storyboardIds?.[0])
    if (!Number.isFinite(storyboardId) || storyboardId <= 0) {
        return {
            ok: false,
            errorMessage: translateGlobal('components.supporting.hooks.storyboard.image.generate.task.run.ea33ca66')
        }
    }

    let submitted: StoryboardGenerateImageData
    try {
        submitted = await userStoryboardGenerateImage(body)
    } catch (e: unknown) {
        const err = e as {msg?: string; message?: string}
        const msg = String(
            err?.msg ||
                err?.message ||
                translateGlobal('components.supporting.hooks.storyboard.image.generate.task.run.c5a525fa')
        )
        openRechargeModalFromInsufficientBalance(msg)
        return {ok: false, errorMessage: msg}
    }

    const rejectReason = validateSubmitItems(submitted)
    if (rejectReason) {
        return {ok: false, errorMessage: rejectReason}
    }

    const taskId = Number(submitted?.taskId)
    if (!Number.isFinite(taskId) || taskId <= 0) {
        const items = submitted?.items ?? []
        const reason = items
            .filter((item) => !item.accepted)
            .map((item) => item.reason)
            .filter(Boolean)
            .join(translateGlobal('components.shared.9b091a81'))
        return {
            ok: false,
            errorMessage:
                reason || translateGlobal('components.supporting.hooks.storyboard.image.generate.task.run.d8affc76')
        }
    }

    onSubmitted?.({taskId, recordId: null})

    if (payload.notifyGlobalTasks !== false && typeof window !== 'undefined') {
        window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
    }

    const submitStatus = String(submitted.status || '').toUpperCase()
    if (submitStatus === 'SUCCEEDED') {
        const parsed = parseCompleteData(submitted)
        if (parsed.imageUrl || parsed.recordId || parsed.items.length) {
            emitStoryboardImageCompleteProgress(onProgress, {taskId, storyboardId, data: submitted})
            return buildStoryboardImageSuccess({
                parsed,
                taskId,
                storyboardId,
                recordId: null,
                projectEpisode
            })
        }
    }
    if (submitStatus === 'FAILED') {
        return {
            ok: false,
            errorMessage: translateGlobal('components.supporting.hooks.storyboard.image.generate.task.run.02dd55a3')
        }
    }

    return followStoryboardImageGenerateTask({
        taskId,
        storyboardId,
        recordId: null,
        projectEpisode,
        onProgress: (p) => {
            onProgress?.({
                ...p,
                totalCount: p.totalCount ?? body.count ?? 1
            })
        }
    })
}
