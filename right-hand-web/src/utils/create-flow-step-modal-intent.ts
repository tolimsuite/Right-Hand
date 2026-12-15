import {skipsStoryboardImageGeneration} from '@/utils/creation-mode-ui-rules'

export type CreateFlowStepModalKind =
    | 'storyboard-image'
    | 'storyboard-video'
    | 'storyboard-dubbing'

export type CreateFlowStepModalIntent = {
    kind: CreateFlowStepModalKind
    panelIndex: number
    token: number
}

type CreateFlowStepModalIntentListener = (intent: CreateFlowStepModalIntent | null) => void

let currentIntent: CreateFlowStepModalIntent | null = null

const listeners = new Set<CreateFlowStepModalIntentListener>()

let tokenSeq = 0

function setIntent(next: CreateFlowStepModalIntent | null): void {
    currentIntent = next
    for (const listener of [...listeners]) {
        listener(next)
    }
}

export function subscribeCreateFlowStepModalIntent(
    listener: CreateFlowStepModalIntentListener
): () => void {
    listeners.add(listener)
    return () => {
        listeners.delete(listener)
    }
}

export function requestCreateFlowStepModal(
    kind: CreateFlowStepModalKind,
    panelIndex: number
): CreateFlowStepModalIntent {
    tokenSeq += 1
    const next: CreateFlowStepModalIntent = {
        kind,
        panelIndex,
        token: tokenSeq
    }
    setIntent(next)
    return next
}

export function requestStoryboardImageStepModal(
    creationMode: string | null | undefined,
    panelIndex: number
): CreateFlowStepModalIntent | null {
    if (skipsStoryboardImageGeneration(creationMode)) {
        clearCreateFlowStepModalIntent()
        return null
    }
    return requestCreateFlowStepModal('storyboard-image', panelIndex)
}

export function peekCreateFlowStepModalIntent(): CreateFlowStepModalIntent | null {
    return currentIntent
}

export function consumeCreateFlowStepModalIntent(
    kind: CreateFlowStepModalKind
): number | null {
    const pending = currentIntent
    if (!pending || pending.kind !== kind) return null
    setIntent(null)
    return pending.panelIndex
}

export function clearCreateFlowStepModalIntent(): void {
    setIntent(null)
}

export function resetCreateFlowStepModalIntentForTest(): void {
    setIntent(null)
    tokenSeq = 0
}
