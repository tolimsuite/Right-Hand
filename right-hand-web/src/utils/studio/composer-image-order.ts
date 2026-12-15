import {translate as translateGlobal} from '@/locales'
import type {
    CanvasNode as StudioCanvasNode,
    ComposerRef as StudioComposerRef,
    FlowEdge as StudioFlowEdge
} from '@/types'
import {isComposerRefStripVisible} from './composer-refs'
import {listStudioComposerUpstreamThumbs} from './composer-upstream'
import {
    getPromptMentionOffsets as studioPromptMentionOffsets,
    parsePromptToSpans as parseStudioPromptToSpans,
    type PromptDocSpan as StudioPromptDocSpan,
    serializePromptSpans as serializeStudioPromptSpans,
    withPromptMentionOffsets as withStudioPromptMentionOffsets
} from './composer-prompt-doc'

export function studioComposerAttachmentOrder(
    nodeId: string,
    nodes: StudioCanvasNode[],
    edges: StudioFlowEdge[],
    refs: StudioComposerRef[] | undefined
) {
    const attachments = (refs ?? []).filter(isComposerRefStripVisible)
    const seen = new Set(attachments.flatMap(ref => ref.nodeId ? [ref.nodeId] : []))
    const upstream = listStudioComposerUpstreamThumbs(nodeId, nodes, edges).filter(item => {
        if (seen.has(item.nodeId)) return false
        seen.add(item.nodeId)
        return true
    })
    return {attachments, upstream}
}

export function studioComposerAttachmentMedia(ref: StudioComposerRef, source: StudioCanvasNode | undefined) {
    return {
        mediaKind: source?.data.mediaKind ?? ref.mediaKind,
        previewUrl: source?.data.mediaUrl ?? ref.previewUrl
    }
}

export function studioComposerOrderedImages(
    nodeId: string,
    nodes: StudioCanvasNode[],
    edges: StudioFlowEdge[],
    refs: StudioComposerRef[] | undefined
): StudioComposerRef[] {
    const {upstream, attachments} = studioComposerAttachmentOrder(nodeId, nodes, edges, refs)
    const byId = new Map(nodes.map(node => [node.id, node]))
    return [
        ...upstream.filter(item => item.mediaKind === 'image').map(item => ({
            id: 'node:' + item.nodeId, kind: 'node' as const, nodeId: item.nodeId,
            title: item.title, mediaKind: 'image' as const, previewUrl: item.previewUrl
        })),
        ...attachments.flatMap(ref => {
            const {
                mediaKind,
                previewUrl
            } = studioComposerAttachmentMedia(ref, ref.nodeId ? byId.get(ref.nodeId) : undefined)
            return mediaKind === 'image' && previewUrl ? [{...ref, mediaKind, previewUrl}] : []
        })
    ]
}

const HAN_DIGITS = '\u96f6\u4e00\u4e8c\u4e09\u56db\u4e94\u516d\u4e03\u516b\u4e5d'
const HAN_UNITS: Record<string, number> = {
    '\u5341': 10,
    '\u767e': 100,
    '\u5343': 1000
}

function ordinalValue(raw: string): number {
    const digits = raw.normalize('NFKC').replaceAll('\u3007', '\u96f6').replaceAll('\u4e24', '\u4e8c')
    if (/^[0-9]+$/.test(digits)) return Number(digits)
    if (!/[\u5341\u767e\u5343]/.test(digits)) return Number([...digits].map(digit => HAN_DIGITS.indexOf(digit)).join(''))
    let value = 0
    let digit: number | undefined
    let previousUnit = Number.POSITIVE_INFINITY
    for (const character of digits) {
        const unit = HAN_UNITS[character]
        if (!unit) {
            digit = HAN_DIGITS.indexOf(character)
            continue
        }
        if (unit >= previousUnit) return NaN
        value += (digit ?? 1) * unit
        previousUnit = unit
        digit = undefined
    }
    return value + (digit ?? 0)
}

const HAN_DIGIT_PATTERN = '[\u4e00\u4e8c\u4e24\u4e09\u56db\u4e94\u516d\u4e03\u516b\u4e5d]'
const HAN_ORDINAL_PATTERN = [
    `${HAN_DIGIT_PATTERN}\u5343\u96f6?(?:${HAN_DIGIT_PATTERN}\u767e)?\u96f6?(?:${HAN_DIGIT_PATTERN}?\u5341)?${HAN_DIGIT_PATTERN}?`,
    `${HAN_DIGIT_PATTERN}\u767e\u96f6?(?:${HAN_DIGIT_PATTERN}?\u5341)?${HAN_DIGIT_PATTERN}?`,
    `${HAN_DIGIT_PATTERN}?\u5341${HAN_DIGIT_PATTERN}?`,
    HAN_DIGIT_PATTERN,
    '[\u96f6\u3007]'
].join('|')
const HAN_IMAGE_TERM = '\u56fe\u7247'

function escapeRegExp(value: string): string {
    return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

function imageOrdinalPattern(): RegExp {
    const localizedLabel = translateGlobal('components.utils.studio.catalog.1f7ddfb7').trim()
    const terms = [...new Set([HAN_IMAGE_TERM, localizedLabel].filter(Boolean))].map(escapeRegExp)
    return new RegExp(
        `@?(?:${terms.join('|')})[ \\t\\u3000]*([0-9\\uff10-\\uff19]+|${HAN_ORDINAL_PATTERN})`,
        'g'
    )
}

export function findStudioImageOrdinals(text: string) {
    return Array.from(text.matchAll(imageOrdinalPattern()), match => ({
        start: match.index, end: match.index + match[0].length, index: ordinalValue(match[1])
    }))
}

export function studioImageOrdinalIndex(query: string): number | undefined {
    const [item] = findStudioImageOrdinals(query)
    return item?.start === 0 && item.end === query.length ? item.index : undefined
}

export function applyStudioNumberedImageMentions(
    prompt: string,
    refs: StudioComposerRef[] | undefined,
    images: StudioComposerRef[]
): { prompt: string; refs: StudioComposerRef[] | undefined } {
    const localizedLabel = translateGlobal('components.utils.studio.catalog.1f7ddfb7').trim()
    const hasImageTerm = prompt.includes(HAN_IMAGE_TERM) || Boolean(localizedLabel && prompt.includes(localizedLabel))
    if (!images.length || !hasImageTerm) return {prompt, refs}
    const existing = refs ?? []
    const allRefs = new Map(existing.map(ref => [ref.id, ref]))
    let changed = false
    const spans = parseStudioPromptToSpans(prompt, existing).flatMap<StudioPromptDocSpan>(span => {
        if (span.type !== 'text') return [span]
        const result: StudioPromptDocSpan[] = []
        let cursor = 0
        for (const ordinal of findStudioImageOrdinals(span.text)) {
            if (span.text[ordinal.start] === '@') continue
            const source = images[ordinal.index - 1]
            if (!source) continue
            result.push({type: 'text', text: span.text.slice(cursor, ordinal.start)})
            const ref = allRefs.get(source.id) ?? {...source, channel: 'mention' as const}
            allRefs.set(ref.id, ref)
            result.push({type: 'mention', ref})
            cursor = ordinal.end
            changed = true
        }
        result.push({type: 'text', text: span.text.slice(cursor)})
        return result
    })
    if (!changed) return {prompt, refs}
    const nextPrompt = serializeStudioPromptSpans(spans)
    return {
        prompt: nextPrompt,
        refs: withStudioPromptMentionOffsets([...allRefs.values()], nextPrompt, studioPromptMentionOffsets(spans))
    }
}
