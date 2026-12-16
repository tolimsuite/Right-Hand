import type {CanvasNode, ComposerRef, NodeData} from '@/types'
import {
    appendComposerRefInstance,
    composerRefNodeId,
    isComposerRefFrameEligible,
    isComposerRefStripVisible,
    sourceKeyOfRef
} from '@/utils/studio/composer-refs'
import {
    getPromptMentionOffsets,
    parsePromptToSpans,
    serializePromptSpans,
    withPromptMentionOffsets
} from './composer-prompt-doc'
import {libraryAutoRef} from '@/utils/studio/library-link'
import {nodeToComposerRef, referencePickDisabledReason, withVideoReference} from '@/utils/studio/reference-picker'

function hasAttachmentSourceKey(refs: ComposerRef[] | undefined, sourceKey: string): boolean {
    return (refs ?? []).some((item) => isComposerRefStripVisible(item) && sourceKeyOfRef(item) === sourceKey)
}

export function connectionReferenceSourceKey(source: Pick<CanvasNode, 'id' | 'data'>): string {
    if (source.data.kind === 'style_library' || source.data.kind === 'official_asset') {
        return `library:${source.id}`
    }
    return `node:${source.id}`
}

export function connectionReferenceId(source: Pick<CanvasNode, 'id' | 'data'>): string {
    return connectionReferenceSourceKey(source)
}

export function applyConnectionReference(source: CanvasNode, target: CanvasNode): NodeData | null {
    if (source.data.kind === 'style_library' || source.data.kind === 'official_asset') {
        const ref = libraryAutoRef(source)
        const sourceKey = connectionReferenceSourceKey(source)
        if (hasAttachmentSourceKey(target.data.composerRefs, sourceKey)) {
            return source.data.kind === 'style_library'
                ? {
                      ...target.data,
                      generationOptions: {
                          ...target.data.generationOptions,
                          styleId: source.data.generationOptions?.styleId,
                          styleName: source.data.generationOptions?.styleName ?? source.data.title,
                          stylePreviewUrl: source.data.generationOptions?.stylePreviewUrl ?? source.data.mediaUrl,
                          stylePrompt: source.data.generationOptions?.stylePrompt
                      },
                      updatedAt: new Date().toISOString()
                  }
                : null
        }
        const appended = appendComposerRefInstance(target.data.composerRefs, {
            ...ref,
            sourceKey,
            channel: 'attachment'
        })
        return {
            ...target.data,
            composerRefs: appended.refs,
            generationOptions:
                source.data.kind === 'style_library'
                    ? {
                          ...target.data.generationOptions,
                          styleId: source.data.generationOptions?.styleId,
                          styleName: source.data.generationOptions?.styleName ?? source.data.title,
                          stylePreviewUrl: source.data.generationOptions?.stylePreviewUrl ?? source.data.mediaUrl,
                          stylePrompt: source.data.generationOptions?.stylePrompt
                      }
                    : target.data.generationOptions,
            updatedAt: new Date().toISOString()
        }
    }

    if (target.data.kind !== 'image' && target.data.kind !== 'video' && target.data.kind !== 'smart_edit') return null
    if (referencePickDisabledReason(target, source)) return null

    const sourceKey = connectionReferenceSourceKey(source)
    if (hasAttachmentSourceKey(target.data.composerRefs, sourceKey)) return null

    const base = nodeToComposerRef(source)
    const appended = appendComposerRefInstance(target.data.composerRefs, {
        kind: base.kind,
        nodeId: base.nodeId,
        title: base.title,
        mediaKind: base.mediaKind,
        previewUrl: base.previewUrl,
        sourceKey,
        channel: 'attachment'
    })
    return {
        ...target.data,
        composerRefs: appended.refs,
        generationOptions:
            target.data.kind === 'video'
                ? withVideoReference(target.data.generationOptions ?? {}, appended.ref)
                : target.data.generationOptions,
        updatedAt: new Date().toISOString()
    }
}

export type ReferencePromptDraft = {prompt: string; offsets?: ReadonlyMap<string, number[]>}

export function removeComposerRefs(
    data: NodeData,
    matches: (ref: ComposerRef) => boolean,
    draft?: ReferencePromptDraft
): NodeData | null {
    const refs = data.composerRefs ?? []
    const removed = refs.filter(matches)
    if (!removed.length) return null
    const ids = new Set(removed.map((ref) => ref.id))
    const originalPrompt = draft?.prompt ?? data.prompt
    const promptRefs = draft?.offsets
        ? refs.map((ref) => ({...ref, promptMentionOffsets: draft.offsets?.get(ref.id) ?? []}))
        : refs
    const spans = parsePromptToSpans(originalPrompt, promptRefs).filter(
        (span) => span.type !== 'mention' || !ids.has(span.ref.id)
    )
    const prompt = serializePromptSpans(spans)
    const composerRefs = withPromptMentionOffsets(
        refs.filter((ref) => !ids.has(ref.id)),
        prompt,
        getPromptMentionOffsets(spans)
    )
    let generationOptions = data.generationOptions
    if (data.kind === 'video' && generationOptions) {
        const survivingUrls = new Set(composerRefs?.filter(isComposerRefFrameEligible).map((ref) => ref.previewUrl))
        const removedUrls = new Set(removed.filter(isComposerRefFrameEligible).map((ref) => ref.previewUrl))
        const {startFrameUrl, endFrameUrl} = generationOptions
        const clearStart = removedUrls.has(startFrameUrl) && !survivingUrls.has(startFrameUrl)
        const clearEnd = removedUrls.has(endFrameUrl) && !survivingUrls.has(endFrameUrl)
        if (clearStart || clearEnd) {
            generationOptions = {
                ...generationOptions,
                ...(clearStart ? {startFrameUrl: undefined} : {}),
                ...(clearEnd ? {endFrameUrl: undefined} : {})
            }
        }
    }
    return {...data, prompt, composerRefs, generationOptions, updatedAt: new Date().toISOString()}
}

export function clearConnectionReference(
    source: CanvasNode,
    target: CanvasNode,
    options: {includeMentions?: boolean; draft?: ReferencePromptDraft} = {}
): NodeData | null {
    const sourceKey = connectionReferenceSourceKey(source)
    const data = removeComposerRefs(
        target.data,
        (ref) =>
            (options.includeMentions || isComposerRefStripVisible(ref)) &&
            (composerRefNodeId(ref) === source.id || sourceKeyOfRef(ref) === sourceKey),
        options.draft
    )
    const styleId = source.data.generationOptions?.styleId
    const hadStyle =
        source.data.kind === 'style_library' && Boolean(styleId) && target.data.generationOptions?.styleId === styleId

    if (!hadStyle) return data
    const next = data ?? target.data
    const {
        styleId: _styleId,
        styleName: _styleName,
        stylePreviewUrl: _stylePreviewUrl,
        stylePrompt: _stylePrompt,
        ...rest
    } = next.generationOptions ?? {}
    return {...next, generationOptions: rest, updatedAt: new Date().toISOString()}
}

export function composerRefFromAsset(asset: {
    id: string
    title: string
    mediaUrl: string
    mediaKind?: ComposerRef['mediaKind']
    kind?: 'image' | 'video'
}): ComposerRef {
    const mediaKind = asset.mediaKind ?? (asset.kind === 'video' ? 'video' : 'image')
    return {
        id: `asset:${asset.id}`,
        kind: 'asset',
        assetId: asset.id,
        title: asset.title,
        mediaKind,
        previewUrl: asset.mediaUrl,
        sourceKey: `asset:${asset.id}`
    }
}
