import type {UserProjectType} from '@/types/business-api'
import type {RouteLikeLocation} from '@/types/route-like'
import {fetchUserProjectDetailOnce} from '@/utils/user-project-detail-once'

type CreationLike = {
    currentProjectId: number | null
    currentEpisodeId: number | null
    currentProjectType: UserProjectType | null
    setCurrentProjectType: (t: UserProjectType | null) => void
}

export function resolveProjectIdFromRouteAndStore(
    store: Pick<CreationLike, 'currentProjectId'>,
    route: RouteLikeLocation
): number | null {
    const routeProjectIdRaw = Number(route.query.projectId ?? route.query.id ?? route.query.workId)
    const routeProjectId = Number.isFinite(routeProjectIdRaw) && routeProjectIdRaw > 0 ? routeProjectIdRaw : null
    const storePid = Number(store.currentProjectId)
    const storeProjectId = Number.isFinite(storePid) && storePid > 0 ? storePid : null
    return routeProjectId ?? storeProjectId
}

function parseRouteEpisodeId(route: RouteLikeLocation): number | null {
    const raw = route.query.episodeId
    if (raw === undefined || raw === '') return null
    const n = Number(raw)
    return Number.isFinite(n) && n >= 0 ? n : null
}

export async function resolveStoryScriptSaveContext(
    store: CreationLike,
    route: RouteLikeLocation
): Promise<{ projectId: number; episodeId: number } | null> {
    const projectId = resolveProjectIdFromRouteAndStore(store, route)
    if (!projectId) return null

    const storePid = Number(store.currentProjectId)
    const storeMatchesProject =
        Number.isFinite(storePid) && storePid > 0 && storePid === projectId

    let projectType: UserProjectType | null = storeMatchesProject ? store.currentProjectType : null
    if (!projectType) {
        try {
            const detail = await fetchUserProjectDetailOnce(projectId)
            projectType = detail.projectType
            if (Number(store.currentProjectId) === projectId) {
                store.setCurrentProjectType(projectType)
            }
        } catch {
            return null
        }
    }

    if (projectType === 'movie') {
        return {projectId, episodeId: 0}
    }

    const routeEp = parseRouteEpisodeId(route)
    const storeEp =
        storeMatchesProject && store.currentEpisodeId != null && store.currentEpisodeId > 0
            ? store.currentEpisodeId
            : null
    const episodeId = routeEp != null && routeEp > 0 ? routeEp : storeEp
    if (episodeId == null || episodeId <= 0) return null

    return {projectId, episodeId}
}
