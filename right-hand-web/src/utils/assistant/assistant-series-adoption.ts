import {translate as translateGlobal} from '@/locales'
import type {
    PendingSeriesAdoption,
    SeriesCapabilities,
    SeriesCapabilityRequest,
    SeriesCommit,
    SeriesReceipt,
    SeriesScope
} from '../../types/assistant-series'

function row(value: unknown): Record<string, unknown> {
    if (!value || typeof value !== 'object' || Array.isArray(value))
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.7429a6b8'))
    return value as Record<string, unknown>
}

function id(value: unknown): string {
    if (typeof value !== 'string' || !/^[1-9][0-9]{0,18}$/.test(value) || BigInt(value) > 9223372036854775807n)
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.1cb69778'))
    return value
}

function text(value: unknown, max = 512): string {
    if (typeof value !== 'string' || !value.trim() || value.length > max)
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.bab7b894'))
    return value
}

function hash(value: unknown): string {
    if (typeof value !== 'string' || !/^[0-9a-f]{64}$/.test(value))
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.6d0cd4da'))
    return value
}

function integer(value: unknown, min = 0): number {
    if (typeof value !== 'number' || !Number.isSafeInteger(value) || value < min)
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.c6fbb7de'))
    return value
}

function optional(value: unknown, max = 4000): string | null {
    if (value == null) return null
    if (typeof value !== 'string' || value.length > max)
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.6ca6ca75'))
    return value
}

function validateScope(scope: SeriesScope): void {
    id(scope.actorId)
    id(scope.sessionId)
    id(scope.projectId)
    if (scope.moduleCode !== 'SCREENWRITER' || scope.episodeId !== '0')
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.fa7fa97c'))
}

export function validateSeriesRequest(request: SeriesCapabilityRequest): void {
    id(request.sessionId)
    if (request.mode === 'UPDATE_EXISTING') {
        if (
            !Array.isArray(request.items) ||
            request.items.length < 1 ||
            request.items.length > 100 ||
            'artifactId' in request ||
            'episodeKeyword' in request
        )
            throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.ff7cc658'))
        const episodes = new Set<string>()
        for (const item of request.items) {
            id(item.artifactId)
            id(item.episodeId)
            if (episodes.has(item.episodeId))
                throw new Error(
                    translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.7cf3209e')
                )
            episodes.add(item.episodeId)
        }
    } else if (request.mode === 'APPEND_NEW') {
        id(request.artifactId)
        optional(request.episodeKeyword, 100)
        if ('items' in request)
            throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.6d960e05'))
    } else throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.34e8db73'))
}

