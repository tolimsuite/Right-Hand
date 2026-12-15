import {resolveCurrentStep4LiveGenScopeBlobs} from '@/hooks/use-creation-store-hydration'
import type {useCreationStore} from '@/stores/canvas/creation'
import {modalGenSessionScopeFromStore} from '@/utils/modal-gen-session-scope'
import {
    isStoryboardDubbingModalUserDismissed,
    readStoryboardDubbingModalGenSession
} from '@/utils/storyboard-dubbing-modal-gen-session'
import {isModalImageGenSessionActive} from '@/utils/storyboard-image-modal-gen-session'
import {step4ScopeBlobHasVideoBatchGenWork} from '@/utils/storyboard-list-bootstrap'

type CreationStore = ReturnType<typeof useCreationStore>

function scopeKeysMatch(currentKey: string, sessionKey: string): boolean {
    const current = String(currentKey || '').trim()
    const session = String(sessionKey || '').trim()
    if (!current || !session) return false
    if (current === session) return true
    const normalize = (k: string) => k.replace(/:null$/, ':0').replace(/:0$/, ':0')
    return normalize(current) === normalize(session)
}

function isCurrentScopeDubbingModalSessionActive(store: CreationStore): boolean {
    if (!(typeof window !== 'undefined')) return false
    const sessionScope = modalGenSessionScopeFromStore(store)
    const session = readStoryboardDubbingModalGenSession(sessionScope)
    if (!session) return false
    if (isStoryboardDubbingModalUserDismissed(session.storyboardId, sessionScope)) return false
    const sessionKey = String(session.scopeKey || '').trim()
    if (!sessionKey) return false
    return scopeKeysMatch(store.step3GenVisualScopeKey(), sessionKey)
}

export function hasStoryboardPanelImageGenerating(store: CreationStore): boolean {
    return Object.values(store.storyboardPanelImageGenStatusByStoryboardId).some(
        (status) => status === 'generating'
    )
}

export function hasPersistedStoryboardModalImageGenTask(
    store: CreationStore,
    route?: { query?: Record<string, unknown>; path?: string }
): boolean {
    for (const {blob} of resolveCurrentStep4LiveGenScopeBlobs(store, route)) {
        const tasks = blob.storyboardImageGenTasksByStoryboardId
        if (tasks && Object.keys(tasks).length > 0) return true
    }
    return false
}

export function hasPersistedStoryboardModalVideoGenTask(
    store: CreationStore,
    route?: { query?: Record<string, unknown>; path?: string }
): boolean {
    for (const {blob} of resolveCurrentStep4LiveGenScopeBlobs(store, route)) {
        const tasks = blob.storyboardVideoGenTasksByStoryboardId
        if (tasks && Object.keys(tasks).length > 0) return true
    }
    return false
}

export function hasPersistedStoryboardScriptBatchTask(
    store: CreationStore,
    route?: { query?: Record<string, unknown>; path?: string }
): boolean {
    if (store.isGeneratingStoryboard) return true
    for (const {blob} of resolveCurrentStep4LiveGenScopeBlobs(store, route)) {
        if (blob.isGeneratingStoryboard) return true
    }
    return false
}

export function isStoryboardScriptFlowStepGenerating(
    store: CreationStore,
    route?: { query?: Record<string, unknown>; path?: string }
): boolean {
    if (hasPersistedStoryboardScriptBatchTask(store, route)) return true
    if (store.isGeneratingStoryboardImageBatch) return true
    if (hasStoryboardPanelImageGenerating(store)) return true
    if (hasPersistedStoryboardModalImageGenTask(store, route)) return true
    if (
        (typeof window !== 'undefined') &&
        isModalImageGenSessionActive(undefined, modalGenSessionScopeFromStore(store))
    ) {
        return true
    }
    return false
}

export function hasPersistedStoryboardDubbingModalGenTask(
    store: CreationStore,
    route?: { query?: Record<string, unknown>; path?: string }
): boolean {
    for (const {blob} of resolveCurrentStep4LiveGenScopeBlobs(store, route)) {
        const tasks = blob.storyboardDubbingGenTasksByStoryboardId
        if (tasks && Object.keys(tasks).length > 0) return true
    }
    return false
}

export function isStoryboardScriptBatchSyncGenerating(
    store: CreationStore,
    route?: { query?: Record<string, unknown>; path?: string }
): boolean {
    return hasPersistedStoryboardScriptBatchTask(store, route)
}

export function isStoryboardVideoFlowStepGenerating(
    store: CreationStore,
    route?: { query?: Record<string, unknown>; path?: string }
): boolean {
    if (isStoryboardScriptBatchSyncGenerating(store, route)) return true
    if (hasPersistedStoryboardModalVideoGenTask(store, route)) return true
    if (store.isGeneratingStoryboardVideo) return true
    if (store.storyboardVideoBatchActivePromptTaskId != null) return true
    if (store.storyboardVideoBatchActiveVideoTaskId != null) return true
    if (
        Object.values(store.storyboardPanelVideoGenStatusByStoryboardId).some(
            (status) => status === 'generating'
        )
    ) {
        return true
    }
    for (const {blob} of resolveCurrentStep4LiveGenScopeBlobs(store, route)) {
        if (step4ScopeBlobHasVideoBatchGenWork(blob)) return true
    }
    return false
}

export function isDubbingFlowStepGenerating(
    store: CreationStore,
    route?: { query?: Record<string, unknown>; path?: string }
): boolean {
    if (isStoryboardScriptBatchSyncGenerating(store, route)) return true
    if ((store.dubbingBatchGeneratingIndices?.length ?? 0) > 0) return true
    if (hasPersistedStoryboardDubbingModalGenTask(store, route)) return true
    if (isCurrentScopeDubbingModalSessionActive(store)) return true
    return false
}
