import {translate as translateGlobal} from '@/locales'
import type {
    AssistantArtifactChunk,
    AssistantArtifactContent,
    AssistantArtifactDetail,
    AssistantArtifactMedia,
    AssistantArtifactSummary,
    AssistantSourceContent,
    AssistantSourceManifest,
    AssistantSourceRevision
} from '@/types/assistant-artifact'
import {assistantSha256} from './assistant-sha256'

export function assistantArtifactTitle(artifact: AssistantArtifactSummary): string {
    return typeof artifact.metadata?.title === 'string' && artifact.metadata.title.trim()
        ? artifact.metadata.title
        : artifact.logicalArtifactId
}

const artifactLabelKeys: Record<string, string> = {
    IMAGE: 'components.supporting.assistant.artifact.type.image',
    VIDEO: 'components.supporting.assistant.artifact.type.video',
    AUDIO: 'components.supporting.assistant.artifact.type.audio',
    MUSIC: 'components.supporting.assistant.artifact.type.music',
    OUTLINE: 'components.supporting.assistant.artifact.type.outline',
    SCREENPLAY: 'components.supporting.assistant.artifact.type.screenplay',
    ADAPTATION_NOTES: 'components.supporting.assistant.artifact.type.adaptation_notes',
    REVIEW_REPORT: 'components.supporting.assistant.artifact.type.review_report',
    STORY_BIBLE: 'components.supporting.assistant.artifact.type.story_bible',
    EPISODE_PLAN: 'components.supporting.assistant.artifact.type.episode_plan',
    SOURCE_INDEX: 'components.supporting.assistant.artifact.type.source_index',
    FINALIZED: 'components.supporting.assistant.artifact.status.finalized',
    DRAFT: 'components.supporting.assistant.artifact.status.draft',
    REVIEWED: 'components.supporting.assistant.artifact.status.reviewed',
    UNREVIEWED: 'components.supporting.assistant.artifact.status.unreviewed',
    PENDING: 'components.supporting.assistant.artifact.status.pending',
    APPROVED: 'components.supporting.assistant.artifact.status.approved',
    REJECTED: 'components.supporting.assistant.artifact.status.rejected',
    PASS: 'components.supporting.assistant.artifact.review.pass',
    PASS_WITH_NOTES: 'components.supporting.assistant.artifact.review.pass_with_notes',
    FAIL: 'components.supporting.assistant.artifact.review.fail',
    INFO: 'components.supporting.assistant.artifact.review.info',
    WARNING: 'components.supporting.assistant.artifact.review.warning',
    ERROR: 'components.supporting.assistant.artifact.review.error',
    BLOCKER: 'components.supporting.assistant.artifact.review.blocker'
}

export function assistantArtifactLabel(value: string): string {
    const key = artifactLabelKeys[value]
    return key ? translateGlobal(key) : value
}

export async function assistantTextHash(text: string): Promise<string> {
    return assistantSha256(new TextEncoder().encode(text))
}

export async function mergeAssistantArtifactContent(
    detail: AssistantArtifactDetail,
    previous: AssistantArtifactChunk[],
    page: AssistantArtifactContent
) {
    if (page.artifactId !== detail.artifactId || page.contentHash !== detail.contentHash)
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.artifacts.937afb56'))
    return mergeAssistantTextContent(detail, previous, page, detail.status === 'FINALIZED')
}

async function mergeAssistantTextContent(
    detail: {
        contentHash: string
        chunkCount: number
        charCount: number | null
    },
    previous: AssistantArtifactChunk[],
    page: Pick<AssistantArtifactContent, 'chunks' | 'nextAfterChunkIndex' | 'complete'>,
    completeAllowed: boolean
) {
    const chunks = [...previous]
    for (const chunk of page.chunks) {
        if (
            !Number.isSafeInteger(chunk.chunkIndex) ||
            chunk.chunkIndex < 0 ||
            typeof chunk.content !== 'string' ||
            !Number.isSafeInteger(chunk.charStart) ||
            !Number.isSafeInteger(chunk.charEnd) ||
            chunk.charEnd - chunk.charStart !== chunk.content.length ||
            chunk.charCount !== chunk.content.length
        )
            throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.artifacts.59e7b5b4'))
        if ((await assistantTextHash(chunk.content)) !== chunk.contentHash)
            throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.artifacts.52100512'))
        if (chunk.chunkIndex < chunks.length) {
            const old = chunks[chunk.chunkIndex]
            if (
                old.contentHash !== chunk.contentHash ||
                old.charStart !== chunk.charStart ||
                old.charEnd !== chunk.charEnd
            )
                throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.artifacts.28ba6952'))
            continue
        }
        if (chunk.chunkIndex !== chunks.length || chunk.charStart !== (chunks.at(-1)?.charEnd || 0))
            throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.artifacts.1c1ad46f'))
        chunks.push(chunk)
    }
    const last = chunks.at(-1)?.chunkIndex ?? -1
    const nextAfterChunkIndex = page.nextAfterChunkIndex ?? -1
    if (!Number.isSafeInteger(nextAfterChunkIndex) || nextAfterChunkIndex !== last)
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.artifacts.f8b75826'))
    if (page.complete) {
        if (
            !completeAllowed ||
            chunks.length !== detail.chunkCount ||
            (chunks.at(-1)?.charEnd || 0) !== detail.charCount ||
            (await assistantTextHash(chunks.map((chunk) => chunk.content).join(''))) !== detail.contentHash
        )
            throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.artifacts.92d13463'))
    }
    return {chunks, nextAfterChunkIndex, complete: page.complete}
}

