import type {ProjectStyleSelection} from '@/utils/build-project-video-style-fields'
import {resolveProjectStyleReference} from '@/utils/build-project-video-style-fields'

type ComparableStyle = Pick<
    ProjectStyleSelection,
    'id' | 'name' | 'assetId' | 'sourceFlag' | 'assetName' | 'promptText'
>

type ResolvedStyleSnapshot = Pick<
    ProjectStyleSelection,
    'id' | 'name' | 'thumbnail' | 'assetId' | 'sourceFlag' | 'assetName' | 'promptText'
>

export function isSameProjectStyleSelection(
    current: ComparableStyle | null | undefined,
    next: ComparableStyle
): boolean {
    if (!current) return false
    if (current.id === next.id) return true

    const currentReference = resolveProjectStyleReference(current)
    const nextReference = resolveProjectStyleReference(next)
    if (currentReference) {
        return Boolean(
            nextReference &&
            currentReference.styleSource === nextReference.styleSource &&
            currentReference.styleAssetId === nextReference.styleAssetId
        )
    }

    const currentName = String(current.assetName || current.name || '').trim()
    const nextName = String(next.assetName || next.name || '').trim()
    const currentPrompt = String(current.promptText ?? '').trim()
    const nextPrompt = String(next.promptText ?? '').trim()
    return Boolean(currentName && currentName === nextName && currentPrompt === nextPrompt)
}

export function isSameResolvedStyleSnapshot(
    current: ResolvedStyleSnapshot,
    resolved: ResolvedStyleSnapshot
): boolean {
    return (
        current.id === resolved.id &&
        current.name === resolved.name &&
        current.thumbnail === resolved.thumbnail &&
        (current.assetId ?? null) === (resolved.assetId ?? null) &&
        (current.sourceFlag ?? '') === (resolved.sourceFlag ?? '') &&
        (current.assetName ?? '') === (resolved.assetName ?? '') &&
        (current.promptText ?? '') === (resolved.promptText ?? '')
    )
}
