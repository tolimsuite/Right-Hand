'use client'

import {useTranslation} from '@/locales'
import {useCallback} from 'react'
import {message} from 'antd'
import {useStudioFlowRuntime} from '@/components/studio/flow/studio-flow-runtime-provider'
import {createTask as createStudioTask, useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {openRechargeModalFromInsufficientBalance} from '@/utils/api'
import {runRequestSingleFlight as runStudioRequestSingleFlight} from '@/utils/studio/request-single-flight'
import {sseTaskProgressPatch as studioSseTaskProgressPatch} from '@/utils/studio/sse-task-progress'
import type {TaskSseProgressInput} from '@/utils/task-sse-progress-text'

type FlowTaskCallbacks = {
    onSubmitted: (info: {taskId: number; recordId?: number | null}) => void
    onProgress: (info: TaskSseProgressInput & {percent?: number}) => void
}

type FlowTaskExecuteResult = {
    ok: boolean
    errorMessage?: string
    deferred?: boolean
    imageUrl?: string | null
    videoUrl?: string | null
    recordId?: number | null
    items?: Array<{imageUrl?: string; recordId?: number; imageId?: number}>
}

export function useStudioFlowNodeTask(nodeId: string, nodeTitle: string) {
    const translate = useTranslation()
    const runtime = useStudioFlowRuntime()

    const runOnNode = useCallback(
        async (input: {
            label: string
            mediaKind?: 'image' | 'video'
            mediaUrl?: string | null
            execute: (callbacks: FlowTaskCallbacks) => Promise<FlowTaskExecuteResult>
        }) => {
            const scopeKey = useStudioUiStore.getState().scopeKey
            return runStudioRequestSingleFlight(`${scopeKey}:${nodeId}:generate`, async () => {
                let studioTaskId = ''
                useStudioUiStore.getState().updateNodeData(nodeId, {
                    status: 'generating',
                    errorMessage: undefined
                })

                let result: FlowTaskExecuteResult
                try {
                    result = await input.execute({
                        onSubmitted: ({taskId}) => {
                            studioTaskId = `studio-flow-${taskId}`
                            const task = createStudioTask(`${nodeTitle} · ${input.label}`, {
                                nodeId,
                                remoteTaskId: taskId,
                                stage: translate('components.supporting.hooks.studio.use.flow.node.task.a1888caf'),
                                progress: 0,
                                status: 'running'
                            })
                            useStudioUiStore.getState().upsertTask({...task, id: studioTaskId})
                        },
                        onProgress: (progress) => {
                            if (!studioTaskId) return
                            useStudioUiStore.getState().patchTask(studioTaskId, studioSseTaskProgressPatch(progress))
                        }
                    })
                } catch (error: unknown) {
                    const store = useStudioUiStore.getState()
                    if (store.scopeKey !== scopeKey || !store.nodes.some((item) => item.id === nodeId)) return false
                    const errorMessage = safeFlowTaskError(
                        error,
                        translate('components.supporting.hooks.studio.use.flow.node.task.3c826057', {
                            p0: input.label ?? ''
                        })
                    )
                    clearNodeSurfaceError(store, nodeId)
                    if (studioTaskId) {
                        store.patchTask(studioTaskId, {
                            status: 'failed',
                            stage: translate('components.supporting.hooks.studio.use.flow.node.task.83accba1'),
                            errorMessage
                        })
                    }
                    message.error(errorMessage)
                    openRechargeModalFromInsufficientBalance(errorMessage)
                    return false
                }

                const store = useStudioUiStore.getState()
                if (store.scopeKey !== scopeKey || !store.nodes.some((item) => item.id === nodeId)) return false

                if (!result.ok) {
                    if (result.deferred) {
                        store.updateNodeData(nodeId, {
                            status: 'generating',
                            resultSummary: translate('components.supporting.hooks.studio.use.flow.node.task.b2ec53b7')
                        })
                        if (studioTaskId)
                            store.patchTask(studioTaskId, {
                                status: 'waiting',
                                stage: translate('components.supporting.hooks.studio.use.flow.node.task.56884456')
                            })
                        return false
                    }
                    const errorMessage =
                        result.errorMessage ||
                        translate('components.supporting.hooks.studio.use.flow.node.task.e4124a8e', {
                            p0: input.label ?? ''
                        })
                    clearNodeSurfaceError(store, nodeId)
                    if (studioTaskId)
                        store.patchTask(studioTaskId, {
                            status: 'failed',
                            stage: translate('components.supporting.hooks.studio.use.flow.node.task.dff35996'),
                            errorMessage
                        })
                    message.error(errorMessage)
                    openRechargeModalFromInsufficientBalance(errorMessage)
                    return false
                }

                const item =
                    result.items?.findLast?.((entry) => Boolean(entry.imageUrl)) ??
                    [...(result.items ?? [])].reverse().find((entry) => Boolean(entry.imageUrl))
                const mediaUrl = String(result.imageUrl || result.videoUrl || item?.imageUrl || '').trim()
                const recordId = result.recordId ?? item?.recordId ?? item?.imageId ?? null
                if (mediaUrl) {
                    store.updateNodeData(nodeId, {
                        status: 'success',
                        mediaKind: input.mediaKind ?? (result.videoUrl ? 'video' : 'image'),
                        mediaUrl,
                        resultSummary: translate('components.supporting.hooks.studio.use.flow.node.task.ef2212d9', {
                            p0: input.label ?? ''
                        }),
                        errorMessage: undefined,
                        ...(recordId ? {genRecordId: Number(recordId)} : {})
                    })
                } else {
                    store.updateNodeData(nodeId, {
                        status: 'success',
                        resultSummary: translate('components.supporting.hooks.studio.use.flow.node.task.ef2212d9', {
                            p0: input.label ?? ''
                        }),
                        errorMessage: undefined
                    })
                }
                if (studioTaskId)
                    store.patchTask(studioTaskId, {
                        status: 'succeeded',
                        stage: translate('components.supporting.hooks.studio.use.flow.node.task.5e7b376a'),
                        progress: 100
                    })
                message.success(
                    translate('components.supporting.hooks.studio.use.flow.node.task.ef2212d9', {p0: input.label ?? ''})
                )
                void runtime?.refresh({taskIntent: 'mutate'})
                return true
            })
        },
        [nodeId, nodeTitle, runtime, translate]
    )

    return {runOnNode}
}

function clearNodeSurfaceError(store: ReturnType<typeof useStudioUiStore.getState>, nodeId: string) {
    const node = store.nodes.find((item) => item.id === nodeId)
    const hasMedia = Boolean(node?.data.mediaUrl?.trim())
    store.updateNodeData(nodeId, {
        status: hasMedia ? 'success' : 'empty',
        errorMessage: undefined
    })
}

function safeFlowTaskError(error: unknown, fallback: string): string {
    const raw = error instanceof Error ? error.message : ''
    const normalized = raw.replace(/\s+/g, ' ').trim()
    if (!normalized) return fallback
    if (/https?:\/\/|authorization|bearer|api[-_ ]?key|access[-_ ]?key|secret|token|signature/i.test(normalized)) {
        return fallback
    }
    return normalized.slice(0, 160)
}
