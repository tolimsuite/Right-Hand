'use client'

import {translate as translateGlobal} from '@/locales'
import {useCallback, useState} from 'react'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {runCanvasVideoTool} from './run-canvas-video-tool'
import {message} from 'antd'
import {useCreationStore} from '@/stores/canvas/creation'
import {createTask, useUiStore} from '@/stores/canvas/ui'
import type {
    CanvasNode,
    LayerSplitRect,
    VideoClipRange,
    VideoDepthResolution,
    VideoInterpolationMode,
    VideoResolution,
    VideoSlowMotionFactor,
    VideoSubtitleRegion
} from '@/types'
import type {VideoOperation, VideoOperationRequest} from '@/types/business-api'
import {openRechargeModalFromInsufficientBalance} from '@/utils/api'
import {userVideoOperation} from '@/utils/business-api'
import {runRequestSingleFlight} from '@/utils/studio/request-single-flight'
import {sseTaskProgressPatch} from '@/utils/studio/sse-task-progress'
import {videoSubtitleRequestRegions} from '@/utils/studio/video-subtitle-selection'
import type {VideoGenerationRequestSettings} from '@/utils/video-generation-request'
import {remoteMediaUrlProblem, requireSafeMediaUrl} from '@/utils/media-url-policy'
import {
    beginOperationRun,
    createOperationInputHash,
    isOperationInputCurrent,
    isOperationRunCurrent,
    settleOperationRun
} from '@/utils/studio/operation-run'
import {
    fetchUserTaskDetailOnce,
    isOngoingUserTaskStatus,
    normalizeTaskStatus,
    TASK_SSE_TIMEOUT_MS,
    waitUserTaskSseTerminal
} from '@/hooks/use-task-sse-follow'

export interface RunVideoOperationInput {
    source: CanvasNode
    targetNodeId: string
    operation: VideoOperation
    label: string
    modelCode?: string
    generationSettings?: VideoGenerationRequestSettings
    resolution?: VideoResolution | VideoDepthResolution
    interpolationMode?: VideoInterpolationMode
    frameRate?: number
    slowMotionFactor?: VideoSlowMotionFactor
    regions?: VideoSubtitleRegion[]
    clipRange?: VideoClipRange
    cropRect?: LayerSplitRect
    prompt?: string
    onProgress?: (percent: number) => void
    subjectEdits?: import('@/types/video-subject').VideoSubjectMark[]
}

function parseUnknownData(raw: unknown): unknown {
    if (typeof raw !== 'string') return raw
    const value = raw.trim()
    if (!value) return null
    try {
        return JSON.parse(value)
    } catch {
        return value
    }
}

export function pickVideoResult(raw: unknown): {videoUrl: string; recordId?: number} {
    const parsed = parseUnknownData(raw)
    if (typeof parsed === 'string') {
        return /^(?:https?:|blob:|data:video\/|\/)/i.test(parsed) ? {videoUrl: parsed} : {videoUrl: ''}
    }
    if (!parsed || typeof parsed !== 'object') return {videoUrl: ''}
    const value = parsed as Record<string, unknown>
    const direct = ['videoUrl', 'fileUrl', 'outputUrl', 'resultUrl', 'url']
        .map((key) => String(value[key] || '').trim())
        .find(Boolean)
    const recordId = Number(value.recordId ?? value.videoRecordId ?? value.id)
    if (direct) {
        return {
            videoUrl: direct,
            ...(Number.isFinite(recordId) && recordId > 0 ? {recordId} : {})
        }
    }
    const nestedKeys = ['data', 'result', 'output'] as const
    for (const key of nestedKeys) {
        const nested = pickVideoResult(value[key])
        if (nested.videoUrl) return nested
    }
    if (Array.isArray(value.items)) {
        for (let index = value.items.length - 1; index >= 0; index -= 1) {
            const nested = pickVideoResult(value.items[index])
            if (nested.videoUrl) return nested
        }
    }
    return {videoUrl: ''}
}

