'use client'

import {useTranslation} from '@/locales'
import {useMemo, useState} from 'react'
import {Button, message, Progress} from 'antd'
import {CheckOutlined, CloseOutlined, StopOutlined} from '@ant-design/icons'
import {useStudioCommands} from '@/hooks/studio/use-commands'
import {selectTasks as selectStudioTasks, useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import type {Task as StudioTask, TaskStatus as StudioTaskStatus} from '@/types'
import {requestCancelUserTaskById} from '@/utils/user-task-cancel-flow'
import {userTaskCancel, userTaskCancelBatch} from '@/utils/business-api'
import {formatTaskEtaText} from '@/utils/task-sse-progress-text'
import {recoverRemoteTask as recoverStudioRemoteTask} from '@/utils/studio/remote-task-recovery'
import {STUDIO_LEGACY_RUNNING_TASK_STAGE, STUDIO_LEGACY_VIDEO_TASK_TITLE} from '@/utils/studio/studio-compatibility'

const TASK_STATUS_LABEL_KEYS: Record<StudioTaskStatus, string> = {
    queued: 'components.studio.shell.studio.task.list.0eddabe7',
    running: 'components.studio.shell.studio.task.list.63d85513',
    waiting: 'components.studio.shell.studio.task.list.c9d23787',
    succeeded: 'components.studio.shell.studio.task.list.5e7b376a',
    failed: 'components.studio.shell.studio.task.list.eb208cd0',
    cancelled: 'components.studio.shell.studio.task.list.212e800b'
}

export function StudioTaskList({limit = 8}: {limit?: number}) {
    const translate = useTranslation()
    const allTasks = useStudioUiStore(selectStudioTasks)
    const tasks = useMemo(() => allTasks.slice(0, limit), [allTasks, limit])
    const {confirmPipeline, cancelTask} = useStudioCommands()
    const [cancellingTaskId, setCancellingTaskId] = useState('')
    const [stoppingQueued, setStoppingQueued] = useState(false)
    const queuedCanvasTasks = allTasks.filter(
        (task) => task.canvasOperationId && task.canvasTaskId && task.status === 'queued' && task.canCancel
    )

    const activeVideoTasks = allTasks.filter(
        (task) =>
            task.canvasOperationId &&
            task.title === STUDIO_LEGACY_VIDEO_TASK_TITLE &&
            (task.status === 'queued' || task.status === 'running' || task.status === 'waiting')
    )
    const estimates = activeVideoTasks.flatMap((task) => (task.canvasVideoFinishEta ? [task.canvasVideoFinishEta] : []))
    const batchEta =
        estimates.length === activeVideoTasks.length && estimates.length > 1
            ? formatTaskEtaText({
                  estimatedFinishAtP50: Math.max(...estimates.map(({p50}) => p50)),
                  estimatedFinishAtP90: Math.max(...estimates.map(({p90}) => p90))
              })
            : ''

    const cancelRemoteTask = async (task: StudioTask, remoteTaskId: number | string) => {
        if (cancellingTaskId) return
        setCancellingTaskId(task.id)
        useStudioUiStore
            .getState()
            .patchTask(task.id, {stage: translate('components.studio.shell.studio.task.list.bb59d90a')})
        try {
            if (task.canvasTaskId) {
                await userTaskCancel({taskId: String(remoteTaskId), taskSource: 'MEDIA'})
                useStudioUiStore.getState().patchTask(task.id, {
                    canCancel: false,
                    stage: translate('components.studio.shell.studio.task.list.37dba62d')
                })
                message.success(translate('components.studio.shell.studio.task.list.88d549ce'))
            } else {
                await requestCancelUserTaskById(remoteTaskId)
                useStudioUiStore
                    .getState()
                    .patchTask(task.id, {stage: translate('components.studio.shell.studio.task.list.5133fb7a')})
                void recoverStudioRemoteTask({
                    ...task,
                    status: 'waiting',
                    stage: translate('components.studio.shell.studio.task.list.5133fb7a')
                }).catch(() => {
                    useStudioUiStore.getState().patchTask(task.id, {
                        status: 'waiting',
                        stage: translate('components.studio.shell.studio.task.list.0d6613b0')
                    })
                })
                message.info(translate('components.studio.shell.studio.task.list.73a454d4'))
            }
        } catch (error: unknown) {
            const errorMessage =
                (error as Error)?.message || translate('components.studio.shell.studio.task.list.635f0911')
            if (task.canvasTaskId) {
                useStudioUiStore
                    .getState()
                    .patchTask(
                        task.id,
                        errorMessage.includes(STUDIO_LEGACY_RUNNING_TASK_STAGE)
                            ? {canCancel: false, stage: translate('components.studio.shell.studio.task.list.9487a76a')}
                            : {stage: translate('components.studio.shell.studio.task.list.3936181e')}
                    )
            } else {
                useStudioUiStore.getState().patchTask(task.id, {
                    stage: translate('components.studio.shell.studio.task.list.c7bb17b6'),
                    errorMessage
                })
            }
            message.error(errorMessage)
        } finally {
            setCancellingTaskId('')
        }
    }

    const stopQueuedCanvasTasks = async () => {
        if (stoppingQueued || !queuedCanvasTasks.length) return
        setStoppingQueued(true)
        try {
            const selectedTasks = queuedCanvasTasks.slice(0, 100)
            const result = await userTaskCancelBatch({
                taskSource: 'MEDIA',
                taskIds: selectedTasks.map((task) => task.canvasTaskId!)
            })
            const byId = new Map(selectedTasks.map((task) => [String(task.canvasTaskId!), task]))
            for (const item of result.items ?? []) {
                const task = byId.get(String(item.taskId))
                if (!task) continue
                if (item.status === 'CANCELLED' || item.status === 'ALREADY_CANCELLED') {
                    useStudioUiStore.getState().patchTask(task.id, {
                        canCancel: false,
                        stage: translate('components.studio.shell.studio.task.list.37dba62d')
                    })
                } else if (item.status === 'IN_PROGRESS') {
                    useStudioUiStore.getState().patchTask(task.id, {
                        canCancel: false,
                        stage: translate('components.studio.shell.studio.task.list.9487a76a')
                    })
                }
            }
            const remaining = queuedCanvasTasks.length - selectedTasks.length
            message.info(
                translate('components.studio.shell.studio.task.list.389fb0a0', {
                    p0: result.cancelCount + (result.alreadyCancelledCount ?? 0),
                    p1: result.runningCount ?? 0,
                    p2: result.rejectedCount
                        ? translate('components.studio.shell.studio.task.list.4230cd8a', {p0: result.rejectedCount})
                        : '',
                    p3: remaining ? translate('components.studio.shell.studio.task.list.1abe61f0', {p0: remaining}) : ''
                })
            )
        } catch (error: unknown) {
            message.error((error as Error)?.message || translate('components.studio.shell.studio.task.list.b6cabb10'))
        } finally {
            setStoppingQueued(false)
        }
    }

    if (!tasks.length) {
        return (
            <div className="studio-panel-empty">{translate('components.studio.shell.studio.task.list.8b681336')}</div>
        )
    }

    return (
        <div
            className="studio-task-list"
            aria-live="polite"
            aria-label={translate('components.studio.shell.studio.task.list.40668830')}
        >
            {activeVideoTasks.length > 1 ? (
                <p>
                    {translate('components.studio.shell.studio.task.list.5db5c6a2', {
                        p0: activeVideoTasks.length ?? '',
                        p1:
                            (batchEta
                                ? translate('components.studio.shell.studio.task.list.ffdf9da4', {p0: batchEta ?? ''})
                                : translate('components.studio.shell.studio.task.list.70aa899e')) ?? ''
                    })}
                </p>
            ) : null}
            {queuedCanvasTasks.length > 1 ? (
                <Button
                    size="small"
                    icon={<StopOutlined />}
                    loading={stoppingQueued}
                    onClick={() => void stopQueuedCanvasTasks()}
                >
                    {translate('components.studio.shell.studio.task.list.3e521112', {
                        p0: Math.min(queuedCanvasTasks.length, 100) ?? ''
                    })}
                </Button>
            ) : null}
            {tasks.map((task) => {
                const remoteTaskId = task.canvasTaskId ?? task.remoteTaskId ?? studioRemoteTaskId(task.id)
                const remote = Boolean(task.canvasOperationId || remoteTaskId)
                const canCancelRemote = task.canvasOperationId
                    ? Boolean(task.canvasTaskId && task.status === 'queued' && task.canCancel)
                    : true
                const statusLabel =
                    task.canvasOperationId && task.status === 'waiting'
                        ? translate('components.studio.shell.studio.task.list.1e3955d4')
                        : translate(TASK_STATUS_LABEL_KEYS[task.status])
                return (
                    <article
                        key={task.id}
                        className={`studio-task studio-task--${task.status}`}
                        aria-label={translate('components.studio.shell.studio.task.list.ce1fab77', {
                            p0: task.title,
                            p1: statusLabel
                        })}
                    >
                        <div className="studio-task__header">
                            <strong>{task.title}</strong>
                            <span>
                                {translate('components.studio.shell.studio.task.list.475e8654', {
                                    p0: remote
                                        ? translate('components.studio.shell.studio.task.list.80d3aa20')
                                        : translate('components.studio.shell.studio.task.list.a3823993'),
                                    p1: statusLabel
                                })}
                            </span>
                        </div>
                        <p>{task.stage}</p>
                        <Progress
                            percent={task.progress}
                            aria-label={translate('components.studio.shell.studio.task.list.1b396a7d', {
                                p0: task.title ?? '',
                                p1: Math.round(task.progress) ?? ''
                            })}
                            size="small"
                            showInfo={false}
                            status={
                                task.status === 'failed'
                                    ? 'exception'
                                    : task.status === 'succeeded'
                                      ? 'success'
                                      : 'active'
                            }
                        />
                        {task.errorMessage ? <div className="studio-task__error">{task.errorMessage}</div> : null}
                        <div className="studio-task__actions">
                            {task.status === 'waiting' && !remote ? (
                                <Button
                                    size="small"
                                    type="primary"
                                    icon={<CheckOutlined />}
                                    onClick={() => void confirmPipeline(task.id)}
                                >
                                    {translate('components.studio.shell.studio.task.list.8cf3e8f3')}
                                </Button>
                            ) : null}
                            {(task.status === 'running' || task.status === 'queued' || task.status === 'waiting') &&
                            (!remote || canCancelRemote) ? (
                                <Button
                                    size="small"
                                    icon={<StopOutlined />}
                                    loading={cancellingTaskId === task.id}
                                    onClick={() =>
                                        remoteTaskId
                                            ? void cancelRemoteTask(task, remoteTaskId)
                                            : void cancelTask(task.id)
                                    }
                                >
                                    {remote
                                        ? translate('components.studio.shell.studio.task.list.986f5007')
                                        : translate('components.studio.shell.studio.task.list.f67d7b4f')}
                                </Button>
                            ) : null}
                            {remote &&
                            !remoteTaskId &&
                            (task.status === 'queued' || task.status === 'running' || task.status === 'waiting') ? (
                                <span>{translate('components.studio.shell.studio.task.list.f513df9f')}</span>
                            ) : null}
                            {task.canvasOperationId && task.status === 'running' ? (
                                <span>{translate('components.studio.shell.studio.task.list.8b383234')}</span>
                            ) : null}
                            {task.status === 'failed' && !remote ? (
                                <span>{translate('components.studio.shell.studio.task.list.2980da1c')}</span>
                            ) : null}
                            {task.status === 'succeeded' ? (
                                <span>
                                    <CheckOutlined />{' '}
                                    {task.canvasOperationId
                                        ? translate('components.studio.shell.studio.task.list.d6b5972f')
                                        : remote
                                          ? translate('components.studio.shell.studio.task.list.64686c13')
                                          : translate('components.studio.shell.studio.task.list.3aeac350')}
                                </span>
                            ) : null}
                            {task.status === 'cancelled' ? (
                                <span>
                                    <CloseOutlined />{' '}
                                    {remote
                                        ? translate('components.studio.shell.studio.task.list.caee99f6')
                                        : translate('components.studio.shell.studio.task.list.093accde')}
                                </span>
                            ) : null}
                        </div>
                    </article>
                )
            })}
        </div>
    )
}

function studioRemoteTaskId(value: string): number | null {
    const match = /^studio-(?:image|video)-(\d+)$/.exec(value)
    if (!match) return null
    const id = Number(match[1])
    return Number.isFinite(id) && id > 0 ? id : null
}
