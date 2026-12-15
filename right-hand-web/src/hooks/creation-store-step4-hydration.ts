import {scoreStep4PlusLiveGenBlob} from '@/hooks/creation-store-hydration-score'
import {
    type CreationStoreState,
    liveGenScopeKeyFromIds,
    type Step4PlusLiveGenSnapshot,
    type StoryboardDubbingGenTaskSnapshot,
    type StoryboardImageGenTaskSnapshot,
    type StoryboardVideoGenTaskSnapshot,
    useCreationStore
} from '@/stores/canvas/creation'
import type {RouteLikeLocation} from '@/types/route-like'
import {resolveFlowEpisodeIdFromRoute} from '@/utils/create-flow-project-context'
import {resolveLiveGenScopeIdsPreferStore} from '@/utils/live-gen-scope-isolation'
import {resolveProjectIdFromRouteAndStore} from '@/utils/story-script-save-context'
import {normalizeCountProgress} from '@/utils/task-sse-progress-text'

export function pickBestStep4PlusLiveGenScopeKey(
    store: ReturnType<typeof useCreationStore>,
    route: RouteLikeLocation
): string | null {
    const candidates = resolveCurrentStep4LiveGenScopeBlobs(store, route)

    let bestKey: string | null = null
    let bestScore = 0
    for (const {key, blob} of candidates) {
        const score = scoreStep4PlusLiveGenBlob(blob)
        if (score > bestScore) {
            bestScore = score
            bestKey = key
        }
    }
    return bestKey && bestScore > 0 ? bestKey : null
}

export function resolveLiveGenScopeKeyFromRoute(
    store: ReturnType<typeof useCreationStore>,
    route: RouteLikeLocation
): string {
    const routeProjectIdRaw = Number(route.query.projectId ?? route.query.id ?? route.query.workId)
    const routeProjectId =
        Number.isFinite(routeProjectIdRaw) && routeProjectIdRaw > 0 ? routeProjectIdRaw : null
    const routeEpisodeId = resolveFlowEpisodeIdFromRoute(route, store.currentProjectType)
    const picked = resolveLiveGenScopeIdsPreferStore({
        storeProjectId: store.currentProjectId,
        routeProjectId,
        storeEpisodeId: store.currentEpisodeId,
        routeEpisodeId
    })
    const projectId = picked.projectId ?? resolveProjectIdFromRouteAndStore(store, route)
    return liveGenScopeKeyFromIds(projectId, picked.episodeId)
}

export function step4ScopeKeyLegacyAliases(key: string): string[] {
    const keys = [key]
    const m = /^(\d+):(.+)$/.exec(String(key || '').trim())
    if (!m) return keys
    const pid = m[1]
    const ep = m[2]
    if (ep === 'null') keys.push(`${pid}:0`)
    if (ep === '0') keys.push(`${pid}:null`)
    return keys
}

export function resolveCurrentStep4LiveGenScopeBlobs(
    store: ReturnType<typeof useCreationStore>,
    route?: RouteLikeLocation | { query?: Record<string, unknown>; path?: string }
): Array<{ key: string; blob: Step4PlusLiveGenSnapshot }> {
    const primaryKey = route
        ? resolveLiveGenScopeKeyFromRoute(store, route as RouteLikeLocation)
        : store.step3GenVisualScopeKey()
    const map = store.step4PlusLiveGenByScope || {}
    const seen = new Set<string>()
    const result: Array<{ key: string; blob: Step4PlusLiveGenSnapshot }> = []
    for (const alias of step4ScopeKeyLegacyAliases(primaryKey)) {
        if (seen.has(alias)) continue
        seen.add(alias)
        const blob = map[alias]
        if (blob) result.push({key: alias, blob})
    }
    return result
}

export function resolveStep4LiveGenScopeCandidates(
    store: ReturnType<typeof useCreationStore>,
    route?: RouteLikeLocation
): Array<{ key: string; blob: Step4PlusLiveGenSnapshot }> {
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
            const blob = store.step4PlusLiveGenByScope[key]
            return blob ? {key, blob} : null
        })
        .filter((x): x is { key: string; blob: Step4PlusLiveGenSnapshot } => x != null)
}