export function buildVideoOperationRequest(input: RunVideoOperationInput): VideoOperationRequest {
    const creation = useCreationStore.getState()
    const projectId = Number(creation.currentProjectId)
    const episodeId = Number(creation.currentEpisodeId)
    const storyboardId = Number(input.source.data.storyboardId)
    const sourceRecordId = Number(input.source.data.recordId ?? input.source.data.genRecordId)
    return {
        nodeId: input.source.id,
        targetNodeId: input.targetNodeId,
        sourceVideoUrl: String(input.source.data.mediaUrl || '').trim(),
        operation: input.operation,
        ...(input.modelCode ? {modelCode: input.modelCode} : {}),
        ...(Number.isFinite(projectId) && projectId > 0 ? {projectId} : {}),
        ...(Number.isFinite(episodeId) && episodeId >= 0 ? {episodeId} : {}),
        ...(Number.isFinite(storyboardId) && storyboardId > 0 ? {storyboardId} : {}),
        ...(Number.isFinite(sourceRecordId) && sourceRecordId > 0 ? {sourceRecordId} : {}),
        parameters: {
            ...(input.subjectEdits ? {subjectEdits: input.subjectEdits} : {}),
            ...(input.resolution ? {resolution: input.resolution} : {}),
            ...(input.interpolationMode ? {interpolationMode: input.interpolationMode} : {}),
            ...(input.frameRate ? {frameRate: input.frameRate} : {}),
            ...(input.slowMotionFactor ? {slowMotionFactor: input.slowMotionFactor} : {}),
            ...(input.regions?.length ? {regions: videoSubtitleRequestRegions(input.regions)} : {}),
            ...(input.clipRange
                ? {
                      clipRange: {
                          startSeconds: input.clipRange.startSeconds,
                          endSeconds: input.clipRange.endSeconds
                      }
                  }
                : {}),
            ...(input.prompt?.trim() ? {prompt: input.prompt.trim()} : {}),
            ...(input.cropRect
                ? {
                      cropRect: {
                          x: input.cropRect.x,
                          y: input.cropRect.y,
                          width: input.cropRect.w,
                          height: input.cropRect.h
                      }
                  }
                : {})
        }
    }
}

function safeError(error: unknown, fallback: string): string {
    const detail = error as {msg?: string; message?: string}
    const raw = String(detail?.msg || detail?.message || '')
        .replace(/\s+/g, ' ')
        .trim()
    if (!raw || /authorization|bearer|api[-_ ]?key|secret|token|signature/i.test(raw)) return fallback
    return raw.slice(0, 160)
}

