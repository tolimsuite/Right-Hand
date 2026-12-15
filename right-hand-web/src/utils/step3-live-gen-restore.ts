import type {RouteLikeLocation} from '@/types/route-like'
import {fetchUserTaskDetailOnce, isTerminalTaskStatus} from '@/hooks/use-task-sse-follow'
import {resolveCurrentStep3GenVisualScopeBlobs} from '@/hooks/use-creation-store-hydration'
import type {Step3GenVisualScopeMaps, useCreationStore} from '@/stores/canvas/creation'

type CreationStore = ReturnType<typeof useCreationStore>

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

export function isStep3FlowStepGenerating(
    store: CreationStore,
    route?: RouteLikeLocation
): boolean {
    if (store.isExtractingAssets) return true
    if (store.isGeneratingStep3Visual) return true
    for (const {blob} of resolveCurrentStep3GenVisualScopeBlobs(store, route)) {
        if (step3ScopeBlobHasLiveWork(blob)) return true
    }
    return false
}

function clearGeneratingFromScopeMap<T extends Record<string | number, string>>(
    m?: T
): T | null {
    if (!m || typeof m !== 'object') return null
    const next = {...m} as T
    let changed = false
    for (const [k, s] of Object.entries(next)) {
        if (s !== 'generating') continue
        next[k as keyof T] = 'idle' as T[keyof T]
        changed = true
    }
    return changed ? next : null
}

export function reconcileStep3ScopeBlobsWithFlatStore(
    store: CreationStore,
    route?: RouteLikeLocation
): void {
    const flatHasGenerating =
        Object.values(store.sceneGenerationStatus).some((s) => s === 'generating') ||
        Object.values(store.characterFormGenerationStatus).some((s) => s === 'generating') ||
        Object.values(store.propFormGenerationStatus).some((s) => s === 'generating')

    store.syncStep3GenVisualToCurrentScope()
    if (flatHasGenerating) return

    for (const {key, blob} of resolveCurrentStep3GenVisualScopeBlobs(store, route)) {
        const scene = clearGeneratingFromScopeMap(blob.scene)
        const character = clearGeneratingFromScopeMap(blob.character)
        const prop = clearGeneratingFromScopeMap(blob.prop)
        if (!scene && !character && !prop) continue
        store.writeStep3GenVisualScopeKey(key, {
            scene: scene ?? blob.scene ?? {},
            character: character ?? blob.character ?? {},
            prop: prop ?? blob.prop ?? {},
            modalSseTasks: blob.modalSseTasks
        })
    }
}

export async function settleStep3FlowLoadingState(
    store: CreationStore,
    route?: RouteLikeLocation
): Promise<void> {
    await purgeTerminalStep3ModalSseTasks(store, route)
    reconcileStep3ScopeBlobsWithFlatStore(store, route)
    store.refreshStep3VisualGeneratingFlag()
}

export async function purgeTerminalStep3ModalSseTasks(
    store: CreationStore,
    route?: RouteLikeLocation
): Promise<void> {
    const candidates = resolveCurrentStep3GenVisualScopeBlobs(store, route)
    for (const {key, blob} of candidates) {
        const tasks = blob.modalSseTasks || {}
        const scopes = Object.keys(tasks)
        if (!scopes.length) continue

        for (const scope of scopes) {
            const snap = tasks[scope]
            const tid = Number(snap?.taskId)
            if (!Number.isFinite(tid) || tid <= 0) {
                store.clearSceneModalSseTask(scope, key)
                continue
            }
            try {
                const detail = await fetchUserTaskDetailOnce(tid)
                if (!detail || isTerminalTaskStatus(detail.status)) {
                    store.clearSceneModalSseTask(scope, key)
                }
            } catch {
            }
        }
    }
    store.refreshStep3VisualGeneratingFlag()
}