export function verifySeriesCapabilities(
    value: unknown,
    request: SeriesCapabilityRequest,
    scope: SeriesScope
): SeriesCapabilities {
    validateScope(scope)
    validateSeriesRequest(request)
    const data = row(value)
    if (
        request.sessionId !== scope.sessionId ||
        data.schemaVersion !== 'assistant-series-adoption-capabilities/v1' ||
        data.mode !== request.mode ||
        id(data.projectId) !== scope.projectId ||
        typeof data.allowed !== 'boolean' ||
        !Array.isArray(data.items)
    )
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.73d5c37a'))
    const limit = request.mode === 'APPEND_NEW' ? 200 : 100
    if (data.items.length > limit || (data.allowed && !data.items.length))
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.bef6de36'))
    const episodes = new Set<string>()
    let previousEnd = -1
    const items = data.items.map((value, index) => {
        const item = row(value),
            artifactId = id(item.artifactId),
            start = integer(item.sourceCharStart),
            end = integer(item.sourceCharEnd),
            effective = integer(item.effectiveCharCount)
        if (
            integer(item.itemIndex) !== index ||
            end < start ||
            effective > 10000 ||
            (item.allowed !== true && item.allowed !== false)
        )
            throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.1ba91924'))
        const episodeId = item.episodeId == null ? null : id(item.episodeId),
            currentTargetRevision = optional(item.currentTargetRevision, 128)
        if (request.mode === 'UPDATE_EXISTING') {
            const expected = request.items[index]
            if (
                !expected ||
                episodeId !== expected.episodeId ||
                artifactId !== expected.artifactId ||
                !currentTargetRevision ||
                episodes.has(episodeId)
            )
                throw new Error(
                    translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.2742e87d')
                )
            episodes.add(episodeId)
        } else {
            if (
                artifactId !== request.artifactId ||
                episodeId !== null ||
                currentTargetRevision !== null ||
                start < previousEnd
            )
                throw new Error(
                    translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.f23f205e')
                )
            previousEnd = end
        }
        return {
            itemIndex: index,
            artifactId,
            artifactRef: text(item.artifactRef),
            artifactContentHash: hash(item.artifactContentHash),
            segmentContentHash: hash(item.segmentContentHash),
            episodeId,
            episodeNo: integer(item.episodeNo, 1),
            currentTargetRevision,
            proposedTitle: optional(item.proposedTitle),
            proposedDescription: optional(item.proposedDescription),
            sourceCharStart: start,
            sourceCharEnd: end,
            effectiveCharCount: effective,
            allowed: item.allowed as boolean,
            reason: optional(item.reason)
        }
    })
    if (request.mode === 'UPDATE_EXISTING' && data.allowed && items.length !== request.items.length)
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.d47da337'))
    if (data.allowed && items.some((item) => !item.allowed || !item.effectiveCharCount))
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.29e899d4'))
    const snapshot = optional(data.splitCapabilitySnapshot, 180000)
    if (
        request.mode === 'APPEND_NEW' &&
        data.allowed &&
        (!snapshot ||
            !/^[A-Za-z0-9_-]+$/.test(snapshot) ||
            !data.splitterContractVersion ||
            items.some((item) => item.artifactContentHash !== items[0]?.artifactContentHash) ||
            items.reduce((sum, item) => sum + item.effectiveCharCount, 0) > 100000)
    )
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.3d7a59e8'))
    if (request.mode === 'UPDATE_EXISTING' && snapshot !== null)
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.a8cf375e'))
    return {
        schemaVersion: 'assistant-series-adoption-capabilities/v1',
        mode: request.mode,
        projectId: scope.projectId,
        projectEpisodeSetDigest: hash(data.projectEpisodeSetDigest),
        capabilityDigest: hash(data.capabilityDigest),
        splitterContractVersion: optional(data.splitterContractVersion),
        splitCapabilitySnapshot: snapshot,
        allowed: data.allowed as boolean,
        reason: optional(data.reason),
        items
    }
}

export function seriesCommitFromPreview(
    scope: SeriesScope,
    preview: SeriesCapabilities,
    clientRequestId: string
): SeriesCommit {
    validateScope(scope)
    text(clientRequestId, 64)
    if (
        !preview.allowed ||
        !preview.items.length ||
        preview.items.some((item) => !item.allowed) ||
        preview.projectId !== scope.projectId
    )
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.c7ec0120'))
    const base = {
        sessionId: scope.sessionId,
        capabilityDigest: preview.capabilityDigest,
        expectedProjectEpisodeSetDigest: preview.projectEpisodeSetDigest,
        clientRequestId
    }
    if (preview.mode === 'APPEND_NEW') {
        if (!preview.splitCapabilitySnapshot || preview.items.length > 200)
            throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.d3ed136e'))
        return {
            ...base,
            mode: preview.mode,
            artifactId: preview.items[0].artifactId,
            artifactContentHash: preview.items[0].artifactContentHash,
            splitCapabilitySnapshot: preview.splitCapabilitySnapshot
        }
    }
    if (preview.items.length > 100)
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.52c111fc'))
    return {
        ...base,
        mode: preview.mode,
        items: preview.items.map((item) => {
            if (!item.episodeId || !item.currentTargetRevision)
                throw new Error(
                    translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.75c9b9d3')
                )
            return {
                artifactId: item.artifactId,
                artifactContentHash: item.artifactContentHash,
                episodeId: item.episodeId,
                expectedTargetRevision: item.currentTargetRevision
            }
        })
    }
}

