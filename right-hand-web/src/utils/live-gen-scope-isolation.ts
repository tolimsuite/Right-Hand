export function flatStep4LiveGenLooksActive(input: {
    isGeneratingStoryboard?: boolean
    isGeneratingStoryboardImageBatch?: boolean
    isGeneratingStoryboardVideo?: boolean
    storyboardScriptActiveTaskId?: number | null
    storyboardImageBatchActiveTaskId?: number | null
    storyboardImageBatchActiveImageTaskId?: number | null
    storyboardVideoBatchActivePromptTaskId?: number | null
    storyboardVideoBatchActiveVideoTaskId?: number | null
    storyboardPanelImageGenStatusByStoryboardId?: Record<string, string>
    storyboardPanelVideoGenStatusByStoryboardId?: Record<string, string>
    dubbingBatchGeneratingIndices?: number[]
}): boolean {
    if (input.isGeneratingStoryboard) return true
    if (input.isGeneratingStoryboardImageBatch) return true
    if (input.isGeneratingStoryboardVideo) return true
    const ids = [
        input.storyboardScriptActiveTaskId,
        input.storyboardImageBatchActiveTaskId,
        input.storyboardImageBatchActiveImageTaskId,
        input.storyboardVideoBatchActivePromptTaskId,
        input.storyboardVideoBatchActiveVideoTaskId
    ]
    if (ids.some((id) => Number(id) > 0)) return true
    if (
        Object.values(input.storyboardPanelImageGenStatusByStoryboardId || {}).some(
            (s) => s === 'generating'
        )
    ) {
        return true
    }
    if (
        Object.values(input.storyboardPanelVideoGenStatusByStoryboardId || {}).some(
            (s) => s === 'generating'
        )
    ) {
        return true
    }
    if ((input.dubbingBatchGeneratingIndices?.length ?? 0) > 0) return true
    return false
}

export function shouldClearOrphanStep4FlatLiveGen(input: {
    scopeHasLiveWork: boolean
    flatLooksActive: boolean
}): boolean {
    return !input.scopeHasLiveWork && input.flatLooksActive
}

function normalizePositiveId(raw: unknown): number | null {
    const n = Number(raw)
    return Number.isFinite(n) && n > 0 ? n : null
}

function normalizeEpisodeId(raw: unknown): number | null {
    if (raw === null || raw === undefined || raw === '') return null
    const n = Number(raw)
    return Number.isFinite(n) && n >= 0 ? n : null
}

export function resolveLiveGenScopeIdsPreferStore(input: {
    storeProjectId?: number | null
    routeProjectId?: number | null
    storeEpisodeId?: number | null
    routeEpisodeId?: number | null
}): { projectId: number | null; episodeId: number | null } {
    const storePid = normalizePositiveId(input.storeProjectId)
    const routePid = normalizePositiveId(input.routeProjectId)
    const projectId = storePid ?? routePid

    const storeEp = normalizeEpisodeId(input.storeEpisodeId)
    const routeEp = normalizeEpisodeId(input.routeEpisodeId)

    if (storePid != null && routePid != null && storePid !== routePid) {
        return {projectId: storePid, episodeId: storeEp}
    }

    if (
        storePid != null &&
        storeEp != null &&
        routeEp != null &&
        Number(storeEp) !== Number(routeEp)
    ) {
        return {projectId, episodeId: storeEp}
    }

    return {
        projectId,
        episodeId: storeEp ?? routeEp
    }
}

export function isLiveGenContextDiverged(input: {
    storeProjectId?: number | null
    routeProjectId?: number | null
    storeEpisodeId?: number | null
    routeEpisodeId?: number | null
}): boolean {
    const storePid = normalizePositiveId(input.storeProjectId)
    const routePid = normalizePositiveId(input.routeProjectId)
    if (storePid != null && routePid != null && storePid !== routePid) return true
    const storeEp = normalizeEpisodeId(input.storeEpisodeId)
    const routeEp = normalizeEpisodeId(input.routeEpisodeId)
    if (
        storePid != null &&
        (routePid == null || routePid === storePid) &&
        storeEp != null &&
        routeEp != null &&
        Number(storeEp) !== Number(routeEp)
    ) {
        return true
    }
    return false
}

