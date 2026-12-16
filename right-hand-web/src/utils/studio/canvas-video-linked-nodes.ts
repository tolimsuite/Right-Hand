import {translate as translateGlobal} from '@/locales'
import {matchesLocalizedPattern} from '@/utils/localized-text-match'
import type {CanvasNode, ComposerRef, NodeData} from '@/types'
import {nodeToComposerRef} from '@/utils/studio/reference-picker'
import {composerRefNodeId, isComposerRefStripVisible} from './composer-refs'

export interface CanvasVideoNodeLinks {
    imageCount: number
    videoCount: number
    audioCount?: number
}

export interface CanvasVideoCapabilityAvailability {
    allowed: boolean
    disabledHint?: string
}

export function canvasVideoReferenceLimitReason(): string {
    return translateGlobal('components.utils.studio.canvas.video.linked.nodes.3b4b2d59')
}

type LinkEdge = {
    source: string
    target: string
    data?: {kind?: string | null; inputOrder?: number; inputRole?: ComposerRef['inputRole']} | null
}

type CanvasVideoReferenceInput = {
    node: {id: string; data: Pick<NodeData, 'composerRefs'>}
    nodes?: readonly CanvasNode[]
    edges?: readonly LinkEdge[]
}

export function canvasVideoLinkedRefs(input: CanvasVideoReferenceInput): ComposerRef[] {
    const byId = new Map((input.nodes ?? []).map((node) => [node.id, node]))
    const own = (input.node.data.composerRefs ?? []).flatMap((ref) => {
        const nodeId = composerRefNodeId(ref)
        return nodeId && input.nodes && !byId.has(nodeId) ? [] : [{...ref, ...(nodeId ? {nodeId} : {})}]
    })
    for (const ref of own) {
        const sourceKind = ref.nodeId ? byId.get(ref.nodeId)?.data.kind : undefined
        if (sourceKind === 'style_library') {
            ref.kind = 'library'
            ref.mediaKind = 'text'
        } else if (sourceKind === 'video') {
            ref.mediaKind = 'video'
        }
    }
    if (!input.edges?.length) return own
    const seen = new Set(own.flatMap((ref) => (ref.channel === 'mention' || !ref.nodeId ? [] : [ref.nodeId])))
    const selectedBySource = new Map<string, ComposerRef>()
    for (const ref of own)
        if (ref.channel !== 'mention' && ref.nodeId && !selectedBySource.has(ref.nodeId))
            selectedBySource.set(ref.nodeId, ref)
    const extra: ComposerRef[] = []
    const invalid = (source: string, message: string) =>
        extra.push({
            id: `invalid:${source}`,
            kind: 'node',
            nodeId: source,
            title: source,
            mediaKind: 'image',
            channel: 'attachment',
            inputError: message
        })
    const incoming = input.edges
        .filter((edge) => edge.target === input.node.id && edge.data?.kind === 'reference')
        .map((edge, index) => ({edge, index}))
        .sort(
            (a, b) =>
                (Number.isInteger(a.edge.data?.inputOrder) ? a.edge.data!.inputOrder! : Number.MAX_SAFE_INTEGER) -
                    (Number.isInteger(b.edge.data?.inputOrder) ? b.edge.data!.inputOrder! : Number.MAX_SAFE_INTEGER) ||
                a.index - b.index
        )
    for (const {edge} of incoming) {
        if (edge.target !== input.node.id || edge.data?.kind !== 'reference') continue
        const source = byId.get(edge.source)
        const declaredRole = edge.data?.inputRole
        const role = declaredRole ?? (source?.data.kind === 'voice' ? 'audio' : undefined)
        if (role !== undefined && !['reference', 'first_frame', 'last_frame', 'text', 'audio'].includes(role)) {
            invalid(edge.source, translateGlobal('components.utils.studio.canvas.video.linked.nodes.11a58246'))
            continue
        }
        if (
            source &&
            (((role === 'first_frame' || role === 'last_frame') && source.data.kind !== 'image') ||
                (role === 'audio' && source.data.kind !== 'voice') ||
                (role === 'text' && source.data.kind !== 'text'))
        ) {
            invalid(edge.source, translateGlobal('components.utils.studio.canvas.video.linked.nodes.4ba97a4e'))
            continue
        }
        if (seen.has(edge.source)) {
            const existing = selectedBySource.get(edge.source)
            if (existing && role && (declaredRole || !existing.inputRole)) {
                if (existing.inputRole && existing.inputRole !== role) {
                    existing.inputError = translateGlobal('components.utils.studio.canvas.video.linked.nodes.9dd0fd68')
                    continue
                }
                existing.inputRole = role
            }
            continue
        }
        if (
            !source ||
            (source.data.kind !== 'image' &&
                source.data.kind !== 'video' &&
                !(role === 'audio' && source.data.kind === 'voice') &&
                !(role === 'text' && source.data.kind === 'text'))
        ) {
            if (role !== undefined)
                invalid(edge.source, translateGlobal('components.utils.studio.canvas.video.linked.nodes.ff79d581'))
            continue
        }
        seen.add(source.id)
        const ref: ComposerRef = {
            ...nodeToComposerRef(source),
            channel: 'attachment',
            ...(role ? {inputRole: role} : {})
        }
        extra.push(ref)
        selectedBySource.set(source.id, ref)
    }
    return extra.length ? [...own, ...extra] : own
}

