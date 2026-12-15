import {
    liveGenScopeKeyFromIds,
    type SceneModalSseTaskSnapshot,
    type Step3GenVisualScopeMaps,
    useCreationStore
} from '@/stores/canvas/creation'
import type {RouteLikeLocation} from '@/types/route-like'
import {resolveFlowEpisodeIdFromRoute} from '@/utils/create-flow-project-context'
import {
    flatStep4LiveGenLooksActive,
    isLiveGenContextDiverged,
    shouldClearOrphanStep4FlatLiveGen
} from '@/utils/live-gen-scope-isolation'
import {
    hydrateStoryboardVideoLiveGenFromScopes,
    pickBestStep4PlusLiveGenScopeKey,
    resolveLiveGenScopeKeyFromRoute,
    step4ScopeKeyLegacyAliases
} from '@/hooks/creation-store-step4-hydration'

export function applyCreationStoreScopeLiveGenFromRoute(
    store: ReturnType<typeof useCreationStore>,
    route: RouteLikeLocation
): void {
    syncProjectContextFromRouteIfNeeded(store, route)
    const live = useCreationStore.getState()
    const primaryKey = resolveLiveGenScopeKeyFromRoute(live, route)
    const bestKey = pickBestStep4PlusLiveGenScopeKey(live, route)
    if (bestKey) {
        live.restoreStep4PlusLiveGenForScopeKey(bestKey)
    } else if (
        shouldClearOrphanStep4FlatLiveGen({
            scopeHasLiveWork: false,
            flatLooksActive: flatStep4LiveGenLooksActive(live)
        })
    ) {
        live.restoreStep4PlusLiveGenForScopeKey(primaryKey)
    }
    hydrateStoryboardVideoLiveGenFromScopes(useCreationStore.getState(), route)
}

export function resolveStep3GenVisualScopeCandidates(
    store: ReturnType<typeof useCreationStore>,
    route?: RouteLikeLocation
): Array<{ key: string; blob: Step3GenVisualScopeMaps }> {
    const keys: string[] = []
    const add = (k: string) => {
        for (const alias of step4ScopeKeyLegacyAliases(String(k || '').trim())) {
            if (alias && !keys.includes(alias)) keys.push(alias)
        }
    }
    add(store.step3GenVisualScopeKey())
    if (route) add(resolveLiveGenScopeKeyFromRoute(store, route))
    if (store.currentProjectId != null) {
        add(liveGenScopeKeyFromIds(store.currentProjectId, store.currentEpisodeId))
    }
    return keys
        .map((key) => {
            const blob = store.step3GenVisualByScope[key]
            return blob ? {key, blob} : null
        })
        .filter((x): x is { key: string; blob: Step3GenVisualScopeMaps } => x != null)
}

export function resolveCurrentStep3GenVisualScopeBlobs(
    store: ReturnType<typeof useCreationStore>,
    route?: RouteLikeLocation
): Array<{ key: string; blob: Step3GenVisualScopeMaps }> {
    const primaryKey = route
        ? resolveLiveGenScopeKeyFromRoute(store, route)
        : store.step3GenVisualScopeKey()
    const map = store.step3GenVisualByScope || {}
    const seen = new Set<string>()
    const result: Array<{ key: string; blob: Step3GenVisualScopeMaps }> = []
    for (const alias of step4ScopeKeyLegacyAliases(primaryKey)) {
        if (seen.has(alias)) continue
        seen.add(alias)
        const blob = map[alias]
        if (blob) result.push({key: alias, blob})
    }
    return result
}

function step3ScopeBlobHasLiveWork(blob: Step3GenVisualScopeMaps): boolean {
    const hasGenerating = (m?: Record<string | number, string>) =>
        Object.values(m || {}).some((s) => s === 'generating')
    return (
        hasGenerating(blob.scene) ||
        hasGenerating(blob.character) ||
        hasGenerating(blob.prop) ||
        Object.keys(blob.modalSseTasks || {}).length > 0
    )
}

export function findSceneModalSseTaskInScopes(
    store: ReturnType<typeof useCreationStore>,
    editorScopeKey: string,
    route?: RouteLikeLocation
): SceneModalSseTaskSnapshot | null {
    const scope = String(editorScopeKey || '').trim()
    if (!scope) return null
    for (const {blob} of resolveStep3GenVisualScopeCandidates(store, route)) {
        const hit = blob.modalSseTasks?.[scope]
        const tid = Number(hit?.taskId)
        if (hit && Number.isFinite(tid) && tid > 0) {
            return hit
        }
    }
    return store.findSceneModalSseTaskAcrossScopes(scope)
}

export function applyStep3GenVisualFromRoute(
    store: ReturnType<typeof useCreationStore>,
    route: RouteLikeLocation
): void {
    syncProjectContextFromRouteIfNeeded(store, route)
    const live = useCreationStore.getState()
    const fallbackKey = resolveLiveGenScopeKeyFromRoute(live, route)
    const candidates = resolveCurrentStep3GenVisualScopeBlobs(live, route)
    const preferredKey =
        candidates.find(({blob}) => step3ScopeBlobHasLiveWork(blob))?.key ??
        candidates[0]?.key ??
        fallbackKey
    live.applyStep3GenVisualFromScopeKey(preferredKey)
    live.refreshStep3VisualGeneratingFlag()
}

function syncProjectContextFromRouteIfNeeded(
    store: ReturnType<typeof useCreationStore>,
    route: RouteLikeLocation
): void {
    const routeProjectIdRaw = Number(route.query.projectId ?? route.query.id ?? route.query.workId)
    const routeProjectId =
        Number.isFinite(routeProjectIdRaw) && routeProjectIdRaw > 0 ? routeProjectIdRaw : null
    const pt = store.currentProjectType
    const routeEpisodeId = resolveFlowEpisodeIdFromRoute(route, pt)
    if (
        isLiveGenContextDiverged({
            storeProjectId: store.currentProjectId,
            routeProjectId,
            storeEpisodeId: store.currentEpisodeId,
            routeEpisodeId
        })
    ) {
        return
    }
    const payload: { projectId?: number; episodeId?: number | null } = {}
    if (routeProjectId) payload.projectId = routeProjectId
    if (pt === 'movie') {
        payload.episodeId = 0
    } else if (routeEpisodeId != null && routeEpisodeId > 0) {
        payload.episodeId = routeEpisodeId
    } else if (
        routeProjectId != null &&
        routeProjectId !== store.currentProjectId &&
        pt === 'series'
    ) {
        payload.episodeId = null
    }
    if (payload.projectId !== undefined || payload.episodeId !== undefined) {
        store.setCurrentProjectContext(payload)
    }
}

export async function waitForCreationStoreHydrated(
    store: ReturnType<typeof useCreationStore>,
    route?: RouteLikeLocation
): Promise<void> {
    if (store.isHydrated) return

    await new Promise<void>((resolve) => {
        let settled = false
        let unsubscribe: (() => void) | null = null
        const finish = () => {
            if (settled) return
            settled = true
            unsubscribe?.()
            resolve()
        }

        unsubscribe = useCreationStore.subscribe((state) => {
            if (state.isHydrated) finish()
        })
        if (useCreationStore.getState().isHydrated) {
            finish()
            return
        }

        setTimeout(() => {
            if (settled) return
            const live = useCreationStore.getState()
            if (live.isHydrated) {
                finish()
                return
            }
            if (route) {
                applyCreationStoreScopeLiveGenFromRoute(live, route)
                applyStep3GenVisualFromRoute(live, route)
            }
            useCreationStore.getState().finalizeClientHydration()
            finish()
        }, 0)
    })
}
