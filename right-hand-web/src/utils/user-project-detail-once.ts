import type {UserProjectRow} from '@/types/business-api';
import {userProjectDetail} from '@/utils/business-api';

const inflightByProjectId = new Map<number, Promise<UserProjectRow>>()
const settledByProjectId = new Map<number, { at: number; promise: Promise<UserProjectRow> }>()
const CACHE_MS = 5000

export function fetchUserProjectDetailOnce(
    projectId: number,
    options?: { force?: boolean }
): Promise<UserProjectRow> {
    const inflight = inflightByProjectId.get(projectId)
    if (inflight) return inflight

    if (!options?.force) {
        const hit = settledByProjectId.get(projectId)
        if (hit && Date.now() - hit.at < CACHE_MS) {
            return hit.promise
        }
        if (hit) settledByProjectId.delete(projectId)
    }

    const promise = userProjectDetail(projectId)
        .finally(() => {
            if (inflightByProjectId.get(projectId) === promise) {
                inflightByProjectId.delete(projectId)
                settledByProjectId.set(projectId, {at: Date.now(), promise})
            }
        })
    inflightByProjectId.set(projectId, promise)
    return promise
}

export function invalidateUserProjectDetailCache(projectId?: number): void {
    if (projectId == null) {
        inflightByProjectId.clear()
        settledByProjectId.clear()
        return
    }
    inflightByProjectId.delete(projectId)
    settledByProjectId.delete(projectId)
}
