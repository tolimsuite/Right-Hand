'use client'

import {useEffect, useLayoutEffect, useRef} from 'react'
import {suspendAllTaskSseFollows} from '@/hooks/use-task-sse-follow'
import {useCreationStore} from '@/stores/canvas/creation'

export function useCreateFlowTaskSseBoundary(
    routePath: string,
    syncTitleInputWidth: () => void
): void {
    const previousPathRef = useRef<string | undefined>(undefined)
    useLayoutEffect(() => {
        const previousPath = previousPathRef.current
        previousPathRef.current = routePath
        if (previousPath !== undefined && routePath !== previousPath) {
            useCreationStore.getState().setStep3AssetListSyncReady(false)
            suspendAllTaskSseFollows()
        }
        window.setTimeout(syncTitleInputWidth, 0)
    }, [routePath, syncTitleInputWidth])

    const step3ScopeKey = useCreationStore((state) => state.step3GenVisualScopeKey())
    const previousScopeKeyRef = useRef<string | undefined>(undefined)
    useLayoutEffect(() => {
        const previousScopeKey = previousScopeKeyRef.current
        previousScopeKeyRef.current = step3ScopeKey
        if (previousScopeKey !== undefined && previousScopeKey && step3ScopeKey !== previousScopeKey) {
            suspendAllTaskSseFollows()
        }
    }, [step3ScopeKey])

    useEffect(
        () => () => {
            suspendAllTaskSseFollows()
            const store = useCreationStore.getState()
            store.syncStep3GenVisualToCurrentScope()
            store.syncStep4PlusLiveGenToCurrentScope()
        },
        []
    )
}
