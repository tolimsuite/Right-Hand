import type {RouteLikeLocation} from '@/types/route-like'
import {fetchUserTaskDetailOnce, isTerminalTaskStatus} from '@/hooks/use-task-sse-follow'
import {resolveCurrentStep4LiveGenScopeBlobs} from '@/hooks/use-creation-store-hydration'
import type {useCreationStore} from '@/stores/canvas/creation'

type CreationStore = ReturnType<typeof useCreationStore>

function collectPositiveTaskIds(...rawIds: unknown[]): number[] {
    const out: number[] = []
    const seen = new Set<number>()
    for (const raw of rawIds) {
        const n = Number(raw)
        if (!Number.isFinite(n) || n <= 0 || seen.has(n)) continue
        seen.add(n)
        out.push(n)
    }
    return out
}

function shouldClearDualPhaseBatch(
    promptTid: unknown,
    childTid: unknown,
    terminalIds: Set<number>
): boolean {
    const ids = collectPositiveTaskIds(promptTid, childTid)
    if (!ids.length) return false
    return ids.every((id) => terminalIds.has(id))
}

function clearPanelGeneratingForTargets(
    store: CreationStore,
    targetIds: number[],
    kind: 'image' | 'video'
) {
    for (const sid of targetIds) {
        if (!Number.isFinite(sid) || sid <= 0) continue
        if (kind === 'image') {
            if (store.storyboardPanelImageGenStatusByStoryboardId[String(sid)] === 'generating') {
                store.clearStoryboardPanelImageGenStatus(sid)
            }
        } else if (store.storyboardPanelVideoGenStatusByStoryboardId[String(sid)] === 'generating') {
            store.clearStoryboardPanelVideoGenStatus(sid)
        }
    }
}

