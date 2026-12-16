'use client'

import {useTranslation} from '@/locales'
import {useCallback, useState} from 'react'
import {message} from 'antd'
import {createTask, useUiStore} from '@/stores/canvas/ui'
import {openRechargeModalFromInsufficientBalance} from '@/utils/api'
import {runRequestSingleFlight} from '@/utils/studio/request-single-flight'
import {buildTouchEditGeneratePayload, canSubmitTouchEdit} from '@/utils/studio/touch-edit-session-model'
import {userTouchEditGenerate} from '@/utils/business-api'
import {
    fetchUserTaskDetailOnce,
    isOngoingUserTaskStatus,
    normalizeTaskStatus,
    TASK_SSE_TIMEOUT_MS,
    waitUserTaskSseTerminal
} from '@/hooks/use-task-sse-follow'
import {remoteMediaUrlProblem, requireSafeMediaUrl} from '@/utils/media-url-policy'
import {
    beginOperationRun,
    createOperationInputHash,
    isOperationInputCurrent,
    isOperationRunCurrent,
    settleOperationRun
} from '@/utils/studio/operation-run'

function pickImageUrl(raw: unknown): string {
    if (!raw || typeof raw !== 'object') return ''
    const data = raw as Record<string, unknown>
    const direct = String(data.imageUrl || '').trim()
    if (direct) return direct
    const nested = data.data
    if (nested && typeof nested === 'object') {
        const nestedUrl = String((nested as Record<string, unknown>).imageUrl || '').trim()
        if (nestedUrl) return nestedUrl
    }
    const items = data.items
    if (Array.isArray(items)) {
        for (let i = items.length - 1; i >= 0; i -= 1) {
            const item = items[i]
            if (item && typeof item === 'object') {
                const url = String((item as Record<string, unknown>).imageUrl || '').trim()
                if (url) return url
            }
        }
    }
    return ''
}