export function isAssistantMediaArtifact(artifact: Pick<AssistantArtifactSummary, 'artifactType'>): boolean {
    return ['IMAGE', 'VIDEO', 'AUDIO', 'MUSIC'].includes(artifact.artifactType)
}

export function verifyAssistantArtifactMedia(
    detail: AssistantArtifactDetail,
    media: AssistantArtifactMedia
): AssistantArtifactMedia {
    if (
        !isAssistantMediaArtifact(detail) ||
        detail.status !== 'FINALIZED' ||
        media.artifactId !== detail.artifactId ||
        media.artifactType !== detail.artifactType ||
        media.contentHash !== detail.contentHash ||
        media.archiveStatus !== 'ARCHIVED' ||
        media.contentHashKind !== 'MEDIA_ARCHIVE_RECEIPT_SHA256' ||
        media.creativeQualityVerified !== false ||
        !media.mediaTaskId
    )
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.artifacts.f09b3f20'))
    let url: URL
    try {
        url = new URL(media.resourceUrl)
    } catch {
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.artifacts.fdb719c1'))
    }
    if (!['https:', 'http:'].includes(url.protocol) || url.username || url.password)
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.artifacts.bd120f5e'))
    return media
}

export function mergeAssistantSourceContent(
    source: AssistantSourceRevision,
    previous: AssistantArtifactChunk[],
    page: AssistantSourceContent
) {
    if (
        page.sourceRevisionId !== source.sourceRevisionId ||
        page.sourceKind !== source.sourceKind ||
        page.sourceObjectId !== source.sourceObjectId ||
        page.sourceRevision !== source.sourceRevision ||
        page.contentHash !== source.contentHash ||
        page.chunkCount !== source.chunkCount
    )
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.artifacts.aad2f17a'))
    return mergeAssistantTextContent(source, previous, page, source.status === 'ACTIVE')
}

export function verifyAssistantSourceManifest(runId: string, value: AssistantSourceManifest): AssistantSourceManifest {
    const id = (item: unknown, zero = false) =>
        typeof item === 'string' && (zero ? /^(0|[1-9][0-9]*)$/ : /^[1-9][0-9]*$/).test(item)
    if (
        !value ||
        value.runId !== runId ||
        !Number.isSafeInteger(value.runRevision) ||
        value.runRevision < 0 ||
        !/^[0-9a-f]{64}$/.test(value.contextDigest) ||
        typeof value.runStatus !== 'string' ||
        !Array.isArray(value.allowedActions) ||
        value.allowedActions.some((action) => typeof action !== 'string') ||
        !Array.isArray(value.items)
    )
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.artifacts.402569fa'))
    for (const item of value.items) {
        if (
            !item ||
            !['SCRIPT', 'DOCUMENT'].includes(item.kind) ||
            item.access !== 'READ' ||
            (item.kind === 'SCRIPT'
                ? !id(item.scriptId) || !id(item.projectId) || !id(item.episodeId, true)
                : !id(item.documentId) || !id(item.projectId, true) || item.selection !== null) ||
            !id(item.version) ||
            !/^[0-9a-f]{64}$/.test(item.contentHash) ||
            (item.selection !== null && (typeof item.selection !== 'object' || Array.isArray(item.selection))) ||
            !(
                (item.snapshotStatus === 'ACTIVE' && item.nextAction === 'READ_SOURCE' && id(item.sourceRevisionId)) ||
                (item.snapshotStatus === 'NOT_INGESTED' &&
                    item.nextAction === 'WAIT_FOR_AGENT_INGEST' &&
                    item.sourceRevisionId === null)
            )
        ) {
            throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.artifacts.fbd80e6c'))
        }
    }
    return value
}
