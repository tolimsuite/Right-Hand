import type {ComposerRef, ComposerRefChannel, NodeData} from '@/types'
import {revokeObjectUrl} from '@/utils/object-url'

type GenerationOptions = NonNullable<NodeData['generationOptions']>

export interface VideoReferenceUpdate {
    composerRefs: ComposerRef[]
    generationOptions: GenerationOptions
    previousRef?: ComposerRef
}

export function newComposerRefInstanceId(): string {
    return globalThis.crypto?.randomUUID?.() ?? `i-${Date.now()}-${Math.random().toString(16).slice(2)}`
}

export function sourceKeyOfRef(
    ref: Pick<ComposerRef, 'kind' | 'nodeId' | 'assetId' | 'id' | 'sourceKey'>
): string {
    if (ref.sourceKey) return ref.sourceKey
    if (ref.nodeId) return `node:${ref.nodeId}`
    if (ref.assetId) return `asset:${ref.assetId}`
    const parts = ref.id.split(':')
    if (parts.length >= 2 && (parts[0] === 'node' || parts[0] === 'asset' || parts[0] === 'library')) {
        return `${parts[0]}:${parts[1]}`
    }
    return ref.id
}

export function composerRefNodeId(ref: ComposerRef): string | undefined {
    if (ref.nodeId) return ref.nodeId
    if (ref.kind !== 'node' && ref.kind !== 'library') return undefined
    const key = sourceKeyOfRef(ref)
    return key.startsWith('node:') || key.startsWith('library:') ? key.slice(key.indexOf(':') + 1) || undefined : undefined
}

export function composerRefChannelOf(
    ref: Pick<ComposerRef, 'channel'>
): ComposerRefChannel {
    return ref.channel === 'mention' ? 'mention' : 'attachment'
}

export function isComposerRefStripVisible(
    ref: Pick<ComposerRef, 'channel'>
): boolean {
    return composerRefChannelOf(ref) === 'attachment'
}

export function isComposerRefFrameEligible(
    ref: Pick<ComposerRef, 'channel' | 'mediaKind' | 'previewUrl'>
): boolean {
    return isComposerRefStripVisible(ref) && ref.mediaKind === 'image' && Boolean(ref.previewUrl)
}

export function hasComposerRefSourceKey(
    refs: ComposerRef[] | undefined,
    sourceKey: string
): boolean {
    return (refs ?? []).some((item) => sourceKeyOfRef(item) === sourceKey)
}

export function appendComposerRefInstance(
    refs: ComposerRef[] | undefined,
    base: Omit<ComposerRef, 'id'> & { id?: string }
): { refs: ComposerRef[]; ref: ComposerRef } {
    const instanceId = newComposerRefInstanceId()
    const sourceKey = base.sourceKey ?? sourceKeyOfRef({
        ...base,
        id: base.id ?? `${base.kind}:${instanceId}`
    })
    let id: string
    if (base.kind === 'node' && base.nodeId) id = `node:${base.nodeId}:${instanceId}`
    else if (base.kind === 'asset' && base.assetId) id = `asset:${base.assetId}:${instanceId}`
    else if (base.kind === 'library') id = `library:${sourceKey.split(':')[1] ?? 'x'}:${instanceId}`
    else id = `${base.kind}:${instanceId}`

    const ref: ComposerRef = {
        ...base,
        id,
        sourceKey,
        channel: base.channel ?? 'attachment'
    }
    return {refs: [...(refs ?? []), ref], ref}
}

export function upsertComposerRef(
    refs: ComposerRef[] | undefined,
    next: ComposerRef
): ComposerRef[] {
    const current = refs ?? []
    const index = current.findIndex((item) => item.id === next.id)
    if (index < 0) return [...current, next]
    return current.map((item, itemIndex) => itemIndex === index ? next : item)
}

export function removeComposerRef(refs: ComposerRef[] | undefined, id: string): ComposerRef[] {
    return (refs ?? []).filter((item) => item.id !== id)
}

export function replaceVideoReference(
    refs: ComposerRef[] | undefined,
    generationOptions: GenerationOptions,
    next: ComposerRef
): VideoReferenceUpdate {
    const previousRef = refs?.find((item) => item.id === next.id)
    const previousUrl = previousRef?.previewUrl
    const canDriveFrames = isComposerRefFrameEligible(next)
    const replacementUrl = canDriveFrames ? next.previewUrl : undefined
    let nextOptions = generationOptions

    if (previousUrl && previousUrl !== next.previewUrl) {
        nextOptions = {
            ...generationOptions,
            startFrameUrl: generationOptions.startFrameUrl === previousUrl
                ? replacementUrl
                : generationOptions.startFrameUrl,
            endFrameUrl: generationOptions.endFrameUrl === previousUrl
                ? replacementUrl
                : generationOptions.endFrameUrl
        }
    } else if (!previousRef && replacementUrl) {
        if (!generationOptions.startFrameUrl) {
            nextOptions = {...generationOptions, startFrameUrl: replacementUrl}
        } else if (generationOptions.endFrameEnabled && !generationOptions.endFrameUrl) {
            nextOptions = {...generationOptions, endFrameUrl: replacementUrl}
        }
    }

    return {
        composerRefs: upsertComposerRef(refs, next),
        generationOptions: nextOptions,
        previousRef
    }
}

export function removeVideoReference(
    refs: ComposerRef[] | undefined,
    generationOptions: GenerationOptions,
    id: string
): VideoReferenceUpdate {
    const previousRef = refs?.find((item) => item.id === id)
    const previousUrl = previousRef?.previewUrl
    return {
        composerRefs: removeComposerRef(refs, id),
        generationOptions: previousUrl ? {
            ...generationOptions,
            startFrameUrl: generationOptions.startFrameUrl === previousUrl
                ? undefined
                : generationOptions.startFrameUrl,
            endFrameUrl: generationOptions.endFrameUrl === previousUrl
                ? undefined
                : generationOptions.endFrameUrl
        } : generationOptions,
        previousRef
    }
}

export function revokeComposerRefPreview(
    ref: ComposerRef,
    revoke = revokeObjectUrl
): void {
    if (ref.kind === 'upload' && ref.previewUrl?.startsWith('blob:')) revoke(ref.previewUrl)
    else if (ref.previewUrl?.startsWith('blob:')) revoke(ref.previewUrl)
}