export function findStoryboardImageGenTaskInScopes(
    store: ReturnType<typeof useCreationStore>,
    storyboardId: number,
    route?: RouteLikeLocation
): StoryboardImageGenTaskSnapshot | null {
    const sid = Number(storyboardId)
    if (!Number.isFinite(sid) || sid <= 0) return null
    for (const {blob} of resolveStep4LiveGenScopeCandidates(store, route)) {
        const hit = blob.storyboardImageGenTasksByStoryboardId?.[String(sid)]
        const tid = Number(hit?.taskId)
        if (Number.isFinite(tid) && tid > 0) {
            return {
                taskId: tid,
                sceneIdx: Number(hit?.sceneIdx) || 0,
                ...(hit?.kind ? {kind: hit.kind} : {}),
                ...(hit?.imageIdx != null && Number.isFinite(Number(hit.imageIdx))
                    ? {imageIdx: Number(hit.imageIdx)}
                    : {}),
                ...(String(hit?.message ?? '').trim() ? {message: String(hit?.message).trim()} : {}),
                ...(String(hit?.stepTitle ?? '').trim() ? {stepTitle: String(hit?.stepTitle).trim()} : {})
            }
        }
    }
    return store.getStoryboardImageGenTask(storyboardId)
}

export function clearStoryboardImageGenTaskInAllScopes(
    store: ReturnType<typeof useCreationStore>,
    storyboardId: number,
    route?: RouteLikeLocation
) {
    const sid = Number(storyboardId)
    if (!Number.isFinite(sid) || sid <= 0) return
    const keys = new Set<string>()
    keys.add(store.step3GenVisualScopeKey())
    for (const {key} of resolveStep4LiveGenScopeCandidates(store, route)) {
        keys.add(key)
    }
    for (const key of keys) {
        store.clearStoryboardImageGenTask(sid, key)
    }
}

export function normalizeStoryboardVideoGenTaskKind(
    raw: unknown
): StoryboardVideoGenTaskSnapshot['taskKind'] {
    const k = String(raw ?? '')
        .trim()
        .toLowerCase()
    if (k === 'multi') return 'multi'
    if (k === 'edge') return 'edge'
    if (k === 'grid') return 'grid'
    return 'i2v'
}

export type StoryboardVideoGenTaskScopeEntry = StoryboardVideoGenTaskSnapshot & {
    storyboardId: number
}

export function collectStoryboardVideoGenTaskEntriesInScopes(
    store: ReturnType<typeof useCreationStore>,
    route?: RouteLikeLocation
): StoryboardVideoGenTaskScopeEntry[] {
    const seen = new Set<number>()
    const entries: StoryboardVideoGenTaskScopeEntry[] = []
    for (const {blob} of resolveStep4LiveGenScopeCandidates(store, route)) {
        for (const [sidRaw, hit] of Object.entries(blob.storyboardVideoGenTasksByStoryboardId ?? {})) {
            const storyboardId = Number(sidRaw)
            const taskId = Number(hit?.taskId)
            if (!Number.isFinite(storyboardId) || storyboardId <= 0) continue
            if (!Number.isFinite(taskId) || taskId <= 0) continue
            if (seen.has(storyboardId)) continue
            seen.add(storyboardId)
            entries.push({
                storyboardId,
                taskId,
                sceneIdx: Number(hit?.sceneIdx) || 0,
                taskKind: normalizeStoryboardVideoGenTaskKind(hit?.taskKind),
                ...(String(hit?.message ?? '').trim() ? {message: String(hit?.message).trim()} : {}),
                ...(String(hit?.stepTitle ?? '').trim() ? {stepTitle: String(hit?.stepTitle).trim()} : {})
            })
        }
    }
    return entries
}

export function resolveStoryboardVideoGenEntriesByTaskId(
    store: ReturnType<typeof useCreationStore>,
    taskId: number,
    route?: RouteLikeLocation
): StoryboardVideoGenTaskScopeEntry[] {
    const tid = Number(taskId)
    if (!Number.isFinite(tid) || tid <= 0) return []
    return collectStoryboardVideoGenTaskEntriesInScopes(store, route).filter((e) => e.taskId === tid)
}

