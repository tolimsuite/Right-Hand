import {translate as translateGlobal} from '@/locales'
import type {AssistantTransport} from '@/utils/business/assistant'
import type {SeriesCapabilityRequest, SeriesCommit} from '../../types/assistant-series'
import {assistantDigest, coordinateAssistantRequest} from '@/utils/assistant/assistant-request-coordinator'
import {validateSeriesRequest} from './assistant-series-adoption'

export function createAssistantSeriesApi(transport: AssistantTransport) {
    const identity = transport.identityKey(),
        root = '/api/user/assistant/artifact/adoption/series'
    const post = async (path: string, body: unknown): Promise<unknown> => {
        if (identity !== transport.identityKey())
            throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.api.93360f0c'))
        const result = await transport.post<unknown>(path, body)
        if (identity !== transport.identityKey())
            throw new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.api.93360f0c'))
        if ((result.code !== 200 && result.code !== 0) || result.data == null) throw result
        return result.data
    }
    return {
        capabilities: (request: SeriesCapabilityRequest): Promise<unknown> => {
            validateSeriesRequest(request)
            const body = structuredClone(request),
                path = root + '/capabilities'
            return coordinateAssistantRequest({
                key: transport.kind + ':' + identity + ':' + path + ':' + assistantDigest(body),
                body,
                cacheMs: 0,
                execute: () => post(path, body)
            })
        },
        commit: (request: SeriesCommit): Promise<unknown> => {
            if (
                typeof request.clientRequestId !== 'string' ||
                !request.clientRequestId.trim() ||
                request.clientRequestId.length > 64
            )
                return Promise.reject(
                    new Error(translateGlobal('components.supporting.utils.assistant.assistant.series.api.33cf00f7'))
                )
            const body = structuredClone(request)
            return coordinateAssistantRequest({
                key: transport.kind + ':' + identity + ':' + root + ':' + request.clientRequestId,
                body,
                cacheMs: 0,
                execute: () => post(root, body)
            })
        }
    }
}
