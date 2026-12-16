import {translate as translateGlobal} from '@/locales'
import type {CanvasMediaType} from '@/types/canvas-api'
import type {
    UserGenerationKind,
    UserGenerationNodeReference,
    UserGenerationReference,
    UserGenerationReferenceRole,
    UserImageGenerationRequest,
    UserTextGenerationRequest,
    UserVideoGenerationRequest
} from '@/types/generation-api'
import type {CanvasNode, ComposerRef} from '@/types'
import type {UserModelListItem} from '@/types/business-api'
import {CanvasGenerationInputError, validateCanvasGenerationReferenceLimits} from './canvas-model-input-validation'
import {canvasVideoUsesFirstFrame} from './canvas-generation-models'
import {canvasVideoReferenceLimitReason} from './canvas-video-linked-nodes'
import {canvasImageParameters, canvasImagePrompt, canvasVideoParameters} from './canvas-generation-parameters'

export {validateCanvasGenerationReferenceLimits} from './canvas-model-input-validation'

export type CanvasGenerationMediaType = CanvasMediaType | 'DOCUMENT'

export interface CanvasGenerationReferenceCandidate {
    resourceId: string
    title: string
    mediaType: CanvasGenerationMediaType
    role?: UserGenerationReferenceRole
}

export function canvasGenerationReferenceRole(
    kind: UserGenerationKind,
    node: CanvasNode,
    ref: ComposerRef,
    mediaType: string
) {
    if (ref.inputRole === 'first_frame' || ref.inputRole === 'last_frame') {
        if (kind !== 'video' || mediaType !== 'IMAGE')
            throw new Error(translateGlobal('components.utils.studio.canvas.generation.3c814efd'))
        return ref.inputRole === 'first_frame' ? 'FIRST_FRAME' : 'LAST_FRAME'
    }
    if (ref.inputRole) return 'REFERENCE'
    const options = node.data.generationOptions ?? {}
    return kind === 'video' && mediaType === 'IMAGE'
        ? ref.previewUrl && ref.previewUrl === options.startFrameUrl
            ? 'FIRST_FRAME'
            : options.endFrameEnabled && ref.previewUrl && ref.previewUrl === options.endFrameUrl
              ? 'LAST_FRAME'
              : 'REFERENCE'
        : 'REFERENCE'
}

export function ensureCanvasGenerationFirstFrame(
    references: UserGenerationReference[],
    candidates: CanvasGenerationReferenceCandidate[]
) {
    if (references.some((ref) => ref.role === 'FIRST_FRAME')) return
    const first = references.find(
        (ref) =>
            ref.role !== 'LAST_FRAME' &&
            candidates.some((candidate) => candidate.resourceId === ref.resourceId && candidate.mediaType === 'IMAGE')
    )
    if (first) first.role = 'FIRST_FRAME'
    else if (references.some((ref) => ref.role === 'LAST_FRAME'))
        throw new CanvasGenerationInputError(translateGlobal('components.utils.studio.canvas.generation.3c726b38'))
}

export function prepareCanvasVideoGenerationReferences(
    capabilityCode: string,
    model: UserModelListItem | undefined,
    references: UserGenerationReference[],
    candidates: CanvasGenerationReferenceCandidate[]
) {
    const referenceIds = new Set(references.map((ref) => ref.resourceId))
    const videoIds = new Set(
        candidates
            .filter((candidate) => candidate.mediaType === 'VIDEO' && referenceIds.has(candidate.resourceId))
            .map((candidate) => candidate.resourceId)
    )
    if (videoIds.size > 1) throw new CanvasGenerationInputError(canvasVideoReferenceLimitReason())
    if (!capabilityCode)
        throw new CanvasGenerationInputError(translateGlobal('components.utils.studio.canvas.generation.5b725500'))
    if (canvasVideoUsesFirstFrame(capabilityCode)) ensureCanvasGenerationFirstFrame(references, candidates)
    validateCanvasGenerationReferenceLimits(model, capabilityCode, references, candidates)
}

export function buildCanvasTextNodeReferences(input: {
    prompt: string
    candidates: Array<{objectId: string; expectedVersion: number; title: string}>
    usedMentions?: string[]
}): {prompt: string; nodeReferences: UserGenerationNodeReference[]} {
    const usedIds = new Set<string>()
    const usedMentions = new Set(input.usedMentions ?? [])
    const aliases = new Map<string, string>()
    const nodeReferences: UserGenerationNodeReference[] = []
    for (const candidate of input.candidates) {
        if (usedIds.has(candidate.objectId)) continue
        usedIds.add(candidate.objectId)
        const mention = uniqueMention(candidate.title, nodeReferences.length + 1, usedMentions)
        nodeReferences.push({objectId: candidate.objectId, expectedVersion: candidate.expectedVersion, mention})
        if (!aliases.has(candidate.title)) aliases.set(candidate.title, mention)
        if (nodeReferences.length >= 20) break
    }
    let prompt = input.prompt
    for (const [title, mention] of [...aliases.entries()].sort(([a], [b]) => b.length - a.length)) {
        if (title && title !== mention) prompt = prompt.split(`@${title}`).join(`@${mention}`)
    }
    return {prompt, nodeReferences}
}

export function normalizeCanvasGenerationMention(value: string, fallbackIndex = 1): string {
    const normalized = value
        .normalize('NFKC')
        .replace(/[^\p{L}\p{N}_-]+/gu, '_')
        .replace(/^[_-]+|[_-]+$/g, '')
    return (
        normalized.slice(0, 32) ||
        translateGlobal('components.utils.studio.canvas.generation.983cf7c0', {p0: fallbackIndex ?? ''})
    )
}

