import {localeMessage, localeMessageValues} from '@/locales/locale-values'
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
    const seen = new Set(attachments.flatMap((ref) => (ref.nodeId ? [ref.nodeId] : [])))
    const upstream = listStudioComposerUpstreamThumbs(nodeId, nodes, edges).filter((item) => {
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
    const byId = new Map(nodes.map((node) => [node.id, node]))
    return [
        ...upstream
            .filter((item) => item.mediaKind === 'image')
            .map((item) => ({
                id: 'node:' + item.nodeId,
                kind: 'node' as const,
                nodeId: item.nodeId,
                title: item.title,
                mediaKind: 'image' as const,
                previewUrl: item.previewUrl
            })),
        ...attachments.flatMap((ref) => {
            const {mediaKind, previewUrl} = studioComposerAttachmentMedia(
                ref,
                ref.nodeId ? byId.get(ref.nodeId) : undefined
            )
            return mediaKind === 'image' && previewUrl ? [{...ref, mediaKind, previewUrl}] : []
        })
    ]
}

const HAN_DIGITS = localeMessage('zh-CN', 'components.utils.studio.composer.image.order.numeral_digits')
const HAN_ZERO_VARIANT = localeMessage('zh-CN', 'components.utils.studio.composer.image.order.numeral_zero_variant')
const HAN_TWO_VARIANT = localeMessage('zh-CN', 'components.utils.studio.composer.image.order.numeral_two_variant')
const HAN_TEN = localeMessage('zh-CN', 'components.utils.studio.composer.image.order.numeral_unit_ten')
const HAN_HUNDRED = localeMessage('zh-CN', 'components.utils.studio.composer.image.order.numeral_unit_hundred')
const HAN_THOUSAND = localeMessage('zh-CN', 'components.utils.studio.composer.image.order.numeral_unit_thousand')
const HAN_ZERO = HAN_DIGITS.charAt(0)
const HAN_UNITS: Record<string, number> = {
    [HAN_TEN]: 10,
    [HAN_HUNDRED]: 100,
    [HAN_THOUSAND]: 1000
}

function ordinalValue(raw: string): number {
    const digits = raw
        .normalize('NFKC')
        .replaceAll(HAN_ZERO_VARIANT, HAN_ZERO)
        .replaceAll(HAN_TWO_VARIANT, HAN_DIGITS.charAt(2))
    if (/^[0-9]+$/.test(digits)) return Number(digits)
    if (!Object.keys(HAN_UNITS).some((unit) => digits.includes(unit)))
        return Number([...digits].map((digit) => HAN_DIGITS.indexOf(digit)).join(''))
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

const HAN_DIGIT_PATTERN = `[${[...HAN_DIGITS].slice(1).join('')}${HAN_TWO_VARIANT}]`
const HAN_ORDINAL_PATTERN = [
    `${HAN_DIGIT_PATTERN}${HAN_THOUSAND}${HAN_ZERO}?(?:${HAN_DIGIT_PATTERN}${HAN_HUNDRED})?${HAN_ZERO}?(?:${HAN_DIGIT_PATTERN}?${HAN_TEN})?${HAN_DIGIT_PATTERN}?`,
    `${HAN_DIGIT_PATTERN}${HAN_HUNDRED}${HAN_ZERO}?(?:${HAN_DIGIT_PATTERN}?${HAN_TEN})?${HAN_DIGIT_PATTERN}?`,
    `${HAN_DIGIT_PATTERN}?${HAN_TEN}${HAN_DIGIT_PATTERN}?`,
    HAN_DIGIT_PATTERN,
    `[${HAN_ZERO}${HAN_ZERO_VARIANT}]`
].join('|')
const IMAGE_NODE_TERMS = localeMessageValues('components.utils.studio.catalog.1f7ddfb7')
    .map((term) => term.trim())
    .filter(Boolean)

function escapeRegExp(value: string): string {
    return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

function imageOrdinalPattern(): RegExp {
    const terms = IMAGE_NODE_TERMS.map(escapeRegExp)
    return new RegExp(`@?(?:${terms.join('|')})[ \\t\\u3000]*([0-9\\uff10-\\uff19]+|${HAN_ORDINAL_PATTERN})`, 'g')
}

export function findStudioImageOrdinals(text: string) {
    return Array.from(text.matchAll(imageOrdinalPattern()), (match) => ({
        start: match.index,
        end: match.index + match[0].length,
        index: ordinalValue(match[1])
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
): {prompt: string; refs: StudioComposerRef[] | undefined} {
    const hasImageTerm = IMAGE_NODE_TERMS.some((term) => prompt.includes(term))
    if (!images.length || !hasImageTerm) return {prompt, refs}
    const existing = refs ?? []
    const allRefs = new Map(existing.map((ref) => [ref.id, ref]))
    let changed = false
    const spans = parseStudioPromptToSpans(prompt, existing).flatMap<StudioPromptDocSpan>((span) => {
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
