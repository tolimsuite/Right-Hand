'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef} from 'react'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {recoverRemoteTask as recoverStudioRemoteTask} from '@/utils/studio/remote-task-recovery'

export function useStudioRemoteTaskRecovery(enabled = true): void {
    const translate = useTranslation()
    const hydrated = useStudioUiStore((state) => state.hydrated)
    const scopeKey = useStudioUiStore((state) => state.scopeKey)
    const canvasMode = useStudioUiStore((state) => state.canvasMode)
    const recoveredScopeRef = useRef('')

    useEffect(() => {
        if (
            !enabled ||
            useStudioUiStore.getState().readOnly ||
            !hydrated ||
            canvasMode !== 'free' ||
            recoveredScopeRef.current === scopeKey
        )
            return
        recoveredScopeRef.current = scopeKey
        const tasks = useStudioUiStore
            .getState()
            .tasks.filter(
                (task) =>
                    task.resultKind !== 'director_space' &&
                    Boolean(task.remoteTaskId) &&
                    (task.status === 'running' || task.status === 'queued' || task.status === 'waiting')
            )
        for (const task of tasks) {
            void recoverStudioRemoteTask(task).catch(() => {
                if (useStudioUiStore.getState().scopeKey === scopeKey) {
                    useStudioUiStore.getState().patchTask(task.id, {
                        status: 'waiting',
                        stage: translate('components.supporting.hooks.studio.use.remote.task.recovery.7482f740')
                    })
                }
            })
        }
    }, [canvasMode, enabled, hydrated, scopeKey])
}