function uniqueMention(value: string, index: number, used: Set<string>): string {
    const base = normalizeCanvasGenerationMention(value, index)
    let mention = base
    let suffix = 2
    while (used.has(mention)) {
        const tail = `_${suffix}`
        mention = `${base.slice(0, Math.max(1, 32 - tail.length))}${tail}`
        suffix += 1
    }
    used.add(mention)
    return mention
}

export function assertCanvasReferenceTransport(kind: UserGenerationKind, mediaType: string, title: string) {
    if (kind === 'image' && mediaType !== 'IMAGE') {
        throw new CanvasGenerationInputError(
            translateGlobal('components.utils.studio.canvas.generation.8d9ef68c', {p0: title ?? ''})
        )
    }
    if (kind === 'video' && !['IMAGE', 'VIDEO', 'AUDIO'].includes(mediaType)) {
        throw new CanvasGenerationInputError(
            translateGlobal('components.utils.studio.canvas.generation.50686496', {p0: title ?? ''})
        )
    }
}

export function buildCanvasGenerationReferences(input: {
    kind: UserGenerationKind
    prompt: string
    candidates: CanvasGenerationReferenceCandidate[]
}): {prompt: string; references: UserGenerationReference[]} {
    const usedIds = new Set<string>()
    const usedMentions = new Set<string>()
    const titleAliases = new Map<string, string>()
    const references: UserGenerationReference[] = []

    for (const candidate of input.candidates) {
        const resourceId = String(candidate.resourceId || '').trim()
        if (!/^\d+$/.test(resourceId) || resourceId === '0' || usedIds.has(resourceId)) continue
        assertCanvasReferenceTransport(input.kind, candidate.mediaType, candidate.title)
        if (references.length === 20)
            throw new CanvasGenerationInputError(translateGlobal('components.utils.studio.canvas.generation.ce7904a1'))
        usedIds.add(resourceId)
        const mention = uniqueMention(candidate.title, references.length + 1, usedMentions)
        if (!titleAliases.has(candidate.title)) titleAliases.set(candidate.title, mention)
        const requestedRole = candidate.role ?? 'REFERENCE'
        const role = input.kind === 'video' && candidate.mediaType === 'IMAGE' ? requestedRole : 'REFERENCE'
        references.push({resourceId, mention, role})
    }

    let prompt = input.prompt
    const aliases = [...titleAliases.entries()].sort(([left], [right]) => right.length - left.length)
    for (const [title, mention] of aliases) {
        if (!title || title === mention) continue
        prompt = prompt.split(`@${title}`).join(`@${mention}`)
    }
    return {prompt, references}
}

function compactParameters(entries: Array<[string, unknown]>): Record<string, unknown> | undefined {
    const value = Object.fromEntries(entries.filter(([, item]) => item !== undefined && item !== null && item !== ''))
    return Object.keys(value).length ? value : undefined
}

export function buildCanvasGenerationRequest(input: {
    kind: UserGenerationKind
    projectId: string
    workspaceId: string
    clientRequestId: string
    canvasNode?: UserTextGenerationRequest['canvasNode']
    prompt: string
    node: CanvasNode
    model?: UserModelListItem | null
    references: UserGenerationReference[]
    nodeReferences?: UserGenerationNodeReference[]
    capabilityCode?: string
    session?: UserTextGenerationRequest['session']
}): UserTextGenerationRequest | UserImageGenerationRequest | UserVideoGenerationRequest {
    const common = {
        modelName: input.node.data.model || undefined,
        capabilityCode: input.capabilityCode,
        projectId: input.projectId,
        workspaceId: input.workspaceId,
        clientRequestId: input.clientRequestId,
        canvasNode: input.canvasNode
    }
    if (input.kind === 'text') {
        return {
            ...common,
            prompt: input.prompt,
            ...(input.node.data.imageDescribe ? {funcCode: 'canvas.text.image_describe'} : {session: input.session}),
            references: input.references.length ? input.references : undefined,
            nodeReferences:
                !input.node.data.imageDescribe && input.nodeReferences?.length ? input.nodeReferences : undefined,
            resultFormat: 'TEXT',
            reasoningEnabled: false,
            includeReasoning: false
        }
    }
    if (input.kind === 'image') {
        const settings = canvasImageParameters(input.node, input.model)
        return {
            ...common,
            prompt: canvasImagePrompt(input.node, input.prompt),
            nodeReferences: input.nodeReferences?.length ? input.nodeReferences : undefined,
            negativePrompt: input.node.data.negativePrompt || undefined,
            size: settings.size,
            expectedImageCount: settings.expectedImageCount,
            references: input.references.length ? input.references : undefined,
            parameters: compactParameters([
                ['aspectRatio', settings.aspectRatio],
                ['styleId', settings.styleId],
                ...settings.outputParameters
            ])
        }
    }
    if (input.kind === 'audio') return {...common, prompt: input.prompt}
    const settings = canvasVideoParameters(input.node, input.prompt, input.model)
    return {
        ...common,
        ...settings,
        nodeReferences: input.nodeReferences?.length ? input.nodeReferences : undefined,
        references: input.references.length ? input.references : undefined
    }
}

export function canvasGenerationTaskMessage(
    task: {
        userMessage?: string | null
        errorMessage?: string | null
    },
    fallback = translateGlobal('components.utils.studio.canvas.generation.f133f05a')
): string {
    return String(task.userMessage || task.errorMessage || fallback).trim() || fallback
}
