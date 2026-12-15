'use client'

import {useEffect, useRef} from 'react'
import {
    applyCreationStoreScopeLiveGenFromRoute,
    applyStep3GenVisualFromRoute,
    waitForCreationStoreHydrated
} from '@/hooks/use-creation-store-hydration'
import {useCreationStore} from '@/stores/canvas/creation'
import type {RouteLikeLocation} from '@/types/route-like'
import {CREATE_FLOW_SCOPE_CHANGED_EVENT, dispatchCreateFlowScopeChanged} from '@/utils/create-flow-live-gen-events'

export function useCreateFlowLiveGenResume(options: { route: RouteLikeLocation }) {
    const routeRef = useRef(options.route)
    routeRef.current = options.route

    const currentProjectId = useCreationStore((s) => s.currentProjectId)
    const currentEpisodeId = useCreationStore((s) => s.currentEpisodeId)

    const stateRef = useRef({
        resumeGeneration: 0,
        resumeTimer: null as ReturnType<typeof setTimeout> | null,
        resumeInFlight: null as Promise<void> | null
    })

    async function runLiveGenResume(
        gen: number,
        reason: 'scope-or-route' | 'panel-return' | 'manual'
    ) {
        const state = stateRef.current
        if (gen !== state.resumeGeneration) return
        if (typeof window === 'undefined') return

        if (state.resumeInFlight) {
            await state.resumeInFlight
            if (gen !== state.resumeGeneration) return
        }

        const pending = (async () => {
            await waitForCreationStoreHydrated(useCreationStore.getState(), routeRef.current)
            if (gen !== state.resumeGeneration) return

            applyCreationStoreScopeLiveGenFromRoute(useCreationStore.getState(), routeRef.current)
            applyStep3GenVisualFromRoute(useCreationStore.getState(), routeRef.current)
            if (gen !== state.resumeGeneration) return

            dispatchCreateFlowScopeChanged({reason})
        })()

        state.resumeInFlight = pending
        try {
            await pending
        } finally {
            if (state.resumeInFlight === pending) state.resumeInFlight = null
        }
    }

    function scheduleLiveGenResume(reason: 'scope-or-route' | 'panel-return' | 'manual') {
        if (typeof window === 'undefined') return
        const state = stateRef.current
        state.resumeGeneration++
        const gen = state.resumeGeneration
        if (state.resumeTimer) clearTimeout(state.resumeTimer)
        state.resumeTimer = setTimeout(() => {
            state.resumeTimer = null
            void runLiveGenResume(gen, reason)
        }, 64)
    }

    const scheduleLiveGenResumeRef = useRef(scheduleLiveGenResume)
    scheduleLiveGenResumeRef.current = scheduleLiveGenResume

    const prevScopeRef = useRef<readonly [number | null, number | null] | null>(null)
    useEffect(() => {
        const prev = prevScopeRef.current
        prevScopeRef.current = [currentProjectId, currentEpisodeId] as const
        if (!prev) return
        if (prev[0] === currentProjectId && prev[1] === currentEpisodeId) return
        scheduleLiveGenResumeRef.current('scope-or-route')
    }, [currentProjectId, currentEpisodeId])

    return {scheduleLiveGenResume}
}

export function useCreateFlowScopeChangedResume(onResume: () => void | Promise<void>) {
    const onResumeRef = useRef(onResume)
    onResumeRef.current = onResume

    useEffect(() => {
        let scopeResumeGeneration = 0
        let scopeResumeInFlight: Promise<void> | null = null
        let disposed = false

        const run = async (gen: number) => {
            if (disposed || gen !== scopeResumeGeneration) return
            if (scopeResumeInFlight) {
                try {
                    await scopeResumeInFlight
                } catch {
                }
                if (disposed || gen !== scopeResumeGeneration) return
            }

            const pending = Promise.resolve().then(() => onResumeRef.current())
            scopeResumeInFlight = pending as Promise<void>
            try {
                await pending
            } finally {
                if (scopeResumeInFlight === pending) scopeResumeInFlight = null
            }
        }

        const handler = () => {
            const gen = ++scopeResumeGeneration
            void run(gen)
        }

        window.addEventListener(CREATE_FLOW_SCOPE_CHANGED_EVENT, handler)
        return () => {
            disposed = true
            scopeResumeGeneration += 1
            window.removeEventListener(CREATE_FLOW_SCOPE_CHANGED_EVENT, handler)
        }
    }, [])
}
