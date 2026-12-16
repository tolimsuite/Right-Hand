'use client'

import {translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import {captureCreationLiveGenScope, matchesCreationLiveGenScope} from '@/hooks/use-creation-live-gen-scope-guard'
import {getRouteLikeSnapshot} from '@/hooks/use-route-like'
import {useCreationStore} from '@/stores/canvas/creation'
import type {StoryboardPanel} from '@/types/creation'
import type {UserTaskDetailData, UserTaskRow} from '@/types/business-api'
import {userStoryboardGenerateScript, userTaskDetailCached} from '@/utils/business-api'
import {buildStoryboardScriptSubmitBody} from '@/utils/storyboard-script-submit-body'
import {stripStoryboardScriptSkeletonPanels} from '@/utils/storyboard-panel-map'
import {
    applyStoryboardScriptFailedOutcome,
    applyStoryboardScriptPartialFailedOutcome,
    applyStoryboardScriptSuccessOutcome,
    isStoryboardScriptTaskBusyMessage,
    parseStoryboardScriptTaskId as parseTaskId,
    pickOngoingStoryboardScriptTask,
    refreshStoryboardScriptPanelsFromApi as refreshPanelsFromApi,
    resolveScenePlotCountHint,
    seedStoryboardScriptProgressFromDetailRecord as seedProgressFromDetailRecord,
    storyboardScriptBizErr as bizErr,
    trackStoryboardScriptTaskUntilDone
} from '@/utils/storyboard-script-batch-track'
import {resumeUserTask} from '@/utils/task-partial-failed'
import {fetchFlowUserTaskList, filterUserTaskRowsForEpisode} from '@/utils/user-task-list-flow-once'
import {restoreOngoingGenerationIfNeeded as restoreStoryboardScriptGeneration} from './storyboard-script-generation-restore'
import {createStoryboardScriptTaskControls} from './storyboard-script-task-controls'

let sharedStoryboardScriptBatchGen: ReturnType<typeof createStoryboardScriptBatchGenerate> | null = null

function createStoryboardScriptBatchGenerate() {
    const getStore = () => useCreationStore.getState()

    const activeTaskId = {value: null as number | null}
    const taskProgressMessage = {value: ''}
    let streamCloser: (() => void) | null = null
    let stopRequested = false
    let resumeFollowGeneration = 0
    let restoreSessionInFlight: Promise<void> | null = null
    let restoreScopeKey = ''
    let followInFlight: Promise<{
        ok: boolean
        panels: StoryboardPanel[]
        message?: string
    }> | null = null
    let followOwner: {taskId: number; scopeKey: string; generation: number} | null = null

    function closeStream() {
        const close = streamCloser
        streamCloser = null
        if (close) {
            try {
                close()
            } catch {}
        }
    }

    function syncActiveTaskIdToStore(taskId: number | null) {
        activeTaskId.value = taskId
        getStore().setStoryboardScriptActiveTaskId(taskId)
    }

    function applySseProgress(p: {
        progress?: number
        stepIndex?: number
        stepTotal?: number
        message?: string
        stepTitle?: string
    }) {
        getStore().applyStoryboardScriptSseProgress(p)
    }

    function isFollowingTask(taskId: number) {
        return (
            !!followInFlight &&
            followOwner?.taskId === taskId &&
            followOwner.scopeKey === captureCreationLiveGenScope().scopeKey &&
            followOwner.generation === resumeFollowGeneration
        )
    }

    async function followExistingTask(
        taskId: number,
        currentPanels: StoryboardPanel[],
        options?: {progressTotalHint?: number; startDetail?: UserTaskDetailData | null}
    ): Promise<{
        ok: boolean
        panels: StoryboardPanel[]
        message?: string
    }> {
        if (followInFlight && isFollowingTask(taskId)) return followInFlight

        closeStream()
        const routeCtx = captureCreationLiveGenScope()
        const owner = {taskId, scopeKey: routeCtx.scopeKey, generation: resumeFollowGeneration}
        followOwner = owner
        const isCurrent = () =>
            followOwner === owner &&
            owner.generation === resumeFollowGeneration &&
            matchesCreationLiveGenScope(routeCtx)

        const run = async (): Promise<{
            ok: boolean
            panels: StoryboardPanel[]
            message?: string
        }> => {
            stopRequested = false
            syncActiveTaskIdToStore(taskId)
            getStore().setStoryboardGenerating(true)
            getStore().setStoryboardError(null)

            const progressTotal = Math.max(
                options?.progressTotalHint ?? 0,
                getStore().storyboardGenerationProgress.total || 0,
                resolveScenePlotCountHint(),
                1
            )
            if (!getStore().storyboardGenerationProgress.total) {
                getStore().setStoryboardProgress(0, progressTotal)
            }
            const startDetail =
                options?.startDetail ?? (await userTaskDetailCached(taskId, {force: true}).catch(() => null))
            if (isCurrent() && !stopRequested) seedProgressFromDetailRecord(startDetail)
            const workingPanels = stripStoryboardScriptSkeletonPanels(currentPanels)

            const outcome = await trackStoryboardScriptTaskUntilDone(
                taskId,
                applySseProgress,
                {
                    isCurrent,
                    isStopRequested: () => stopRequested,
                    registerStop: (stop) => {
                        streamCloser = stop
                        return () => {
                            if (streamCloser === stop) streamCloser = null
                        }
                    }
                },
                startDetail
            )
            if (!isCurrent()) {
                return {
                    ok: false,
                    panels: workingPanels,
                    message: translateGlobal(
                        'components.supporting.hooks.use.storyboard.script.batch.generate.bfdaaaa7'
                    )
                }
            }
            if (typeof window !== 'undefined') {
                window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
            }

            if (outcome.ongoing) {
                getStore().setStoryboardGenerating(true)
                getStore().setStoryboardError(null)
                syncActiveTaskIdToStore(taskId)
                return {
                    ok: false,
                    panels: workingPanels,
                    message: outcome.message
                }
            }

            let panels = workingPanels
            try {
                panels = await refreshPanelsFromApi(isCurrent)
            } catch (e: unknown) {
                if (isCurrent() && outcome.ok) {
                    const text = translateGlobal(
                        'components.supporting.hooks.use.storyboard.script.batch.generate.6744f4c1',
                        {p0: bizErr(e) ?? ''}
                    )
                    syncActiveTaskIdToStore(null)
                    applyStoryboardScriptFailedOutcome(text, workingPanels)
                    return {ok: false, panels: workingPanels, message: text}
                }
            }
            if (!isCurrent()) {
                return {
                    ok: false,
                    panels: workingPanels,
                    message: translateGlobal(
                        'components.supporting.hooks.use.storyboard.script.batch.generate.bfdaaaa7'
                    )
                }
            }
            if (!outcome.partial) syncActiveTaskIdToStore(null)

            if (outcome.ok) {
                const total = Math.max(getStore().storyboardGenerationProgress.total || progressTotal, progressTotal)
                getStore().setStoryboardProgress(total, total)
                applyStoryboardScriptSuccessOutcome()
                return {ok: true, panels}
            }

            if (outcome.partial && taskId) {
                applyStoryboardScriptPartialFailedOutcome(
                    taskId,
                    outcome.message ||
                        translateGlobal('components.supporting.hooks.use.storyboard.script.batch.generate.622836f1'),
                    outcome.partialData ?? null,
                    panels
                )
                return {
                    ok: false,
                    panels,
                    message: outcome.message
                }
            }

            applyStoryboardScriptFailedOutcome(
                outcome.message ||
                    translateGlobal('components.supporting.hooks.use.storyboard.script.batch.generate.4ca22df3'),
                panels
            )
            return {
                ok: false,
                panels,
                message: outcome.message
            }
        }

        const pending = run()
        followInFlight = pending
        try {
            return await pending
        } finally {
            if (followInFlight === pending) {
                followInFlight = null
                followOwner = null
            }
        }
    }

    function isTaskFollowPaused(taskId: number): boolean {
        return getStore().taskIdsWithLocalFollowPaused.includes(taskId)
    }

    function restoreOngoingGenerationIfNeeded(
        currentPanels: StoryboardPanel[],
        onPanelsUpdate: (panels: StoryboardPanel[]) => void,
        onShowGeneratingSkeleton: () => void
    ): Promise<void> {
        if (isFollowingTask(Number(getStore().storyboardScriptActiveTaskId))) return Promise.resolve()
        const {scopeKey} = captureCreationLiveGenScope()
        return restoreStoryboardScriptGeneration(
            {
                getStore,
                getRestoreSessionInFlight: () => (restoreScopeKey === scopeKey ? restoreSessionInFlight : null),
                setRestoreSessionInFlight: (pending) => {
                    restoreScopeKey = pending ? scopeKey : ''
                    restoreSessionInFlight = pending
                },
                nextResumeFollowGeneration: () => ++resumeFollowGeneration,
                getResumeFollowGeneration: () => resumeFollowGeneration,
                hasCurrentFollow: () => isFollowingTask(Number(getStore().storyboardScriptActiveTaskId)),
                activeTaskId,
                isTaskFollowPaused,
                followExistingTask,
                syncActiveTaskIdToStore,
                getStopRequested: () => stopRequested
            },
            currentPanels,
            onPanelsUpdate,
            onShowGeneratingSkeleton
        )
    }

    async function runBatchGenerate(
        currentPanels: StoryboardPanel[],
        options?: {manualAgentModelPick?: boolean; sceneIds?: number[]; overwrite?: boolean}
    ): Promise<{
        ok: boolean
        panels: StoryboardPanel[]
        message?: string
    }> {
        stopRequested = false
        taskProgressMessage.value = ''
        const scope = captureCreationLiveGenScope()
        const switched = {
            ok: false,
            panels: currentPanels,
            message: translateGlobal('components.supporting.hooks.use.storyboard.script.batch.generate.889af8ca')
        }
        const submitBody = await buildStoryboardScriptSubmitBody({
            store: getStore(),
            route: getRouteLikeSnapshot(),
            currentPanels,
            sceneIds: options?.sceneIds,
            manualAgentModelPick: options?.manualAgentModelPick,
            overwrite: options?.overwrite
        })
        if (!matchesCreationLiveGenScope(scope)) return switched
        if (!submitBody) {
            return {
                ok: false,
                panels: currentPanels,
                message: translateGlobal('components.supporting.hooks.use.storyboard.script.batch.generate.7465eb32')
            }
        }
        const ctx = {projectId: submitBody.projectId, episodeId: submitBody.episodeId}
        const selectiveSceneIds = submitBody.sceneIds ?? []
        const isSelective = selectiveSceneIds.length > 0

        let submitted: Awaited<ReturnType<typeof userStoryboardGenerateScript>>
        try {
            submitted = await userStoryboardGenerateScript(submitBody)
        } catch (e: unknown) {
            if (!matchesCreationLiveGenScope(scope)) return switched
            const msg = bizErr(e)
            if (isStoryboardScriptTaskBusyMessage(msg)) {
                let tasks: UserTaskRow[] = []
                try {
                    tasks = filterUserTaskRowsForEpisode(
                        await fetchFlowUserTaskList(ctx.projectId, {intent: 'read'}),
                        ctx.episodeId
                    )
                } catch {
                    tasks = []
                }
                if (!matchesCreationLiveGenScope(scope)) return switched
                const ongoingTask = pickOngoingStoryboardScriptTask(tasks, getStore().storyboardScriptActiveTaskId)
                const ongoingId = parseTaskId(ongoingTask?.id)
                if (ongoingId) {
                    syncActiveTaskIdToStore(ongoingId)
                    getStore().setStoryboardGenerating(true)
                    getStore().setStoryboardError(null)
                    const progressTotalHint =
                        Number((ongoingTask as {totalBatches?: number})?.totalBatches) > 0
                            ? Number((ongoingTask as {totalBatches?: number}).totalBatches)
                            : isSelective
                              ? selectiveSceneIds.length
                              : resolveScenePlotCountHint()
                    return followExistingTask(ongoingId, currentPanels, {progressTotalHint})
                }
            }
            return {ok: false, panels: currentPanels, message: msg}
        }

        if (!matchesCreationLiveGenScope(scope)) return switched
        const taskId = parseTaskId(submitted.taskId)
        if (!taskId) {
            return {
                ok: false,
                panels: currentPanels,
                message: translateGlobal('components.supporting.hooks.use.storyboard.script.batch.generate.d8affc76')
            }
        }

        syncActiveTaskIdToStore(taskId)
        if (typeof window !== 'undefined') {
            window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
        }

        const warningText = String(submitted.warning || '').trim()
        if (warningText) {
            message.warning(warningText)
        }

        const progressTotal =
            Number(submitted.totalBatches) > 0
                ? Number(submitted.totalBatches)
                : isSelective
                  ? selectiveSceneIds.length
                  : resolveScenePlotCountHint()

        getStore().setStoryboardProgress(0, Math.max(progressTotal, 1))

        const result = await followExistingTask(taskId, currentPanels, {progressTotalHint: progressTotal})
        return result
    }

    async function resumePartialFailedGenerate(
        taskId: number,
        currentPanels: StoryboardPanel[]
    ): Promise<{ok: boolean; panels: StoryboardPanel[]; message?: string}> {
        const id = parseTaskId(taskId)
        if (!id) {
            return {
                ok: false,
                panels: currentPanels,
                message: translateGlobal('components.supporting.hooks.use.storyboard.script.batch.generate.1865e4e0')
            }
        }
        stopRequested = false
        taskProgressMessage.value = ''
        const scope = captureCreationLiveGenScope()
        let resumeTotalBatches = 0
        try {
            const resumed = await resumeUserTask(id, 'storyboard_script_batch')
            resumeTotalBatches = Number(resumed.totalBatches)
        } catch (e: unknown) {
            return {ok: false, panels: currentPanels, message: bizErr(e)}
        }
        if (!matchesCreationLiveGenScope(scope)) {
            return {
                ok: false,
                panels: currentPanels,
                message: translateGlobal('components.supporting.hooks.use.storyboard.script.batch.generate.b06df085')
            }
        }
        if (typeof window !== 'undefined') {
            window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
        }
        syncActiveTaskIdToStore(id)
        getStore().setStoryboardGenerating(true)
        getStore().setStoryboardError(null)
        getStore().setStoryboardScriptPartialFailedData(null)
        if (Number.isFinite(resumeTotalBatches) && resumeTotalBatches > 0) {
            getStore().setStoryboardProgress(0, resumeTotalBatches)
        }
        return followExistingTask(id, currentPanels, {
            progressTotalHint: resumeTotalBatches > 0 ? resumeTotalBatches : undefined
        })
    }

    async function resumeTrackFromGlobal(
        taskId: number,
        currentPanels: StoryboardPanel[]
    ): Promise<{ok: boolean; panels: StoryboardPanel[]; message?: string}> {
        const id = parseTaskId(taskId)
        if (!id) {
            return {
                ok: false,
                panels: currentPanels,
                message: translateGlobal('components.supporting.hooks.use.storyboard.script.batch.generate.1865e4e0')
            }
        }
        getStore().removePausedTaskFollow(id)
        getStore().setStoryboardGenerating(true)
        getStore().setStoryboardError(null)
        return followExistingTask(id, currentPanels)
    }

    const {requestStop, onGlobalStopTask, onGlobalTrackTask, cancelResumeFollow} = createStoryboardScriptTaskControls({
        activeTaskId,
        getStore,
        getFollowInFlight: () => followInFlight,
        setStopRequested: (value) => {
            stopRequested = value
        },
        closeStream,
        refreshPanelsFromApi,
        syncActiveTaskIdToStore,
        resumeTrackFromGlobal,
        nextResumeFollowGeneration: () => {
            restoreSessionInFlight = null
            return ++resumeFollowGeneration
        }
    })

    return {
        activeTaskId,
        isFollowingTask,
        taskProgressMessage,
        runBatchGenerate,
        requestStop,
        refreshPanelsFromApi,
        restoreOngoingGenerationIfNeeded,
        resumePartialFailedGenerate,
        resumeTrackFromGlobal,
        onGlobalStopTask,
        onGlobalTrackTask,
        cancelResumeFollow
    }
}

export function useStoryboardScriptBatchGenerate() {
    if (!sharedStoryboardScriptBatchGen) {
        sharedStoryboardScriptBatchGen = createStoryboardScriptBatchGenerate()
    }
    return sharedStoryboardScriptBatchGen
}