export async function purgeTerminalStep4LiveGenTasks(
    store: CreationStore,
    route?: RouteLikeLocation
): Promise<void> {
    const candidates = resolveCurrentStep4LiveGenScopeBlobs(store, route)
    const taskIds = new Set<number>()

    for (const id of collectPositiveTaskIds(
        store.storyboardImageBatchActiveTaskId,
        store.storyboardImageBatchActiveImageTaskId,
        store.storyboardVideoBatchActivePromptTaskId,
        store.storyboardVideoBatchActiveVideoTaskId
    )) {
        taskIds.add(id)
    }

    for (const {blob} of candidates) {
        for (const id of collectPositiveTaskIds(
            blob.storyboardImageBatchActiveTaskId,
            blob.storyboardImageBatchActiveImageTaskId,
            blob.storyboardVideoBatchActivePromptTaskId,
            blob.storyboardVideoBatchActiveVideoTaskId
        )) {
            taskIds.add(id)
        }
        for (const snap of Object.values(blob.storyboardImageGenTasksByStoryboardId || {})) {
            const tid = Number(snap?.taskId)
            if (Number.isFinite(tid) && tid > 0) taskIds.add(tid)
        }
        for (const snap of Object.values(blob.storyboardImagePromptGenTasksByStoryboardId || {})) {
            const tid = Number(snap?.taskId)
            if (Number.isFinite(tid) && tid > 0) taskIds.add(tid)
        }
        for (const snap of Object.values(blob.storyboardVideoGenTasksByStoryboardId || {})) {
            const tid = Number(snap?.taskId)
            if (Number.isFinite(tid) && tid > 0) taskIds.add(tid)
        }
        for (const snap of Object.values(blob.storyboardVideoPromptGenTasksByStoryboardId || {})) {
            const tid = Number(snap?.taskId)
            if (Number.isFinite(tid) && tid > 0) taskIds.add(tid)
        }
    }

    if (!taskIds.size) return

    const terminalIds = new Set<number>()
    for (const tid of taskIds) {
        try {
            const detail = await fetchUserTaskDetailOnce(tid)
            if (detail && isTerminalTaskStatus(detail.status)) {
                terminalIds.add(tid)
            }
        } catch {
        }
    }
    if (!terminalIds.size) return

    if (
        shouldClearDualPhaseBatch(
            store.storyboardImageBatchActiveTaskId,
            store.storyboardImageBatchActiveImageTaskId,
            terminalIds
        )
    ) {
        const targets = [...store.storyboardImageBatchTargetStoryboardIds]
        store.setStoryboardImageBatchGenerating(false)
        store.clearStoryboardImageBatchProgress()
        store.clearStoryboardImageBatchTargetStoryboardIds()
        clearPanelGeneratingForTargets(store, targets, 'image')
    }

    if (
        shouldClearDualPhaseBatch(
            store.storyboardVideoBatchActivePromptTaskId,
            store.storyboardVideoBatchActiveVideoTaskId,
            terminalIds
        )
    ) {
        store.finalizeStoryboardVideoBatchGeneration()
    }

    for (const {key, blob} of candidates) {
        for (const [sid, snap] of Object.entries(blob.storyboardImageGenTasksByStoryboardId || {})) {
            const tid = Number(snap?.taskId)
            if (Number.isFinite(tid) && tid > 0 && terminalIds.has(tid)) {
                store.clearStoryboardImageGenTask(Number(sid), key)
                store.clearStoryboardPanelImageGenStatus(Number(sid))
            }
        }
        for (const [sid, snap] of Object.entries(blob.storyboardImagePromptGenTasksByStoryboardId || {})) {
            const tid = Number(snap?.taskId)
            if (Number.isFinite(tid) && tid > 0 && terminalIds.has(tid)) {
                store.clearStoryboardImagePromptGenTask(Number(sid), key)
            }
        }
        for (const [sid, snap] of Object.entries(blob.storyboardVideoGenTasksByStoryboardId || {})) {
            const tid = Number(snap?.taskId)
            if (Number.isFinite(tid) && tid > 0 && terminalIds.has(tid)) {
                store.clearStoryboardVideoGenTask(Number(sid), key)
                if (store.storyboardPanelVideoGenStatusByStoryboardId[String(sid)] === 'generating') {
                    store.clearStoryboardPanelVideoGenStatus(Number(sid))
                }
            }
        }
        for (const [sid, snap] of Object.entries(blob.storyboardVideoPromptGenTasksByStoryboardId || {})) {
            const tid = Number(snap?.taskId)
            if (Number.isFinite(tid) && tid > 0 && terminalIds.has(tid)) {
                store.clearStoryboardVideoPromptGenTask(Number(sid), key)
            }
        }

        const patch: Record<string, unknown> = {}
        if (
            shouldClearDualPhaseBatch(
                blob.storyboardImageBatchActiveTaskId,
                blob.storyboardImageBatchActiveImageTaskId,
                terminalIds
            )
        ) {
            patch.isGeneratingStoryboardImageBatch = false
            patch.storyboardImageBatchActiveTaskId = null
            patch.storyboardImageBatchActiveImageTaskId = null
            patch.storyboardImageBatchTargetStoryboardIds = []
        }
        if (
            shouldClearDualPhaseBatch(
                blob.storyboardVideoBatchActivePromptTaskId,
                blob.storyboardVideoBatchActiveVideoTaskId,
                terminalIds
            )
        ) {
            patch.isGeneratingStoryboardVideo = false
            patch.storyboardVideoBatchActivePromptTaskId = null
            patch.storyboardVideoBatchActiveVideoTaskId = null
            patch.storyboardVideoBatchTargetStoryboardIds = []
        }
        if (Object.keys(patch).length) {
            store.mergeStep4PlusLiveGenForScopeKey(key, patch as never)
        }
    }

    const stillHasModalVideoTasks = resolveCurrentStep4LiveGenScopeBlobs(store, route).some(
        ({blob}) => Object.keys(blob.storyboardVideoGenTasksByStoryboardId || {}).length > 0
    )
    const hasActiveVideoBatchIds =
        store.storyboardVideoBatchActivePromptTaskId != null ||
        store.storyboardVideoBatchActiveVideoTaskId != null
    if (
        store.isGeneratingStoryboardVideo &&
        !stillHasModalVideoTasks &&
        !hasActiveVideoBatchIds
    ) {
        store.setGeneratingStoryboardVideo(false)
    }

    store.syncStep4PlusLiveGenToCurrentScope()
}
