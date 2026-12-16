import {translate as translateGlobal} from '@/locales'
import {canvasModelPromptPolicy} from './canvas-model-input-validation'
import type {CanvasResource} from '@/types/canvas-api'
import type {UserModelListItem} from '@/types/business-api'
import type {UserGenerationKind} from '@/types/generation-api'
import type {CanvasNode} from '@/types'
import {modelForCapability} from '@/utils/model-capability'
import {canvasResourceMatchesNodeMedia} from '@/utils/canvas/canvas-current-result-resource'
import {
    assertCanvasReferenceTransport,
    buildCanvasGenerationReferences,
    buildCanvasGenerationRequest,
    buildCanvasTextNodeReferences,
    type CanvasGenerationMediaType,
    type CanvasGenerationReferenceCandidate,
    canvasGenerationReferenceRole,
    prepareCanvasVideoGenerationReferences,
    validateCanvasGenerationReferenceLimits
} from './canvas-generation'
import {canvasGenerationCapability, resolveCanvasVideoCapability} from './canvas-generation-models'
import {canvasVideoLinkedRefs, canvasVideoNodeLinks} from './canvas-video-linked-nodes'
import {planStoryboardCompositionSubmit} from './storyboard-composition-submit'

export type CanvasQuoteSnapshot = {
    projectId: string
    workspaceId: string
    nodes: readonly CanvasNode[]
    edges?: readonly {source: string; target: string; data?: {kind?: string | null} | null}[]
    resource: (id: string) => CanvasResource | undefined
    version: (id: string) => number | undefined
}

export class CanvasQuoteReferenceNotReadyError extends Error {
    readonly requiresPreparation = true
}

function resourceId(value: unknown): string | undefined {
    const id = String(value ?? '')
    return /^\d+$/.test(id) && id !== '0' ? id : undefined
}