export function verifySeriesReceipt(value: unknown, pending: PendingSeriesAdoption): SeriesReceipt {
    const data = row(value),
        request = pending.request,
        preview = pending.preview
    if (
        data.schemaVersion !== 'assistant-series-adoption-receipt/v1' ||
        id(data.sessionId) !== pending.scope.sessionId ||
        data.clientRequestId !== request.clientRequestId ||
        data.mode !== request.mode ||
        id(data.projectId) !== pending.scope.projectId ||
        data.beforeEpisodeSetDigest !== request.expectedProjectEpisodeSetDigest ||
        !Array.isArray(data.items) ||
        data.items.length !== preview.items.length
    )
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.f231a486'))
    const episodes = new Set<string>(),
        adoptions = new Set<string>()
    const items = data.items.map((value, index) => {
        const item = row(value),
            expected = preview.items[index],
            episodeId = id(item.episodeId),
            adoptionId = id(item.adoptionId)
        if (
            item.itemIndex !== index ||
            id(item.artifactId) !== expected.artifactId ||
            item.artifactRef !== expected.artifactRef ||
            hash(item.artifactContentHash) !== expected.artifactContentHash ||
            hash(item.segmentContentHash) !== expected.segmentContentHash ||
            item.sourceCharStart !== expected.sourceCharStart ||
            item.sourceCharEnd !== expected.sourceCharEnd ||
            item.episodeNo !== expected.episodeNo ||
            episodes.has(episodeId) ||
            adoptions.has(adoptionId)
        )
            throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.6b067b83'))
        episodes.add(episodeId)
        adoptions.add(adoptionId)
        const previous = optional(item.previousTargetRevision, 128),
            createdEpisodeId = item.createdEpisodeId == null ? null : id(item.createdEpisodeId),
            createdScriptId = item.createdScriptId == null ? null : id(item.createdScriptId)
        if (item.targetObjectId !== 'project:' + pending.scope.projectId + ':episode:' + episodeId || !createdScriptId)
            throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.9d1c40b9'))
        if (
            (request.mode === 'UPDATE_EXISTING' &&
                (episodeId !== expected.episodeId ||
                    previous !== expected.currentTargetRevision ||
                    createdEpisodeId !== null)) ||
            (request.mode === 'APPEND_NEW' && (createdEpisodeId !== episodeId || !createdScriptId))
        )
            throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.8c1eb916'))
        return {
            itemIndex: index,
            adoptionId,
            artifactId: expected.artifactId,
            artifactRef: expected.artifactRef,
            artifactContentHash: expected.artifactContentHash,
            segmentContentHash: expected.segmentContentHash,
            targetObjectId: text(item.targetObjectId),
            episodeId,
            episodeNo: integer(item.episodeNo, 1),
            previousTargetRevision: previous,
            targetRevision: text(item.targetRevision, 128),
            createdEpisodeId,
            createdScriptId,
            sourceCharStart: expected.sourceCharStart,
            sourceCharEnd: expected.sourceCharEnd
        }
    })
    return {
        schemaVersion: 'assistant-series-adoption-receipt/v1',
        commandId: id(data.commandId),
        sessionId: pending.scope.sessionId,
        clientRequestId: request.clientRequestId,
        mode: request.mode,
        projectId: pending.scope.projectId,
        beforeEpisodeSetDigest: hash(data.beforeEpisodeSetDigest),
        afterEpisodeSetDigest: hash(data.afterEpisodeSetDigest),
        items
    }
}

export function verifyPendingSeriesAdoption(value: PendingSeriesAdoption): PendingSeriesAdoption {
    if (value.schemaVersion !== 1)
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.070cd52c'))
    const preview = verifySeriesCapabilities(value.preview, value.preparedRequest, value.scope)
    const expected = seriesCommitFromPreview(value.scope, preview, value.request.clientRequestId)
    if (JSON.stringify(expected) !== JSON.stringify(value.request))
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.e29982fb'))
    return structuredClone(value)
}

export function seriesOperationFromCommand(body: Record<string, unknown>): PendingSeriesAdoption {
    const operation = verifyPendingSeriesAdoption(body.seriesOperation as PendingSeriesAdoption)
    if (body.clientRequestId !== operation.request.clientRequestId || body.sessionId !== operation.scope.sessionId)
        throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.adoption.21627ae8'))
    return operation
}

const unresolvedSeriesErrors = new Set([
    'SERIES_COMMAND_REUSED',
    'SERIES_COMMAND_TYPE_CONFLICT',
    'SERIES_COMMAND_IN_PROGRESS',
    'SERIES_COMMAND_FAILED',
    'SERIES_COMMAND_COLLISION_UNKNOWN',
    'SERIES_COMMAND_STATE_INVALID',
    'SERIES_COMMAND_RECEIPT_INVALID',
    'SERIES_ADOPTION_RECEIPT_INVALID'
])
export const seriesRejectionRemainsUnresolved = (errorCode: string) => unresolvedSeriesErrors.has(errorCode)
