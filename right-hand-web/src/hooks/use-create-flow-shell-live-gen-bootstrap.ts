'use client'

import {useEffect, useRef} from 'react'
import {applyStoryboardScriptPanelsFromApi} from '@/hooks/use-create-flow-storyboard-sync'
import {
    applyCreationStoreScopeLiveGenFromRoute,
    applyStep3GenVisualFromRoute,
    waitForCreationStoreHydrated
} from '@/hooks/use-creation-store-hydration'
import {useStoryboardScriptBatchGenerate} from '@/hooks/use-storyboard-script-batch-generate'
import {useCreationStore} from '@/stores/canvas/creation'
import type {StoryboardPanel} from '@/types/creation'
import type {RouteLikeLocation} from '@/types/route-like'
import {dispatchCreateFlowScopeChanged} from '@/utils/create-flow-live-gen-events'
import {routePathToCreationStep} from '@/utils/create-flow-routes'
import {purgeTerminalStep3ModalSseTasks} from '@/utils/step3-live-gen-restore'
import {purgeTerminalStep4LiveGenTasks} from '@/utils/step4-live-gen-restore'

export function useCreateFlowShellLiveGenBootstrap(options: {
    route: RouteLikeLocation
    syncProjectContextFromRoute: () => void
    enabled?: boolean
}) {
    const {route, syncProjectContextFromRoute, enabled = true} = options
    const storyboardScriptGen = useStoryboardScriptBatchGenerate()

    const routeRef = useRef(route)
    routeRef.current = route
    const syncProjectContextRef = useRef(syncProjectContextFromRoute)
    syncProjectContextRef.current = syncProjectContextFromRoute
    const storyboardScriptGenRef = useRef(storyboardScriptGen)
    storyboardScriptGenRef.current = storyboardScriptGen

    const stateRef = useRef({
        bootstrapGeneration: 0,
        bootstrapTimer: null as ReturnType<typeof setTimeout> | null,
        bootstrapInFlight: null as Promise<void> | null
    })

    async function runShellLiveGenBootstrap(gen: number) {
        const state = stateRef.current
        if (gen !== state.bootstrapGeneration) return
        if (typeof window === 'undefined') return

        if (state.bootstrapInFlight) {
            await state.bootstrapInFlight
            if (gen !== state.bootstrapGeneration) return
        }

        const pending = (async () => {
            syncProjectContextRef.current()
            const creationStore = useCreationStore.getState()
            await waitForCreationStoreHydrated(creationStore, routeRef.current)
            if (gen !== state.bootstrapGeneration) return

            applyCreationStoreScopeLiveGenFromRoute(useCreationStore.getState(), routeRef.current)
            applyStep3GenVisualFromRoute(useCreationStore.getState(), routeRef.current)
            await purgeTerminalStep3ModalSseTasks(useCreationStore.getState(), routeRef.current)
            if (gen !== state.bootstrapGeneration) return
            await purgeTerminalStep4LiveGenTasks(useCreationStore.getState(), routeRef.current)
            if (gen !== state.bootstrapGeneration) return

            useCreationStore.getState().refreshStep3VisualGeneratingFlag()

            const storeNow = useCreationStore.getState()
            const onStoryboardScriptPage =
                routePathToCreationStep(routeRef.current.path) === 'storyboard-script'
            const hasPersistedStoryboardScriptWork =
                storeNow.isGeneratingStoryboard ||
                (storeNow.storyboardScriptActiveTaskId != null &&
                    Number(storeNow.storyboardScriptActiveTaskId) > 0)

            if (!onStoryboardScriptPage && hasPersistedStoryboardScriptWork) {
                const panels =
                    (storeNow.formData.storyboardScript?.panels as StoryboardPanel[]) ?? []
                await storyboardScriptGenRef.current.restoreOngoingGenerationIfNeeded(
                    panels,
                    (next) => {
                        if (gen !== state.bootstrapGeneration) return
                        applyStoryboardScriptPanelsFromApi(next)
                    },
                    () => {
                        if (gen !== state.bootstrapGeneration) return
                        if (!useCreationStore.getState().isGeneratingStoryboard) {
                            useCreationStore.getState().setStoryboardGenerating(true)
                        }
                    }
                )
                if (gen !== state.bootstrapGeneration) return
            }

            dispatchCreateFlowScopeChanged({reason: 'scope-or-route'})
        })()

        state.bootstrapInFlight = pending
        try {
            await pending
        } finally {
            if (state.bootstrapInFlight === pending) state.bootstrapInFlight = null
        }
    }

    function scheduleShellLiveGenBootstrap() {
        if (typeof window === 'undefined') return
        const state = stateRef.current
        state.bootstrapGeneration++
        const gen = state.bootstrapGeneration
        if (state.bootstrapTimer) clearTimeout(state.bootstrapTimer)
        state.bootstrapTimer = setTimeout(() => {
            state.bootstrapTimer = null
            void runShellLiveGenBootstrap(gen)
        }, 48)
    }

    const scheduleRef = useRef(scheduleShellLiveGenBootstrap)
    scheduleRef.current = scheduleShellLiveGenBootstrap

    const currentProjectId = useCreationStore((s) => s.currentProjectId)
    const currentEpisodeId = useCreationStore((s) => s.currentEpisodeId)
    const routeProjectId = route.query.projectId
    const routeEpisodeId = route.query.episodeId

    useEffect(() => {
        if (!enabled) return
        scheduleRef.current()
    }, [currentProjectId, currentEpisodeId, route.path, routeProjectId, routeEpisodeId, enabled])

    return {scheduleShellLiveGenBootstrap}
}