export function buildCanvasGenerationQuote(input: {
    kind: UserGenerationKind
    node: CanvasNode
    model: UserModelListItem
    prompt: string
    snapshot: CanvasQuoteSnapshot
    sessionId?: string | null
}) {
    const {kind, node, model, snapshot} = input
    if (kind === 'audio') throw new Error(translateGlobal('components.utils.studio.canvas.generation.quote.e4ddf1dd'))
    let inputPrompt = input.prompt
    if (kind === 'image' && node.data.storyboardCompositionId) {
        const planned = planStoryboardCompositionSubmit({node, userPrompt: inputPrompt})
        if ('error' in planned) throw new Error(planned.error)
        inputPrompt = planned.finalPrompt
    }
    const candidates: CanvasGenerationReferenceCandidate[] = []
    const textCandidates: Array<{objectId: string; expectedVersion: number; title: string}> = []
    const fromNode = (source: CanvasNode | undefined, wanted: CanvasGenerationMediaType) => {
        if (!source) return undefined
        const ids = [source.data.canvasPrimaryResourceId, ...(source.data.canvasResourceIds ?? [])]
        return ids
            .map(resourceId)
            .filter((id): id is string => Boolean(id))
            .map(snapshot.resource)
            .find(
                (resource) =>
                    resource?.mediaType === wanted &&
                    (!source.data.mediaUrl || canvasResourceMatchesNodeMedia(resource, source.data))
            )
    }
    const requireResource = (resource: CanvasResource | undefined, title: string, wanted: string) => {
        if (!resource || resource.mediaType !== wanted || !resourceId(resource.resourceId)) {
            throw new CanvasQuoteReferenceNotReadyError(
                translateGlobal('components.utils.studio.canvas.generation.quote.fe1137b3', {p0: title ?? ''})
            )
        }
        return resource
    }
    if (kind === 'image' && node.data.mediaUrl) {
        const resource = requireResource(
            fromNode(node, 'IMAGE'),
            translateGlobal('components.utils.studio.canvas.generation.quote.41fe4f75'),
            'IMAGE'
        )
        candidates.push({
            resourceId: String(resource.resourceId),
            title: translateGlobal('components.utils.studio.canvas.generation.quote.41fe4f75'),
            mediaType: 'IMAGE'
        })
    }
    if (kind === 'text' && node.data.imageDescribe) {
        const source = snapshot.nodes.find((item) => item.id === node.data.imageDescribe?.sourceNodeId)
        const resource = requireResource(
            fromNode(source, 'IMAGE'),
            translateGlobal('components.utils.studio.canvas.generation.quote.728e2833'),
            'IMAGE'
        )
        candidates.push({
            resourceId: String(resource.resourceId),
            title: translateGlobal('components.utils.studio.canvas.generation.quote.728e2833'),
            mediaType: 'IMAGE'
        })
    }
    const linkedVideoRefs =
        kind === 'video' || kind === 'image'
            ? canvasVideoLinkedRefs({node, nodes: snapshot.nodes, edges: snapshot.edges})
            : undefined
    const composerRefs = linkedVideoRefs ?? node.data.composerRefs ?? []
    for (const ref of node.data.imageDescribe ? [] : composerRefs) {
        if (ref.kind === 'library' && ref.mediaKind === 'text') continue
        if (ref.inputError) throw new CanvasQuoteReferenceNotReadyError(ref.inputError)
        const wanted = ref.mediaKind === 'text' ? 'DOCUMENT' : ref.mediaKind.toUpperCase()
        if (!(ref.mediaKind === 'text' && ref.nodeId))
            assertCanvasReferenceTransport(kind, ref.mediaKind.toUpperCase(), ref.title)
        const source = snapshot.nodes.find((item) => item.id === ref.nodeId)
        if (ref.nodeId && ref.mediaKind === 'text') {
            const version = snapshot.version(ref.nodeId)
            if (source?.data.kind !== 'text' || !version)
                throw new CanvasQuoteReferenceNotReadyError(
                    translateGlobal('components.utils.studio.canvas.generation.quote.769fe5fe', {p0: ref.title ?? ''})
                )
            textCandidates.push({objectId: ref.nodeId, expectedVersion: version, title: ref.title})
            continue
        }
        const directId = ref.kind === 'asset' || ref.kind === 'library' ? undefined : resourceId(ref.assetId)
        const resource = requireResource(
            directId ? snapshot.resource(directId) : fromNode(source, wanted as CanvasGenerationMediaType),
            ref.title,
            wanted
        )
        candidates.push({
            resourceId: String(resource.resourceId),
            title: ref.title,
            mediaType: resource.mediaType as CanvasGenerationMediaType,
            role: canvasGenerationReferenceRole(kind, node, ref, resource.mediaType)
        })
    }
    const prepared = buildCanvasGenerationReferences({kind, prompt: inputPrompt, candidates})
    if (new Set(textCandidates.map((item) => item.objectId)).size > 20)
        throw new CanvasQuoteReferenceNotReadyError(
            translateGlobal('components.utils.studio.canvas.generation.quote.19212483')
        )
    const textNodes = textCandidates.length
        ? buildCanvasTextNodeReferences({
              prompt: prepared.prompt,
              candidates: textCandidates,
              usedMentions: prepared.references.map((ref) => ref.mention)
          })
        : undefined
    const submittedIds = new Set(prepared.references.map((ref) => ref.resourceId))
    const hasImageReference = candidates.some((item) => item.mediaType === 'IMAGE' && submittedIds.has(item.resourceId))
    let capabilityCode: string | undefined
    if (kind === 'text') {
        capabilityCode = model.capabilityCode || undefined
        validateCanvasGenerationReferenceLimits(model, capabilityCode ?? '', prepared.references, candidates)
    } else if (kind === 'video') {
        const videoCapability = resolveCanvasVideoCapability({
            node,
            model,
            links: canvasVideoNodeLinks(linkedVideoRefs ?? [])
        })
        capabilityCode = videoCapability
        prepareCanvasVideoGenerationReferences(videoCapability, model, prepared.references, candidates)
    } else {
        capabilityCode = canvasGenerationCapability(kind, hasImageReference)
        validateCanvasGenerationReferenceLimits(model, capabilityCode, prepared.references, candidates)
    }
    const prompt = textNodes?.prompt ?? prepared.prompt
    return buildCanvasGenerationRequest({
        kind,
        node,
        model: kind === 'video' && capabilityCode ? modelForCapability(model, capabilityCode) : model,
        projectId: snapshot.projectId,
        workspaceId: snapshot.workspaceId,
        clientRequestId: 'canvas_quote_preview',
        capabilityCode,
        prompt:
            prompt.trim() || canvasModelPromptPolicy(model, capabilityCode).optional
                ? prompt
                : kind === 'image'
                  ? translateGlobal('components.utils.studio.canvas.generation.quote.ab4c98e3')
                  : kind === 'video'
                    ? translateGlobal('components.utils.studio.canvas.generation.quote.cf9c3c3d')
                    : prompt,
        references: prepared.references,
        nodeReferences: textNodes?.nodeReferences,
        session: kind === 'text' && input.sessionId ? {sessionId: input.sessionId} : undefined
    })
}
