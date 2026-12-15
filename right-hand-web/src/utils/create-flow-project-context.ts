import type {RouteLikeLocation, RouteLikeNavigator} from '@/types/route-like'
import type {AgentListRequest, UserProjectType} from '@/types/business-api'
import type {useCreationStore} from '@/stores/canvas/creation'
import {fetchCreationStepStatusOnce} from '@/utils/creation-step-status-once'
import {includesLocalizedText} from '@/utils/localized-text-match'
import {
    CREATE_FLOW_STEP_ORDER,
    CREATE_SERIES_EPISODE_LIST_PATH,
    creationStepToRoutePath,
    isCreateFlowEmbeddedLibraryPanel,
    withCreateFlowFromQuery
} from '@/utils/create-flow-routes'

type CreationStore = ReturnType<typeof useCreationStore>

export function resolveActiveFlowProjectId(
    store: Pick<CreationStore, 'currentProjectId'>,
    route: RouteLikeLocation
): number | null {
    const storePid = Number(store.currentProjectId)
    if (Number.isFinite(storePid) && storePid > 0) return storePid
    const routePid = Number(route.query.projectId ?? route.query.id ?? route.query.workId)
    if (Number.isFinite(routePid) && routePid > 0) return routePid
    return null
}

export function isProjectMissingApiError(err: unknown): boolean {
    const msg = String(
        (err as { msg?: string; message?: string })?.msg ??
        (err as { message?: string })?.message ??
        ''
    ).trim()
    if (!msg) return false
    return (
        includesLocalizedText(msg, 'components.shared.0263f800') ||
        includesLocalizedText(msg, 'components.shared.c72d665c') ||
        includesLocalizedText(msg, 'components.shared.341ea0df')
    )
}

export function shouldSkipFlowProjectScopedApis(route: RouteLikeLocation): boolean {
    return isCreateFlowEmbeddedLibraryPanel(route.query)
}

export function resolveFlowEpisodeIdFromRoute(
    route: RouteLikeLocation,
    projectType: UserProjectType | null | undefined
): number | null {
    if (projectType === 'movie') return 0
    const raw = route.query.episodeId
    if (raw === undefined || raw === '') return null
    const n = Number(Array.isArray(raw) ? raw[0] : raw)
    return Number.isFinite(n) && n >= 0 ? n : null
}

export function buildOpenProjectFlowQuery(
    projectId: number,
    options: {
        embedded: boolean
        projectType: UserProjectType | null | undefined
        episodeId?: number | null
    }
): Record<string, string> {
    const base: Record<string, string> = {
        projectId: String(projectId),
        id: String(projectId)
    }
    if (
        options.projectType === 'series' &&
        options.episodeId != null &&
        Number(options.episodeId) > 0
    ) {
        base.episodeId = String(options.episodeId)
    }
    return withCreateFlowFromQuery(base, options.embedded)
}

export async function resolveCreateFlowEntryPath(
    projectId: number,
    projectType: UserProjectType | null | undefined
): Promise<string> {
    if (projectType === 'series') {
        return CREATE_SERIES_EPISODE_LIST_PATH
    }
    try {
        const status = await fetchCreationStepStatusOnce({projectId, episodeId: 0})
        const stepNumber = Number(status?.currentStep)
        const stepIndex = Number.isFinite(stepNumber)
            ? Math.min(Math.max(Math.floor(stepNumber) - 1, 0), CREATE_FLOW_STEP_ORDER.length - 1)
            : 1
        const stepKey = CREATE_FLOW_STEP_ORDER[stepIndex] ?? 'story-script'
        return creationStepToRoutePath(stepKey)
    } catch {
        return creationStepToRoutePath('story-script')
    }
}

export function buildAgentListScopeParams(
    store: Pick<CreationStore, 'currentProjectId' | 'currentEpisodeId' | 'currentProjectType'>
): Pick<AgentListRequest, 'projectId' | 'episodeId'> {
    const projectId = Number(store.currentProjectId)
    if (!Number.isFinite(projectId) || projectId <= 0) return {}

    const out: Pick<AgentListRequest, 'projectId' | 'episodeId'> = {projectId}

    if (store.currentProjectType === 'movie') {
        out.episodeId = 0
        return out
    }

    const episodeId = Number(store.currentEpisodeId)
    if (Number.isFinite(episodeId) && episodeId >= 0) {
        out.episodeId = episodeId
    }

    return out
}

export function buildFlowStepRequestParams(options: {
    projectId: number
    projectType: UserProjectType | null | undefined
    storeEpisodeId: number | null | undefined
    routeEpisodeId: number | null
}): { projectId: number; episodeId?: number } | null {
    const {projectId, projectType, storeEpisodeId, routeEpisodeId} = options
    if (projectType === 'movie') {
        return {projectId, episodeId: 0}
    }
    if (projectType === 'series') {
        const e =
            storeEpisodeId != null && storeEpisodeId > 0
                ? storeEpisodeId
                : routeEpisodeId != null && routeEpisodeId > 0
                    ? routeEpisodeId
                    : null
        if (e == null) return null
        return {projectId, episodeId: e}
    }
    const e = storeEpisodeId ?? routeEpisodeId
    if (e != null && e >= 0) return {projectId, episodeId: e}
    return {projectId}
}

const FLOW_PROJECT_QUERY_KEYS = new Set([
    'projectId',
    'id',
    'workId',
    'episodeId',
    'stepInitAdvance'
])

export async function clearStaleCreateFlowProjectContext(options: {
    router: RouteLikeNavigator
    route: RouteLikeLocation
    store: CreationStore
    keepEmbeddedPanel?: boolean
}): Promise<void> {
    const {router, route, store, keepEmbeddedPanel = true} = options
    store.setCurrentProjectContext({projectId: null, episodeId: null})

    const nextQuery: Record<string, string> = {}
    for (const [key, value] of Object.entries(route.query)) {
        if (value == null) continue
        if (FLOW_PROJECT_QUERY_KEYS.has(key)) continue
        if (!keepEmbeddedPanel && key === 'panel') continue
        nextQuery[key] = Array.isArray(value) ? String(value[0] ?? '') : String(value)
    }

    const currentQuery: Record<string, string> = {}
    for (const [key, value] of Object.entries(route.query)) {
        if (value == null) continue
        currentQuery[key] = Array.isArray(value) ? String(value[0] ?? '') : String(value)
    }

    const unchanged =
        Object.keys(nextQuery).length === Object.keys(currentQuery).length &&
        Object.keys(nextQuery).every((k) => nextQuery[k] === currentQuery[k])
    if (unchanged) return

    await router.replace({path: route.path, query: nextQuery})
}

export function isDeletedFlowProject(
    deletedProjectId: number,
    store: Pick<CreationStore, 'currentProjectId'>,
    route: RouteLikeLocation
): boolean {
    const active = resolveActiveFlowProjectId(store, route)
    return active != null && active === deletedProjectId
}
