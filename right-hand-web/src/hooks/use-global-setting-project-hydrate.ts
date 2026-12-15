'use client'

import {useTranslation} from '@/locales'
import {message} from 'antd'
import {useCallback, useContext, useRef} from 'react'
import {waitForCreationStoreHydrated} from '@/hooks/use-creation-store-hydration'
import {useRouteLikeNavigator} from '@/hooks/use-route-like'
import {useCreationStore} from '@/stores/canvas/creation'
import type {RouteLikeLocation} from '@/types/route-like'
import {
    clearStaleCreateFlowProjectContext,
    isProjectMissingApiError,
    shouldSkipFlowProjectScopedApis
} from '@/utils/create-flow-project-context'
import {
    hydrateCreationStoreFromProjectDetail,
    resolveRouteProjectId
} from '@/utils/hydrate-creation-store-from-project-detail'
import {createFlowShellContext} from '@/utils/create-flow-injection'

export function useGlobalSettingProjectHydrate() {
    const translate = useTranslation()
    const navigator = useRouteLikeNavigator()
    const createFlowShell = useContext(createFlowShellContext)
    const hydratingRef = useRef(false)
    const hydrateGenRef = useRef(0)

    const hydrateFromProjectApi = useCallback(
        async (route: RouteLikeLocation, options?: { force?: boolean }): Promise<boolean> => {
            if (shouldSkipFlowProjectScopedApis(route)) return false

            const projectId = resolveRouteProjectId(route.query as Record<string, unknown>)
            if (!projectId) return false

            const gen = ++hydrateGenRef.current
            hydratingRef.current = true
            const creationStore = useCreationStore.getState()
            try {
                await waitForCreationStoreHydrated(creationStore, route)
                if (gen !== hydrateGenRef.current) return false
                const detail = await hydrateCreationStoreFromProjectDetail(
                    useCreationStore.getState(),
                    projectId,
                    {
                        ...options,
                        explicitSeriesEpisodeId: createFlowShell?.embeddedEpisodeId,
                        shouldApply: () => gen === hydrateGenRef.current
                    }
                )
                return detail != null
            } catch (e: unknown) {
                if (isProjectMissingApiError(e)) {
                    await clearStaleCreateFlowProjectContext({
                        router: navigator,
                        route,
                        store: useCreationStore.getState()
                    })
                    return false
                }
                const err = e as { msg?: string; message?: string }
                message.error(err?.msg || err?.message || translate('components.supporting.hooks.use.global.setting.project.hydrate.9e2b70e1'))
                return false
            } finally {
                if (gen === hydrateGenRef.current) {
                    hydratingRef.current = false
                }
            }
        },
        [createFlowShell?.embeddedEpisodeId, navigator, translate]
    )

    return {
        hydratingRef,
        hydrateFromProjectApi
    }
}
