import {useCreationStore} from '@/stores/canvas/creation'
import {captureCreationLiveGenScope, matchesCreationLiveGenScope} from '@/hooks/use-creation-live-gen-scope-guard'
import type {StoryboardPanel} from '@/types/creation'
import {
    isStoryboardScriptBatchTask,
    parseStoryboardScriptTaskId as parseTaskId
} from '@/utils/storyboard-script-batch-track'
import {requestCancelUserTaskById} from '@/utils/user-task-cancel-flow'

export interface StoryboardScriptTaskControlRuntime {
    activeTaskId: { value: number | null }
    getStore: () => ReturnType<typeof useCreationStore.getState>
    getFollowInFlight: () => Promise<{
        ok: boolean
        panels: StoryboardPanel[]
        message?: string
    }> | null
    setStopRequested: (value: boolean) => void
    closeStream: () => void
    refreshPanelsFromApi: () => Promise<StoryboardPanel[]>
    syncActiveTaskIdToStore: (taskId: number | null) => void
    resumeTrackFromGlobal: (
        taskId: number,
        currentPanels: StoryboardPanel[]
    ) => Promise<{ ok: boolean; panels: StoryboardPanel[]; message?: string }>
    nextResumeFollowGeneration: () => number
}

export function createStoryboardScriptTaskControls(
    runtime: StoryboardScriptTaskControlRuntime
) {
    const {
        activeTaskId,
        getStore,
        closeStream,
        refreshPanelsFromApi,
        syncActiveTaskIdToStore,
        resumeTrackFromGlobal
    } = runtime

    async function requestStop() {
        const scope = captureCreationLiveGenScope()
        runtime.setStopRequested(true)
        closeStream()
        const taskId = activeTaskId.value
        if (taskId) {
            try {
                await requestCancelUserTaskById(taskId)
            } catch {
            }
        }
        if (runtime.getFollowInFlight()) {
            try {
                await runtime.getFollowInFlight()
            } catch {
            }
        } else {
            try {
                if (matchesCreationLiveGenScope(scope)) await refreshPanelsFromApi()
            } catch {
            }
        }
        if (matchesCreationLiveGenScope(scope) && activeTaskId.value === taskId) syncActiveTaskIdToStore(null)
    }

    function onGlobalStopTask(event: Event) {
        const detail = (event as CustomEvent<{ taskId?: number; taskType?: string | null }>).detail
        const id = parseTaskId(detail?.taskId)
        if (!id) return
        if (!isStoryboardScriptBatchTask(detail?.taskType) && activeTaskId.value !== id) return
        if (activeTaskId.value === id || getStore().storyboardScriptActiveTaskId === id) {
            void requestStop()
        }
    }

    function onGlobalTrackTask(
        event: Event,
        onDone?: (result: { ok: boolean; panels: StoryboardPanel[]; message?: string }) => void
    ) {
        const detail = (event as CustomEvent<{ taskId?: number; taskType?: string | null }>).detail
        if (!isStoryboardScriptBatchTask(detail?.taskType)) return
        const id = parseTaskId(detail?.taskId)
        if (!id) return
        void resumeTrackFromGlobal(
            id,
            getStore().formData.storyboardScript.panels as StoryboardPanel[]
        ).then((result) => onDone?.(result))
    }

    function cancelResumeFollow() {
        runtime.nextResumeFollowGeneration()
        closeStream()
    }

    return {
        requestStop,
        onGlobalStopTask,
        onGlobalTrackTask,
        cancelResumeFollow
    }
}