export function findStoryboardVideoGenTaskInScopes(
    store: ReturnType<typeof useCreationStore>,
    storyboardId: number,
    route?: RouteLikeLocation
): StoryboardVideoGenTaskSnapshot | null {
    const sid = Number(storyboardId)
    if (!Number.isFinite(sid) || sid <= 0) return null
    for (const {blob} of resolveStep4LiveGenScopeCandidates(store, route)) {
        const hit = blob.storyboardVideoGenTasksByStoryboardId?.[String(sid)]
        const tid = Number(hit?.taskId)
        if (Number.isFinite(tid) && tid > 0) {
            return {
                taskId: tid,
                sceneIdx: Number(hit?.sceneIdx) || 0,
                taskKind: normalizeStoryboardVideoGenTaskKind(hit?.taskKind),
                ...(String(hit?.message ?? '').trim() ? {message: String(hit?.message).trim()} : {}),
                ...(String(hit?.stepTitle ?? '').trim() ? {stepTitle: String(hit?.stepTitle).trim()} : {})
            }
        }
    }
    return store.getStoryboardVideoGenTask(storyboardId)
}

export function findStoryboardDubbingGenTaskInScopes(
    store: ReturnType<typeof useCreationStore>,
    storyboardId: number,
    route?: RouteLikeLocation
): StoryboardDubbingGenTaskSnapshot | null {
    const sid = Number(storyboardId)
    if (!Number.isFinite(sid) || sid <= 0) return null
    for (const {blob} of resolveStep4LiveGenScopeCandidates(store, route)) {
        const hit = blob.storyboardDubbingGenTasksByStoryboardId?.[String(sid)]
        if (!hit) continue
        const composeBatchId = String(hit.composeBatchId || '').trim()
        const audioRecordId = Number(hit.audioRecordId)
        const tid = Number(hit.taskId)
        const hasTask = Number.isFinite(tid) && tid > 0
        const hasCompose = !!composeBatchId && Number.isFinite(audioRecordId) && audioRecordId > 0
        if (!hasTask && !hasCompose) continue
        return {
            sceneIdx: Number(hit?.sceneIdx) || 0,
            ...(hasCompose ? {composeBatchId, audioRecordId} : {}),
            ...(hasTask ? {taskId: tid} : {}),
            ...(hit.lipSync != null ? {lipSync: Boolean(hit.lipSync)} : {}),
            ...(String(hit?.message ?? '').trim() ? {message: String(hit.message).trim()} : {}),
            ...(String(hit?.stepTitle ?? '').trim() ? {stepTitle: String(hit.stepTitle).trim()} : {})
        }
    }
    return store.getStoryboardDubbingGenTask(storyboardId)
}

function step4ScopeBlobHasStoryboardVideoPanelWork(blob: Step4PlusLiveGenSnapshot): boolean {
    const promptTid = Number(blob.storyboardVideoBatchActivePromptTaskId)
    const videoTid = Number(blob.storyboardVideoBatchActiveVideoTaskId)
    const modalStoryboardIds = new Set(Object.keys(blob.storyboardVideoGenTasksByStoryboardId || {}))
    const modalTaskIds = new Set(
        Object.values(blob.storyboardVideoGenTasksByStoryboardId || {})
            .map((task) => Number(task?.taskId))
            .filter((taskId) => Number.isFinite(taskId) && taskId > 0)
    )
    const hasBatchPanelGenerating = Object.entries(
        blob.storyboardPanelVideoGenStatusByStoryboardId || {}
    ).some(
        ([storyboardId, status]) => status === 'generating' && !modalStoryboardIds.has(storyboardId)
    )
    const ongoingBatch =
        (Number.isFinite(promptTid) && promptTid > 0) ||
        (Number.isFinite(videoTid) && videoTid > 0 && !modalTaskIds.has(videoTid)) ||
        hasBatchPanelGenerating
    if (ongoingBatch) return true
    if ((blob.storyboardVideoBatchTargetStoryboardIds?.length ?? 0) > 0) return true
    if (Object.keys(blob.storyboardPanelVideoGenErrorByStoryboardId || {}).length > 0) return true
    return Object.values(blob.storyboardPanelVideoGenStatusByStoryboardId || {}).some(
        (s) => s === 'failed'
    )
}