export function canvasVideoReferenceAddDisabledReason(
    input: CanvasVideoReferenceInput,
    sourceNodeId?: string
): string | undefined {
    const videos = canvasVideoLinkedRefs(input).filter(
        (ref) => isComposerRefStripVisible(ref) && !ref.inputError && ref.mediaKind === 'video'
    )
    if (sourceNodeId && videos.some((ref) => ref.nodeId === sourceNodeId)) return undefined
    return videos.length ? canvasVideoReferenceLimitReason() : undefined
}

export function canvasVideoNodeLinks(refs: readonly ComposerRef[]): CanvasVideoNodeLinks {
    const images = new Set<string>()
    const videos = new Set<string>()
    const audios = new Set<string>()
    for (const ref of refs) {
        if (ref.inputError || ref.channel === 'mention' || ref.kind === 'library') continue
        if (ref.mediaKind === 'audio' && ref.personalAudioAssetId) {
            audios.add(`personal:${ref.personalAudioAssetId}`)
            continue
        }
        if (ref.kind === 'asset') continue
        const key = ref.nodeId || (ref.previewUrl ? ref.sourceKey || ref.assetId || ref.id : undefined)
        if (!key) continue
        if (ref.mediaKind === 'image') images.add(key)
        else if (ref.mediaKind === 'video') videos.add(key)
        else if (ref.mediaKind === 'audio') audios.add(key)
    }
    return {imageCount: images.size, videoCount: videos.size, ...(audios.size ? {audioCount: audios.size} : {})}
}

export function canvasVideoNodeLinkKey(
    nodeId: string,
    nodes: readonly CanvasNode[],
    edges: readonly LinkEdge[]
): string {
    const node = nodes.find((item) => item.id === nodeId)
    if (!node) return '0:0:0'
    const links = canvasVideoNodeLinks(canvasVideoLinkedRefs({node, nodes, edges}))
    return `${links.imageCount}:${links.videoCount}:${links.audioCount ?? 0}`
}

export function canvasVideoNodeLinksFromKey(key: string): CanvasVideoNodeLinks {
    const [imageCount, videoCount, audioCount] = key.split(':').map((part) => Number(part))
    return {
        imageCount: Number.isFinite(imageCount) ? imageCount : 0,
        videoCount: Number.isFinite(videoCount) ? videoCount : 0,
        ...(audioCount > 0 ? {audioCount} : {})
    }
}

type LinkChoice = {
    code: string
    label?: string | null
    maxReferenceImages?: number
    supportsReferenceAudio?: boolean
    referenceAudioRequiresVisualInput?: boolean
}

function linkRule(choice: LinkChoice): ((links: CanvasVideoNodeLinks) => boolean) | null {
    const text = `${choice.code} ${choice.label ?? ''}`
    if (matchesLocalizedPattern(text, 'components.utils.match.canvas_capability.omni', 'i')) {
        return (links) => {
            const total = links.imageCount + links.videoCount
            if (total === 0 && links.audioCount) {
                return choice.supportsReferenceAudio === true && !choice.referenceAudioRequiresVisualInput
            }
            return (
                total >= 1 &&
                (choice.maxReferenceImages === undefined ? total <= 10 : links.imageCount <= choice.maxReferenceImages)
            )
        }
    }
    if (matchesLocalizedPattern(text, 'components.utils.match.canvas_capability.start_end', 'i')) {
        return (links) => links.imageCount >= 1 && links.imageCount <= 2
    }
    if (
        choice.code === 'image_to_video' ||
        matchesLocalizedPattern(text, 'components.utils.match.canvas_capability.image_to_video', 'i')
    ) {
        return (links) =>
            links.imageCount >= 1 &&
            (choice.maxReferenceImages === undefined || links.imageCount <= choice.maxReferenceImages)
    }
    return null
}

function disabledHint(choice: LinkChoice, links: CanvasVideoNodeLinks): string | undefined {
    const text = `${choice.code} ${choice.label ?? ''}`
    if (matchesLocalizedPattern(text, 'components.utils.match.canvas_capability.omni', 'i')) {
        if (links.audioCount && choice.referenceAudioRequiresVisualInput) {
            return translateGlobal('components.utils.studio.canvas.video.linked.nodes.89b018e6')
        }
        return choice.maxReferenceImages === undefined
            ? translateGlobal('components.utils.studio.canvas.video.linked.nodes.5fb1c8ab')
            : translateGlobal('components.utils.studio.canvas.video.linked.nodes.f44e0fea', {
                  p0: choice.maxReferenceImages ?? ''
              })
    }
    if (matchesLocalizedPattern(text, 'components.utils.match.canvas_capability.start_end', 'i')) {
        return translateGlobal('components.utils.studio.canvas.video.linked.nodes.ad933198')
    }
    if (
        choice.code === 'image_to_video' ||
        matchesLocalizedPattern(text, 'components.utils.match.canvas_capability.image_to_video', 'i')
    ) {
        return choice.maxReferenceImages === 1
            ? translateGlobal('components.utils.studio.canvas.video.linked.nodes.4bd9b543')
            : translateGlobal('components.utils.studio.canvas.video.linked.nodes.42ecefff')
    }
    return undefined
}

export function canvasVideoCapabilityAvailability(
    choice: LinkChoice,
    links: CanvasVideoNodeLinks
): CanvasVideoCapabilityAvailability {
    const allowed = linkRule(choice)?.(links) ?? true
    return allowed ? {allowed: true} : {allowed: false, disabledHint: disabledHint(choice, links)}
}