export function useTouchEditActions(nodeId: string) {
    const translate = useTranslation()
    const [busy, setBusy] = useState(false)

    const generate = useCallback(async () => {
        const store = useUiStore.getState()
        const session = store.touchEditSession
        const node = store.nodes.find((item) => item.id === nodeId)
        if (!session || session.nodeId !== nodeId || !node) {
            message.warning(translate('components.supporting.hooks.studio.use.touch.edit.actions.3f6cb468'))
            return false
        }
        if (!canSubmitTouchEdit(session.edits)) {
            message.warning(translate('components.supporting.hooks.studio.use.touch.edit.actions.8afb1e5c'))
            return false
        }
        const image = String(node.data.mediaUrl || '').trim()
        if (!image) {
            message.warning(translate('components.supporting.hooks.studio.use.touch.edit.actions.9657b90a'))
            return false
        }
        const mediaProblem = remoteMediaUrlProblem(image)
        if (mediaProblem) {
            message.warning(mediaProblem)
            return false
        }

        const scopeKey = store.scopeKey
        setBusy(true)
        try {
            return await runRequestSingleFlight(`${scopeKey}:${nodeId}:touch-edit`, async () => {
                const operationRunId = beginOperationRun(scopeKey, [nodeId])
                if (!operationRunId) return false
                const inputNodeIds = [nodeId]
                const inputSnapshotHash = createOperationInputHash(scopeKey, inputNodeIds)
                const live = () =>
                    isOperationRunCurrent(scopeKey, operationRunId, [nodeId]) &&
                    isOperationInputCurrent(scopeKey, inputSnapshotHash, inputNodeIds)
                let keepRunForRecovery = false
                useUiStore.getState().updateNodeData(nodeId, {
                    status: 'generating',
                    resultSummary: translate('components.supporting.hooks.studio.use.touch.edit.actions.d295fa22'),
                    errorMessage: undefined
                })

                const body = buildTouchEditGeneratePayload(image, session.edits)
                let localTaskId = ''
                try {
                    const submitted = await userTouchEditGenerate(body)
                    if (!live()) return false
                    const syncUrl = pickImageUrl(submitted)
                    if (syncUrl) {
                        const safeSyncUrl = requireSafeMediaUrl(syncUrl)
                        useUiStore.getState().updateNodeData(nodeId, {
                            status: 'success',
                            mediaUrl: safeSyncUrl,
                            operationRunId: undefined,
                            mediaKind: 'image',
                            resultSummary: translate(
                                'components.supporting.hooks.studio.use.touch.edit.actions.6f8f3fa6'
                            ),
                            errorMessage: undefined
                        })
                        useUiStore.getState().closeTouchEditSession(session)
                        message.success(translate('components.supporting.hooks.studio.use.touch.edit.actions.6f8f3fa6'))
                        return true
                    }

                    const taskId = Number(submitted.taskId ?? submitted.data?.taskId)
                    if (!Number.isFinite(taskId) || taskId <= 0) {
                        throw new Error(translate('components.supporting.hooks.studio.use.touch.edit.actions.c3d54fb0'))
                    }

                    localTaskId = `touch-${taskId}`
                    const task = createTask(
                        translate('components.supporting.hooks.studio.use.touch.edit.actions.e1d93601', {
                            p0: node.data.title ?? ''
                        }),
                        {
                            nodeId,
                            targetNodeIds: [nodeId],
                            runId: operationRunId,
                            remoteTaskId: taskId,
                            resultKind: 'touch_edit',
                            inputSnapshotHash,
                            inputNodeIds,
                            stage: translate('components.supporting.hooks.studio.use.touch.edit.actions.a1888caf'),
                            progress: 0,
                            status: 'running'
                        }
                    )
                    useUiStore.getState().upsertTask({
                        ...task,
                        id: localTaskId,
                        remoteTaskId: taskId
                    })

                    const terminal = await waitUserTaskSseTerminal({
                        taskId,
                        timeoutMs: TASK_SSE_TIMEOUT_MS
                    })

                    if (terminal.kind === 'superseded') {
                        useUiStore.getState().updateNodeData(nodeId, {
                            status: 'generating',
                            resultSummary: translate(
                                'components.supporting.hooks.studio.use.touch.edit.actions.b2ec53b7'
                            )
                        })
                        useUiStore.getState().patchTask(localTaskId, {
                            status: 'waiting',
                            stage: translate('components.supporting.hooks.studio.use.touch.edit.actions.56884456')
                        })
                        keepRunForRecovery = true
                        return false
                    }
                    if (!live()) return false

                    let imageUrl = ''
                    if (
                        terminal.kind === 'sse' &&
                        (terminal.event.type === 'complete' || terminal.event.type === 'partial_failed')
                    ) {
                        imageUrl = pickImageUrl(terminal.event.data)
                    }
                    if (!imageUrl) {
                        const detail = await fetchUserTaskDetailOnce(taskId)
                        const st = normalizeTaskStatus(detail?.status)
                        if (isOngoingUserTaskStatus(st)) {
                            useUiStore.getState().patchTask(localTaskId, {
                                status: 'waiting',
                                stage: translate('components.supporting.hooks.studio.use.touch.edit.actions.71264891')
                            })
                            keepRunForRecovery = true
                            return false
                        }
                        if (st === 'FAILED') {
                            throw new Error(
                                String(
                                    detail?.errorMessage ||
                                        translate('components.supporting.hooks.studio.use.touch.edit.actions.566eae9b')
                                )
                            )
                        }
                        imageUrl = pickImageUrl(detail?.resultData)
                    }
                    if (!imageUrl) {
                        throw new Error(translate('components.supporting.hooks.studio.use.touch.edit.actions.37e35c38'))
                    }
                    imageUrl = requireSafeMediaUrl(imageUrl)

                    useUiStore.getState().updateNodeData(nodeId, {
                        status: 'success',
                        mediaUrl: imageUrl,
                        operationRunId: undefined,
                        mediaKind: 'image',
                        resultSummary: translate('components.supporting.hooks.studio.use.touch.edit.actions.6f8f3fa6'),
                        errorMessage: undefined
                    })
                    useUiStore.getState().patchTask(localTaskId, {
                        status: 'succeeded',
                        stage: translate('components.supporting.hooks.studio.use.touch.edit.actions.5e7b376a'),
                        progress: 100
                    })
                    useUiStore.getState().closeTouchEditSession(session)
                    message.success(translate('components.supporting.hooks.studio.use.touch.edit.actions.6f8f3fa6'))
                    return true
                } catch (error: unknown) {
                    const errMsg = String(
                        (error as {msg?: string; message?: string})?.msg ||
                            (error as Error)?.message ||
                            translate('components.supporting.hooks.studio.use.touch.edit.actions.566eae9b')
                    )
                    openRechargeModalFromInsufficientBalance(errMsg)
                    if (live())
                        useUiStore.getState().updateNodeData(nodeId, {
                            status: 'failed',
                            errorMessage: errMsg,
                            resultSummary: undefined
                        })
                    if (localTaskId) {
                        useUiStore.getState().patchTask(localTaskId, {
                            status: 'failed',
                            stage: translate('components.supporting.hooks.studio.use.touch.edit.actions.dff35996'),
                            errorMessage: errMsg
                        })
                    }
                    message.error(errMsg)
                    return false
                } finally {
                    const task = localTaskId
                        ? useUiStore.getState().tasks.find((item) => item.id === localTaskId)
                        : null
                    if (task?.status === 'running' && useUiStore.getState().scopeKey === scopeKey && !live()) {
                        useUiStore.getState().patchTask(localTaskId, {
                            status: 'succeeded',
                            stage: translate('components.supporting.hooks.studio.use.touch.edit.actions.2d0e5514'),
                            progress: 100
                        })
                    }
                    if (!keepRunForRecovery) settleOperationRun(scopeKey, operationRunId, [nodeId])
                }
            })
        } finally {
            setBusy(false)
        }
    }, [nodeId, translate])

    return {generate, busy}
}