function shallowStringRecordEqual(a: Record<string, string>, b: Record<string, string>): boolean {
    const keysA = Object.keys(a)
    const keysB = Object.keys(b)
    if (keysA.length !== keysB.length) return false
    return keysA.every((k) => a[k] === b[k])
}

function countProgressEqual(
    a: {
        completed?: number;
        total?: number;
        eta?: { displayProgress?: number; estimatedFinishAtP50?: number; estimatedFinishAtP90?: number }
    },
    b: {
        completed?: number;
        total?: number;
        eta?: { displayProgress?: number; estimatedFinishAtP50?: number; estimatedFinishAtP90?: number }
    }
): boolean {
    return (
        Number(a?.completed ?? 0) === Number(b?.completed ?? 0) &&
        Number(a?.total ?? 0) === Number(b?.total ?? 0) &&
        Number(a?.eta?.displayProgress ?? 0) === Number(b?.eta?.displayProgress ?? 0) &&
        Number(a?.eta?.estimatedFinishAtP50 ?? 0) === Number(b?.eta?.estimatedFinishAtP50 ?? 0) &&
        Number(a?.eta?.estimatedFinishAtP90 ?? 0) === Number(b?.eta?.estimatedFinishAtP90 ?? 0)
    )
}

function numberArrayEqual(a: number[], b: number[]): boolean {
    if (a.length !== b.length) return false
    return a.every((v, i) => v === b[i])
}

