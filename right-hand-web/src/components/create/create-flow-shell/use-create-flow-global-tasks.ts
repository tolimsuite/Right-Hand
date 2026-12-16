'use client'

import {useTranslation} from '@/locales'
import {message} from 'antd'
import {useCallback} from 'react'
import {getRouteLikeSnapshot} from '@/hooks/use-route-like'
import {fetchUserTaskDetailOnce} from '@/hooks/use-task-sse-follow'
import {useCreationStore} from '@/stores/canvas/creation'
import type {BillingQuoteRequest, UserTaskRow} from '@/types/business-api'
import {dispatchCreateFlowTaskCommand} from '@/utils/create-flow-task-command'
import {
    buildTaskResumeBillingRequest,
    extractSceneIdsFromPartialFailed,
    normUserTaskType,
    parseTaskPartialFailedData
} from '@/utils/task-partial-failed'
import {buildStoryboardScriptSubmitBody} from '@/utils/storyboard-script-submit-body'
import {normUserTaskCancelType, requestCancelUserTask} from '@/utils/user-task-cancel-flow'

function parseTaskId(raw: unknown): number | null {
    const n = Number(raw)
    return Number.isFinite(n) && n > 0 ? n : null
}

function bizErrMsg(e: unknown): string {
    const x = e as {msg?: string; message?: string}
    return String(x?.msg ?? x?.message ?? (e as Error)?.message ?? '')
}

async function resolveFailedStoryboardScriptSceneIds(task: UserTaskRow): Promise<number[]> {
    const fromRow = extractSceneIdsFromPartialFailed(parseTaskPartialFailedData(task.resultData))
    if (fromRow.length) return fromRow
    try {
        const detail = await fetchUserTaskDetailOnce(Number(task.id))
        const fromDetail = extractSceneIdsFromPartialFailed(parseTaskPartialFailedData(detail?.resultData))
        if (fromDetail.length) return fromDetail
    } catch {}
    return extractSceneIdsFromPartialFailed(useCreationStore.getState().storyboardScriptPartialFailedData)
}

function resolveTaskOwnerStepIndex(taskType: unknown): number {
    const ty = normUserTaskType(taskType)
    if (ty === 'storyboard_audio_generate') {
        return 5
    }
    if (ty === 'storyboard_video_prompt_batch' || ty === 'storyboard_video_generate') {
        return 4
    }
    if (
        ty === 'storyboard_script_batch' ||
        ty === 'storyboard_image_prompt_batch' ||
        ty === 'storyboard_image_generate' ||
        ty === 'storyboard_image_batch'
    ) {
        return 3
    }
    return 2
}