export function projectIdFromLiveGenScopeKey(scopeKey: unknown): number | null {
    const raw = String(scopeKey ?? '').trim()
    if (!raw) return null
    const idx = raw.indexOf(':')
    const pid = Number(idx > 0 ? raw.slice(0, idx) : raw)
    return Number.isFinite(pid) && pid > 0 ? pid : null
}

export function canMigrateLegacyModalGenSession(input: {
    legacyRaw: string
    targetProjectId: number
    targetEpisodeId?: number | null
}): boolean {
    const targetPid = Number(input.targetProjectId)
    if (!Number.isFinite(targetPid) || targetPid <= 0) return false
    const raw = String(input.legacyRaw ?? '').trim()
    if (!raw) return false
    try {
        const parsed = JSON.parse(raw) as { scopeKey?: unknown; projectId?: unknown }
        const scopeKey = String(parsed?.scopeKey ?? '').trim()
        if (scopeKey) {
            const fromScope = projectIdFromLiveGenScopeKey(scopeKey)
            if (fromScope == null || fromScope !== targetPid) return false
            if (input.targetEpisodeId !== undefined) {
                const targetKey = `${targetPid}:${
                    input.targetEpisodeId == null ? 0 : Number(input.targetEpisodeId) || 0
                }`
                return modalGenSessionMatchesLiveGenScope(scopeKey, targetKey)
            }
            return true
        }
        const fromField = Number(parsed?.projectId)
        if (Number.isFinite(fromField) && fromField > 0) return fromField === targetPid
        return false
    } catch {
        return false
    }
}

export function modalGenSessionMatchesLiveGenScope(
    sessionScopeKey: unknown,
    currentScopeKey: string
): boolean {
    const sessionPid = projectIdFromLiveGenScopeKey(sessionScopeKey)
    const currentPid = projectIdFromLiveGenScopeKey(currentScopeKey)
    if (sessionPid == null || currentPid == null) return false
    if (sessionPid !== currentPid) return false
    const normalize = (k: string) => String(k || '').trim().replace(/:null$/, ':0')
    return normalize(String(sessionScopeKey)) === normalize(currentScopeKey)
}

function normalizeLiveGenScopeKey(scopeKey: unknown): string {
    return String(scopeKey || '')
        .trim()
        .replace(/:null$/, ':0')
}

export function buildModalFollowLockKey(
    liveGenScopeKey: string,
    editorScopeKey: string
): string {
    const live = normalizeLiveGenScopeKey(liveGenScopeKey)
    const editor = String(editorScopeKey || '').trim()
    if (!live || !editor) return ''
    return `${live}::${editor}`
}

export function clearModalFollowLocksNotMatchingLiveGenScope(
    locks: Set<string>,
    liveGenScopeKey: string
): number {
    const liveN = normalizeLiveGenScopeKey(liveGenScopeKey)
    if (!liveN) return 0
    let cleared = 0
    for (const key of [...locks]) {
        const idx = key.indexOf('::')
        if (idx <= 0) {
            locks.delete(key)
            cleared++
            continue
        }
        const lockLive = normalizeLiveGenScopeKey(key.slice(0, idx))
        if (lockLive !== liveN) {
            locks.delete(key)
            cleared++
        }
    }
    return cleared
}

export function shouldApplyModalTaskProgressToCanvas(input: {
    taskLiveGenScopeKey: string
    currentLiveGenScopeKey: string
    taskEditorScopeKey: string
    currentEditorScopeKey: string
    modalOpen?: boolean
}): boolean {
    if (input.modalOpen === false) return false
    const taskEditor = String(input.taskEditorScopeKey || '').trim()
    const currentEditor = String(input.currentEditorScopeKey || '').trim()
    if (!taskEditor || taskEditor !== currentEditor) return false
    return modalGenSessionMatchesLiveGenScope(
        input.taskLiveGenScopeKey,
        input.currentLiveGenScopeKey
    )
}