export function hydrateStoryboardVideoLiveGenFromScopes(
    store: ReturnType<typeof useCreationStore>,
    route?: RouteLikeLocation
): void {
    const candidates = resolveCurrentStep4LiveGenScopeBlobs(store, route).filter(({blob}) =>
        step4ScopeBlobHasStoryboardVideoPanelWork(blob)
    )
    if (!candidates.length) {
        if (
            store.isGeneratingStoryboardVideo ||
            Number(store.storyboardVideoBatchActivePromptTaskId) > 0 ||
            Number(store.storyboardVideoBatchActiveVideoTaskId) > 0 ||
            Object.values(store.storyboardPanelVideoGenStatusByStoryboardId || {}).some(
                (s) => s === 'generating'
            )
        ) {
            const nextStatus: Record<string, import('@/stores/canvas/creation').SceneGenerationStatus> = {}
            const nextErrors: Record<string, string> = {}
            for (const [k, v] of Object.entries(
                store.storyboardPanelVideoGenStatusByStoryboardId || {}
            )) {
                if (v === 'failed') nextStatus[k] = v
            }
            for (const [k, v] of Object.entries(store.storyboardPanelVideoGenErrorByStoryboardId || {})) {
                const text = String(v ?? '').trim()
                if (text) nextErrors[k] = text
            }
            useCreationStore.setState({
                isGeneratingStoryboardVideo: false,
                storyboardVideoBatchActivePromptTaskId: null,
                storyboardVideoBatchActiveVideoTaskId: null,
                storyboardVideoBatchTargetStoryboardIds: [],
                storyboardVideoBatchProgress: normalizeCountProgress({
                    completed: 0,
                    total: 0,
                    message: '',
                    stepTitle: ''
                }),
                storyboardPanelVideoGenStatusByStoryboardId: nextStatus,
                storyboardPanelVideoGenErrorByStoryboardId: nextErrors
            })
        }
        return
    }

    const genStatus: Record<string, import('@/stores/canvas/creation').SceneGenerationStatus> = {}
    const genErrors: Record<string, string> = {}
    let batchTargets: number[] = []
    let isGenerating = false
    let promptTaskId: number | null = null
    let videoTaskId: number | null = null
    let progress = normalizeCountProgress({
        completed: 0,
        total: 0,
        message: '',
        stepTitle: ''
    })

    for (const {blob} of candidates) {
        const modalStoryboardIds = new Set(
            Object.keys(blob.storyboardVideoGenTasksByStoryboardId || {})
        )
        const modalTaskIds = new Set(
            Object.values(blob.storyboardVideoGenTasksByStoryboardId || {})
                .map((task) => Number(task?.taskId))
                .filter((taskId) => Number.isFinite(taskId) && taskId > 0)
        )
        for (const [storyboardId, status] of Object.entries(
            blob.storyboardPanelVideoGenStatusByStoryboardId || {}
        )) {
            if (status === 'generating' && modalStoryboardIds.has(storyboardId)) continue
            genStatus[storyboardId] = status
        }
        Object.assign(genErrors, blob.storyboardPanelVideoGenErrorByStoryboardId || {})
        if (blob.storyboardVideoBatchTargetStoryboardIds?.length) {
            batchTargets = blob.storyboardVideoBatchTargetStoryboardIds
                .map((id) => Number(id))
                .filter((id) => Number.isFinite(id) && id > 0)
        }
        if (
            blob.isGeneratingStoryboardVideo &&
            ((blob.storyboardVideoBatchTargetStoryboardIds?.length ?? 0) > 0 ||
                (Number.isFinite(Number(blob.storyboardVideoBatchActivePromptTaskId)) &&
                    Number(blob.storyboardVideoBatchActivePromptTaskId) > 0) ||
                (Number.isFinite(Number(blob.storyboardVideoBatchActiveVideoTaskId)) &&
                    Number(blob.storyboardVideoBatchActiveVideoTaskId) > 0 &&
                    !modalTaskIds.has(Number(blob.storyboardVideoBatchActiveVideoTaskId))) ||
                Object.entries(blob.storyboardPanelVideoGenStatusByStoryboardId || {}).some(
                    ([storyboardId, status]) =>
                        status === 'generating' && !modalStoryboardIds.has(storyboardId)
                ))
        ) {
            isGenerating = true
        }
        const pt = Number(blob.storyboardVideoBatchActivePromptTaskId)
        if (Number.isFinite(pt) && pt > 0) promptTaskId = pt
        const vt = Number(blob.storyboardVideoBatchActiveVideoTaskId)
        if (Number.isFinite(vt) && vt > 0 && !modalTaskIds.has(vt)) videoTaskId = vt
        const total = Number(blob.storyboardVideoBatchProgress?.total || 0)
        if (total > Number(progress.total || 0)) {
            progress = normalizeCountProgress({
                completed: Number(blob.storyboardVideoBatchProgress?.completed || 0),
                total,
                message: String(blob.storyboardVideoBatchProgress?.message ?? ''),
                stepTitle: String(blob.storyboardVideoBatchProgress?.stepTitle ?? ''),
                successCount: blob.storyboardVideoBatchProgress?.successCount,
                failCount: blob.storyboardVideoBatchProgress?.failCount,
                progressText: blob.storyboardVideoBatchProgress?.progressText,
                eta: blob.storyboardVideoBatchProgress?.eta
            })
        }
    }

    const patch: Partial<CreationStoreState> = {}
    if (store.isGeneratingStoryboardVideo !== isGenerating) {
        patch.isGeneratingStoryboardVideo = isGenerating
    }
    if (
        !shallowStringRecordEqual(
            store.storyboardPanelVideoGenStatusByStoryboardId as Record<string, string>,
            genStatus as Record<string, string>
        )
    ) {
        patch.storyboardPanelVideoGenStatusByStoryboardId = genStatus
    }
    if (!shallowStringRecordEqual(store.storyboardPanelVideoGenErrorByStoryboardId, genErrors)) {
        patch.storyboardPanelVideoGenErrorByStoryboardId = genErrors
    }
    if (!numberArrayEqual(store.storyboardVideoBatchTargetStoryboardIds, batchTargets)) {
        patch.storyboardVideoBatchTargetStoryboardIds = batchTargets
    }
    if (store.storyboardVideoBatchActivePromptTaskId !== promptTaskId) {
        patch.storyboardVideoBatchActivePromptTaskId = promptTaskId
    }
    if (store.storyboardVideoBatchActiveVideoTaskId !== videoTaskId) {
        patch.storyboardVideoBatchActiveVideoTaskId = videoTaskId
    }
    if (!countProgressEqual(store.storyboardVideoBatchProgress, progress)) {
        patch.storyboardVideoBatchProgress = progress
    }
    if (Object.keys(patch).length > 0) {
        useCreationStore.setState(patch)
    }
}
