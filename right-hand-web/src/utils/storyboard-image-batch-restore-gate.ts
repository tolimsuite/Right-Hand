import {
    isContextSwitchKeepAliveMessage,
    isNavigationOrSuspendBatchMessage,
    isTaskBackgroundRunningMessage
} from '@/utils/task-sse-silent-disconnect'


export function shouldDropImageBatchRestoreBecauseFollowing(following: boolean): boolean {
    return Boolean(following)
}

export function shouldRestoreImageBatchSse(input: {
    isGenerating: boolean
    following: boolean
    hasServerStoryboardIds?: boolean
    hasActiveTaskId?: boolean
}): boolean {
    if (input.following) return false
    if (input.hasActiveTaskId) return true
    return Boolean(input.isGenerating && input.hasServerStoryboardIds)
}

function positiveIds(ids: number[]): number[] {
    return ids.filter((id) => Number.isFinite(id) && id > 0)
}

export function resolveImageBatchLoadingTargetIds(
    targets: number[],
    storyboardIds: number[]
): number[] {
    const explicit = positiveIds(targets)
    return explicit.length ? explicit : positiveIds(storyboardIds)
}

export function shouldClearNonTargetImageBatchPanelStatus(
    explicitTargets: number[],
    storyboardId: number
): boolean {
    const explicit = positiveIds(explicitTargets)
    return explicit.length > 0 && !explicit.includes(storyboardId)
}

export function buildImageBatchScopePreserveOnContextSwitch(input: {
    promptTaskId?: number | null
    imageTaskId?: number | null
}): {
    isGeneratingStoryboardImageBatch: true
    storyboardImageBatchActiveTaskId?: number
    storyboardImageBatchActiveImageTaskId?: number
} {
    const out: {
        isGeneratingStoryboardImageBatch: true
        storyboardImageBatchActiveTaskId?: number
        storyboardImageBatchActiveImageTaskId?: number
    } = {isGeneratingStoryboardImageBatch: true}
    const promptId = Number(input.promptTaskId)
    if (Number.isFinite(promptId) && promptId > 0) out.storyboardImageBatchActiveTaskId = promptId
    const imageId = Number(input.imageTaskId)
    if (Number.isFinite(imageId) && imageId > 0) out.storyboardImageBatchActiveImageTaskId = imageId
    return out
}

export function buildVideoBatchScopePreserveOnContextSwitch(input: {
    promptTaskId?: number | null
    videoTaskId?: number | null
}): {
    isGeneratingStoryboardVideo: true
    storyboardVideoBatchActivePromptTaskId?: number
    storyboardVideoBatchActiveVideoTaskId?: number
} {
    const out: {
        isGeneratingStoryboardVideo: true
        storyboardVideoBatchActivePromptTaskId?: number
        storyboardVideoBatchActiveVideoTaskId?: number
    } = {isGeneratingStoryboardVideo: true}
    const promptId = Number(input.promptTaskId)
    if (Number.isFinite(promptId) && promptId > 0) {
        out.storyboardVideoBatchActivePromptTaskId = promptId
    }
    const videoId = Number(input.videoTaskId)
    if (Number.isFinite(videoId) && videoId > 0) {
        out.storyboardVideoBatchActiveVideoTaskId = videoId
    }
    return out
}

export function shouldKeepVideoBatchLoadingAfterFollowMessage(message: unknown): boolean {
    const text = String(message ?? '')
    return (
        isNavigationOrSuspendBatchMessage(message) ||
        isTaskBackgroundRunningMessage(message) ||
        isContextSwitchKeepAliveMessage(message) ||
        text.includes('出片任务未就绪') ||
        text.includes('分镜尚未保存')
    )
}

export function shouldTrustPersistedTaskIdOnListMiss(input: {
    taskListOk: boolean
    isGenerating: boolean
    hasPanelGenerating?: boolean
}): boolean {
    return Boolean(input.isGenerating || !input.taskListOk || input.hasPanelGenerating)
}