export function useCreateFlowGlobalTasks(options: {goToCreateStep: (stepIndex: number) => Promise<void>}) {
    const translate = useTranslation()
    const {goToCreateStep} = options

    const handleGlobalTaskRestart = useCallback(
        async (task: UserTaskRow) => {
            const taskId = parseTaskId(task.id)
            if (!taskId) {
                message.warning(translate('components.create.create.flow.shell.use.create.flow.global.tasks.ab30a803'))
                return
            }
            const ty = normUserTaskCancelType(task.taskType)
            const status = String(task?.status ?? '').toUpperCase()
            await goToCreateStep(resolveTaskOwnerStepIndex(task.taskType))
            if (status === 'FAILED' && ty === 'storyboard_script_batch') {
                const sceneIds = await resolveFailedStoryboardScriptSceneIds(task)
                dispatchCreateFlowTaskCommand('restart', {
                    taskId,
                    taskType: task.taskType ?? null,
                    ...(sceneIds.length ? {sceneIds} : {}),
                    manualAgentModelPick: false
                })
            } else {
                useCreationStore.getState().removePausedTaskFollow(taskId)
                dispatchCreateFlowTaskCommand('track', {taskId, taskType: task.taskType ?? null})
            }
            window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
        },
        [goToCreateStep, translate]
    )

    const resolveGlobalTaskRestartBillingRequest = useCallback(
        async (task: UserTaskRow): Promise<BillingQuoteRequest | null> => {
            if (normUserTaskType(task.taskType) !== 'storyboard_script_batch') return null
            const sceneIds = await resolveFailedStoryboardScriptSceneIds(task)
            const store = useCreationStore.getState()
            const submitBody = await buildStoryboardScriptSubmitBody({
                store,
                route: getRouteLikeSnapshot(),
                currentPanels: store.formData.storyboardScript.panels,
                ...(sceneIds.length ? {sceneIds} : {}),
                manualAgentModelPick: false
            })
            return submitBody ? {quoteType: 'STORYBOARD_SCRIPT', payload: {...submitBody}} : null
        },
        []
    )

    const handleGlobalTaskResume = useCallback(
        async (task: UserTaskRow) => {
            const taskId = parseTaskId(task.id)
            if (!taskId) {
                message.warning(translate('components.create.create.flow.shell.use.create.flow.global.tasks.dd6c01e4'))
                return
            }
            const ty = normUserTaskType(task.taskType)
            const hide = message.loading(
                translate('components.create.create.flow.shell.use.create.flow.global.tasks.ea473ebf'),
                0
            )
            try {
                useCreationStore.getState().removePausedTaskFollow(taskId)
                await goToCreateStep(resolveTaskOwnerStepIndex(task.taskType))
                dispatchCreateFlowTaskCommand('resume', {taskId, taskType: task.taskType ?? null})
                if (ty === 'storyboard_script_batch') {
                    message.success(
                        translate('components.create.create.flow.shell.use.create.flow.global.tasks.95239998')
                    )
                } else if (ty === 'asset_extract') {
                    message.success(
                        translate('components.create.create.flow.shell.use.create.flow.global.tasks.d070ab59')
                    )
                } else if (ty === 'storyboard_image_prompt_batch') {
                    message.success(
                        translate('components.create.create.flow.shell.use.create.flow.global.tasks.003847fa')
                    )
                } else if (ty === 'storyboard_video_prompt_batch') {
                    message.success(
                        translate('components.create.create.flow.shell.use.create.flow.global.tasks.af7b17fa')
                    )
                } else if (ty === 'storyboard_video_generate') {
                    message.success(
                        translate('components.create.create.flow.shell.use.create.flow.global.tasks.ae6383fd')
                    )
                } else {
                    message.success(
                        translate('components.create.create.flow.shell.use.create.flow.global.tasks.d9b0b5b0')
                    )
                }
            } catch (e: unknown) {
                message.error(
                    bizErrMsg(e) ||
                        translate('components.create.create.flow.shell.use.create.flow.global.tasks.7978b694')
                )
            } finally {
                hide()
            }
        },
        [goToCreateStep, translate]
    )

    const resolveGlobalTaskResumeBillingRequest = useCallback(
        (task: UserTaskRow): BillingQuoteRequest | null => buildTaskResumeBillingRequest(task.id),
        []
    )

    const handleGlobalTaskStop = useCallback(
        async (task: UserTaskRow) => {
            const taskId = parseTaskId(task.id)
            if (!taskId) {
                message.warning(translate('components.create.create.flow.shell.use.create.flow.global.tasks.64b47999'))
                return
            }
            let remoteCancelRequested = false
            try {
                await requestCancelUserTask(task)
                remoteCancelRequested = true
                message.success(translate('components.create.create.flow.shell.use.create.flow.global.tasks.995230b2'))
            } catch (e: unknown) {
                const ax = e as {response?: {status?: number}; msg?: string; message?: string}
                const st = ax?.response?.status
                if (st === 404) {
                    message.warning(
                        translate('components.create.create.flow.shell.use.create.flow.global.tasks.4f31ecaf')
                    )
                } else {
                    message.warning(
                        bizErrMsg(e) ||
                            translate('components.create.create.flow.shell.use.create.flow.global.tasks.ccd8b609')
                    )
                }
            }
            useCreationStore.getState().addPausedTaskFollow(taskId)
            window.dispatchEvent(
                new CustomEvent('create-flow-stop-task', {
                    detail: {taskId, taskType: task.taskType ?? null, remoteCancelRequested}
                })
            )
            window.dispatchEvent(new CustomEvent('create-flow-global-tasks-updated'))
        },
        [translate]
    )

    return {
        handleGlobalTaskRestart,
        resolveGlobalTaskRestartBillingRequest,
        handleGlobalTaskResume,
        resolveGlobalTaskResumeBillingRequest,
        handleGlobalTaskStop
    }
}
