'use client'

import {translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import {request} from '@/utils/api'
import {unwrap} from '@/utils/business/shared'
import type {ApiEnvelope} from '@/types/business-api'
import type {AudioEdit as StudioAudioEdit, AudioOperationRequest as StudioAudioOperationRequest} from '@/types/audio'
import {useCreationStore} from '@/stores/canvas/creation'
import {createTask as createStudioTask, useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {AUDIO_OPERATION_LABELS, audioDerivedTitle, audioEditProblem, parseAudioOutputs} from '@/utils/studio/audio-edit'
import {runRequestSingleFlight as runStudioRequestSingleFlight} from '@/utils/studio/request-single-flight'
import {createId as studioId} from '@/utils/studio/graph'
import {sseTaskProgressPatch as studioSseTaskProgressPatch} from '@/utils/studio/sse-task-progress'
import {
    fetchUserTaskDetailOnce,
    isOngoingUserTaskStatus,
    normalizeTaskStatus,
    TASK_SSE_TIMEOUT_MS,
    waitUserTaskSseTerminal
} from '@/hooks/use-task-sse-follow'
import {
    remoteMediaUrlProblem as studioRemoteMediaUrlProblem,
    requireSafeMediaUrl as requireSafeStudioMediaUrl
} from '@/utils/media-url-policy'
import {
    createOperationInputHash as createStudioOperationInputHash,
    isOperationInputCurrent as isStudioOperationInputCurrent,
    settleOperationRun as settleStudioOperationRun
} from '@/utils/studio/operation-run'

export function buildStudioAudioRequest(edit: StudioAudioEdit, targetNodeId: string): StudioAudioOperationRequest {
    const creation = useCreationStore.getState()
    const projectId = Number(creation.currentProjectId),
        episodeId = Number(creation.currentEpisodeId)
    return {
        nodeId: edit.sourceNodeId,
        targetNodeId,
        operation: edit.operation,
        sourceAudioUrl: edit.sourceAudioUrl,
        ...(edit.sourceRecordId ? {sourceRecordId: edit.sourceRecordId} : {}),
        ...(projectId > 0 ? {projectId} : {}),
        ...(creation.currentEpisodeId != null && Number.isFinite(episodeId) && episodeId >= 0 ? {episodeId} : {}),
        parameters:
            edit.operation === 'TRIM'
                ? {
                      clipRange: {
                          startSeconds: edit.startSeconds,
                          endSeconds: edit.endSeconds
                      }
                  }
                : edit.operation === 'SPEED'
                  ? {
                        speed: edit.speed,
                        preservePitch: true
                    }
                  : {instruction: edit.instruction.trim()}
    }
}

export async function runStudioAudioOperation(edit: StudioAudioEdit, targetNodeId: string): Promise<boolean> {
    const problem = audioEditProblem(edit)
    if (problem) {
        message.warning(problem)
        return false
    }
    const mediaProblem = studioRemoteMediaUrlProblem(edit.sourceAudioUrl)
    if (mediaProblem) {
        message.warning(mediaProblem)
        return false
    }
    const scope = useStudioUiStore.getState().scopeKey
    return runStudioRequestSingleFlight(`audio:${scope}:${targetNodeId}`, async () => {
        const target = useStudioUiStore.getState().nodes.find((node) => node.id === targetNodeId)
        if (!target || target.data.audioRunId) return false
        const runId = studioId('audio-run'),
            label = AUDIO_OPERATION_LABELS[edit.operation]
        const inputNodeIds = [edit.sourceNodeId, targetNodeId]
        const live = () => {
            const state = useStudioUiStore.getState()
            return (
                state.scopeKey === scope &&
                state.nodes.some(
                    (node) =>
                        node.id === targetNodeId && node.data.audioRunId === runId && node.data.operationRunId === runId
                ) &&
                isStudioOperationInputCurrent(scope, inputSnapshotHash, inputNodeIds)
            )
        }
        let studioTaskId = ''
        useStudioUiStore.getState().updateNodeData(
            targetNodeId,
            {
                status: 'generating',
                audioRunId: runId,
                operationRunId: runId,
                errorMessage: undefined,
                resultSummary: translateGlobal('components.supporting.hooks.studio.use.audio.operation.5dcc4131', {
                    p0: label ?? ''
                })
            },
            false
        )
        const inputSnapshotHash = createStudioOperationInputHash(scope, inputNodeIds)
        try {
            const submitted = unwrap(
                await request.post<
                    ApiEnvelope<{
                        taskId?: number
                        audioUrl?: string
                        outputs?: unknown[]
                    }>
                >('/api/user/studio/audio/operation', buildStudioAudioRequest(edit, targetNodeId))
            )
            if (!live()) return false
            let outputs = parseAudioOutputs(submitted)
            if (!outputs.length) {
                const taskId = Number(submitted.taskId)
                if (!Number.isFinite(taskId) || taskId <= 0) throw new Error('missing task')
                studioTaskId = `studio-audio-${taskId}`
                useStudioUiStore.getState().upsertTask({
                    ...createStudioTask(`${edit.sourceTitle} · ${label}`, {
                        nodeId: targetNodeId,
                        targetNodeIds: [targetNodeId],
                        runId,
                        remoteTaskId: taskId,
                        stage: translateGlobal('components.supporting.hooks.studio.use.audio.operation.a1888caf'),
                        status: 'running',
                        progress: 0,
                        resultKind: 'audio',
                        inputSnapshotHash,
                        inputNodeIds
                    }),
                    id: studioTaskId
                })
                const terminal = await waitUserTaskSseTerminal({
                    taskId,
                    timeoutMs: TASK_SSE_TIMEOUT_MS,
                    onProgress: (progress) => {
                        if (live())
                            useStudioUiStore.getState().patchTask(studioTaskId, studioSseTaskProgressPatch(progress))
                    }
                })
                if (!live()) return false
                if (terminal.kind === 'sse' && terminal.event.type === 'complete')
                    outputs = parseAudioOutputs(terminal.event.data)
                if (!outputs.length) {
                    const detail = await fetchUserTaskDetailOnce(taskId)
                    if (!live()) return false
                    const status = normalizeTaskStatus(detail?.status)
                    if (isOngoingUserTaskStatus(status) || (terminal.kind === 'superseded' && !detail)) {
                        useStudioUiStore.getState().patchTask(studioTaskId, {
                            status: 'waiting',
                            stage: translateGlobal('components.supporting.hooks.studio.use.audio.operation.40093750')
                        })
                        return true
                    }
                    if (status !== 'SUCCEEDED' && status !== 'SUCCESS') throw new Error('task failed')
                    outputs = parseAudioOutputs(detail?.resultData)
                }
            }
            if (!outputs.length || (edit.operation !== 'CUSTOM_SPLIT' && outputs.length !== 1))
                throw new Error('invalid outputs')
            outputs = outputs.map((output) => ({...output, audioUrl: requireSafeStudioMediaUrl(output.audioUrl)}))
            if (!live()) return false
            const state = useStudioUiStore.getState(),
                title = audioDerivedTitle(edit)
            const patches = outputs.map((output, index) => ({
                title: outputs.length > 1 ? `${title}-${index + 1}` : title,
                status: 'success' as const,
                mediaKind: 'audio' as const,
                mediaUrl: output.audioUrl,
                recordId: output.recordId,
                audioDurationSeconds: output.durationSeconds,
                audioRunId: undefined,
                operationRunId: undefined,
                errorMessage: undefined,
                composerHidden: true,
                resultSummary: translateGlobal('components.supporting.hooks.studio.use.audio.operation.ef2212d9', {
                    p0: label ?? ''
                })
            }))
            state.updateNodeData(targetNodeId, patches[0], false)
            const extraIds =
                patches.length > 1
                    ? useStudioUiStore.getState().deriveAudioNodes(targetNodeId, patches.slice(1), false)
                    : []
            if (studioTaskId)
                useStudioUiStore.getState().patchTask(studioTaskId, {
                    status: 'succeeded',
                    progress: 100,
                    stage: translateGlobal('components.supporting.hooks.studio.use.audio.operation.5e7b376a'),
                    completedNodeIds: [targetNodeId, ...extraIds]
                })
            message.success(
                translateGlobal('components.supporting.hooks.studio.use.audio.operation.ef2212d9', {p0: label ?? ''})
            )
            return true
        } catch {
            if (!live()) return false
            const errorMessage = translateGlobal('components.supporting.hooks.studio.use.audio.operation.06bbbb08', {
                p0: label ?? ''
            })
            const state = useStudioUiStore.getState()
            state.updateNodeData(
                targetNodeId,
                {
                    status: 'failed',
                    audioRunId: undefined,
                    operationRunId: undefined,
                    errorMessage,
                    resultSummary: errorMessage
                },
                false
            )
            if (studioTaskId)
                state.patchTask(studioTaskId, {
                    status: 'failed',
                    stage: translateGlobal('components.supporting.hooks.studio.use.audio.operation.cdf58186'),
                    errorMessage
                })
            message.error(errorMessage)
            return false
        } finally {
            const task = studioTaskId
                ? useStudioUiStore.getState().tasks.find((item) => item.id === studioTaskId)
                : null
            if (task?.status === 'running' && useStudioUiStore.getState().scopeKey === scope && !live()) {
                useStudioUiStore.getState().patchTask(studioTaskId, {
                    status: 'succeeded',
                    stage: translateGlobal('components.supporting.hooks.studio.use.audio.operation.2d0e5514'),
                    progress: 100
                })
            }
            if (!task || task.status !== 'waiting') settleStudioOperationRun(scope, runId, [targetNodeId])
        }
    })
}