export async function runVideoOperation(input: RunVideoOperationInput): Promise<boolean> {
    const sourceUrl = String(input.source.data.mediaUrl || '').trim()
    if (!sourceUrl) {
        message.warning(translateGlobal('components.supporting.hooks.studio.use.video.operation.bf5fd8f3'))
        return false
    }
    const mediaProblem = remoteMediaUrlProblem(sourceUrl)
    if (mediaProblem) {
        message.warning(mediaProblem)
        return false
    }
    const initialStore = useUiStore.getState()
    const scopeKey = initialStore.scopeKey
    const singleFlightKey = `${scopeKey}:${input.source.id}:${input.targetNodeId}:${input.operation}`
    return runRequestSingleFlight(singleFlightKey, async () => {
        const operationRunId = beginOperationRun(scopeKey, [input.targetNodeId])
        if (!operationRunId) return false
        const inputNodeIds = [input.source.id, input.targetNodeId]
        const inputSnapshotHash = createOperationInputHash(scopeKey, inputNodeIds)
        const live = () =>
            isOperationRunCurrent(scopeKey, operationRunId, [input.targetNodeId]) &&
            isOperationInputCurrent(scopeKey, inputSnapshotHash, inputNodeIds)
        let localTaskId = ''
        try {
            initialStore.updateNodeData(input.targetNodeId, {
                status: 'generating',
                errorMessage: undefined,
                resultSummary: translateGlobal('components.supporting.hooks.studio.use.video.operation.5dcc4131', {
                    p0: input.label ?? ''
                })
            })
            const submitted = await userVideoOperation(buildVideoOperationRequest(input))
            if (!live()) return false
            let result = pickVideoResult(submitted)
            const taskId = Number(submitted.taskId)

            if (!result.videoUrl) {
                if (!Number.isFinite(taskId) || taskId <= 0)
                    throw new Error(translateGlobal('components.supporting.hooks.studio.use.video.operation.84c465b1'))
                localTaskId = `video-${taskId}`
                const task = createTask(`${input.source.data.title} · ${input.label}`, {
                    nodeId: input.targetNodeId,
                    targetNodeIds: [input.targetNodeId],
                    runId: operationRunId,
                    remoteTaskId: taskId,
                    resultKind: 'video',
                    inputSnapshotHash,
                    inputNodeIds,
                    stage: translateGlobal('components.supporting.hooks.studio.use.video.operation.a1888caf'),
                    progress: 0,
                    status: 'running'
                })
                useUiStore.getState().upsertTask({...task, id: localTaskId, remoteTaskId: taskId})
                const terminal = await waitUserTaskSseTerminal({
                    taskId,
                    timeoutMs: TASK_SSE_TIMEOUT_MS,
                    onProgress: (progress) => {
                        const patch = sseTaskProgressPatch(progress)
                        if (!live()) return
                        useUiStore.getState().patchTask(localTaskId, patch)
                        if (patch.progress != null) input.onProgress?.(patch.progress)
                    }
                })
                if (!live()) return false
                if (terminal.kind === 'superseded') {
                    useUiStore.getState().patchTask(localTaskId, {
                        status: 'waiting',
                        stage: translateGlobal('components.supporting.hooks.studio.use.video.operation.56884456')
                    })
                    return true
                }
                if (
                    terminal.kind === 'sse' &&
                    (terminal.event.type === 'complete' || terminal.event.type === 'partial_failed')
                ) {
                    result = pickVideoResult(terminal.event.data)
                }
                const detail = result.videoUrl ? null : await fetchUserTaskDetailOnce(taskId)
                if (!live()) return false
                const status = normalizeTaskStatus(detail?.status)
                if (!result.videoUrl && isOngoingUserTaskStatus(status)) {
                    useUiStore.getState().updateNodeData(input.targetNodeId, {
                        status: 'generating',
                        resultSummary: translateGlobal(
                            'components.supporting.hooks.studio.use.video.operation.b2ec53b7'
                        )
                    })
                    useUiStore.getState().patchTask(localTaskId, {
                        status: 'waiting',
                        stage: translateGlobal('components.supporting.hooks.studio.use.video.operation.56884456')
                    })
                    return true
                }
                if (status === 'FAILED' || status === 'CANCELLED') {
                    throw new Error(
                        String(
                            detail?.errorMessage ||
                                translateGlobal('components.supporting.hooks.studio.use.video.operation.e4124a8e', {
                                    p0: input.label ?? ''
                                })
                        )
                    )
                }
                if (!result.videoUrl) result = pickVideoResult(detail?.resultData)
            }

            if (!result.videoUrl)
                throw new Error(translateGlobal('components.supporting.hooks.studio.use.video.operation.946dc9a1'))
            result.videoUrl = requireSafeMediaUrl(result.videoUrl)
            const store = useUiStore.getState()
            if (!live()) return false
            store.updateNodeData(input.targetNodeId, {
                status: 'success',
                mediaKind: 'video',
                mediaUrl: result.videoUrl,
                operationRunId: undefined,
                errorMessage: undefined,
                resultSummary: translateGlobal('components.supporting.hooks.studio.use.video.operation.ef2212d9', {
                    p0: input.label ?? ''
                }),
                ...(result.recordId ? {recordId: result.recordId} : {})
            })
            if (localTaskId)
                store.patchTask(localTaskId, {
                    status: 'succeeded',
                    stage: translateGlobal('components.supporting.hooks.studio.use.video.operation.5e7b376a'),
                    progress: 100
                })
            message.success(
                translateGlobal('components.supporting.hooks.studio.use.video.operation.ef2212d9', {
                    p0: input.label ?? ''
                })
            )
            return true
        } catch (error: unknown) {
            const store = useUiStore.getState()
            const errorMessage = safeError(
                error,
                translateGlobal('components.supporting.hooks.studio.use.video.operation.3355c396', {
                    p0: input.label ?? ''
                })
            )
            if (live()) {
                store.updateNodeData(input.targetNodeId, {
                    status: 'failed',
                    errorMessage,
                    resultSummary: translateGlobal('components.supporting.hooks.studio.use.video.operation.e4124a8e', {
                        p0: input.label ?? ''
                    })
                })
            }
            if (store.scopeKey !== scopeKey) return false
            if (localTaskId)
                store.patchTask(localTaskId, {
                    status: 'failed',
                    stage: translateGlobal('components.supporting.hooks.studio.use.video.operation.dff35996'),
                    errorMessage
                })
            openRechargeModalFromInsufficientBalance(errorMessage)
            message.error(errorMessage)
            return false
        } finally {
            const task = localTaskId ? useUiStore.getState().tasks.find((item) => item.id === localTaskId) : null
            if (task?.status === 'running' && useUiStore.getState().scopeKey === scopeKey && !live()) {
                useUiStore.getState().patchTask(localTaskId, {
                    status: 'succeeded',
                    stage: translateGlobal('components.supporting.hooks.studio.use.video.operation.2d0e5514'),
                    progress: 100
                })
            }
            if (!task || task.status !== 'waiting') settleOperationRun(scopeKey, operationRunId, [input.targetNodeId])
        }
    })
}

export function useVideoOperation() {
    const canvasRuntime = useCanvasProjectRuntime()
    const [busy, setBusy] = useState(false)
    const run = useCallback(
        async (input: RunVideoOperationInput) => {
            if (busy) return false
            setBusy(true)
            try {
                return canvasRuntime
                    ? await runRequestSingleFlight(
                          `${useUiStore.getState().scopeKey}:${input.targetNodeId}:${input.operation}`,
                          () => runCanvasVideoTool(input, canvasRuntime)
                      )
                    : await runVideoOperation(input)
            } finally {
                setBusy(false)
            }
        },
        [busy, canvasRuntime]
    )
    return {run, busy}
}
