import {STUDIO_NODE_META} from './catalog'
import type {CanvasNode, ComposerRef, NodeData, NodeKind} from '@/types'
import {isFrameBreakdownVideoCandidate} from '@/utils/studio/frame-breakdown'
import {isSmartEditSourceCandidate} from './smart-edit'
import {resolveScriptNodeText} from './script-node'
import {translate as translateGlobal} from '@/locales'

export type ReferenceTargetKind = 'image' | 'video' | 'frame_breakdown' | 'smart_edit'

export interface ReferencePickerState {
    targetNodeId: string
    targetKind: ReferenceTargetKind
    previousNodeFilter: 'all' | 'rerun'
}

const IMAGE_BLOCKED_KINDS = new Set<NodeKind>(['video', 'director', 'style_library', 'official_asset'])

export function referencePickDisabledReason(
    target: Pick<CanvasNode, 'id' | 'data'>,
    candidate: Pick<CanvasNode, 'id' | 'data'>
): string | null {
    if (target.id === candidate.id) return translateGlobal('components.utils.studio.reference-picker.c02f2421')
    if (target.data.kind === 'smart_edit')
        return isSmartEditSourceCandidate(target.id, candidate)
            ? null
            : translateGlobal('components.utils.studio.reference-picker.7ab5f1b9')

    if (target.data.kind === 'image') {
        if (IMAGE_BLOCKED_KINDS.has(candidate.data.kind)) {
            return translateGlobal('components.utils.studio.reference-picker.1637ef3a', {
                p0: STUDIO_NODE_META[candidate.data.kind].label
            })
        }
        return null
    }

    if (target.data.kind === 'frame_breakdown') {
        return isFrameBreakdownVideoCandidate(target.id, candidate)
            ? null
            : translateGlobal('components.utils.studio.reference-picker.2e6b7bb5')
    }

    if (target.data.kind === 'video') {
        if (candidate.data.kind === 'style_library')
            return translateGlobal('components.utils.studio.reference-picker.5af4085c')
        const candidateIsImage = candidate.data.kind === 'image' || candidate.data.mediaKind === 'image'
        const candidateIsAudio = candidate.data.kind === 'voice' || candidate.data.mediaKind === 'audio'
        const candidateIsVideo = candidate.data.kind === 'video' || candidate.data.mediaKind === 'video'
        const candidateIsAsset = candidate.data.kind === 'official_asset' && Boolean(candidate.data.mediaUrl)
        const acceptsSourceVideo = target.data.videoPurpose === 'reshoot' || target.data.videoPurpose === 'continuation'
        if (candidate.data.kind === 'video' && !acceptsSourceVideo) return null
        if (acceptsSourceVideo && candidateIsVideo && candidate.data.mediaUrl) return null
        if (!candidateIsImage && !candidateIsAudio && !candidateIsAsset) {
            return translateGlobal('components.utils.studio.reference-picker.7ad13ab1')
        }
        return null
    }

    return translateGlobal('components.utils.studio.reference-picker.d94f3057')
}

export function hasMentionableContent(node: CanvasNode): boolean {
    if (node.data.kind === 'text' || node.data.kind === 'storyboard_script' || node.data.kind === 'note') {
        return Boolean(resolveScriptNodeText(node.data))
    }
    return Boolean(node.data.mediaUrl?.trim())
}

export function nodeToComposerRef(node: CanvasNode): ComposerRef {
    const textContent =
        node.data.kind === 'text'
            ? node.data.documentContent || node.data.resultSummary || node.data.prompt || ''
            : undefined
    return {
        id: `node:${node.id}`,
        kind: 'node',
        nodeId: node.id,
        title: node.data.title,
        mediaKind:
            node.data.mediaKind ??
            (node.data.kind === 'video'
                ? 'video'
                : node.data.kind === 'voice'
                  ? 'audio'
                  : node.data.kind === 'text' || node.data.kind === 'storyboard_script'
                    ? 'text'
                    : 'image'),
        previewUrl: node.data.mediaUrl,
        textContent,
        sourceKey: `node:${node.id}`
    }
}

export function withVideoReference(
    value: NonNullable<NodeData['generationOptions']>,
    ref: ComposerRef
): NonNullable<NodeData['generationOptions']> {
    if (ref.channel === 'mention') return value
    if (ref.mediaKind !== 'image' || !ref.previewUrl) return value
    if (!value.startFrameUrl) return {...value, startFrameUrl: ref.previewUrl}
    if (value.endFrameEnabled && !value.endFrameUrl) return {...value, endFrameUrl: ref.previewUrl}
    return value
}
