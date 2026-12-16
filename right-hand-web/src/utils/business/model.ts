import {translate as translateGlobal} from '@/locales'
import {request} from '@/utils/api'
import {canvasApiPost} from '@/utils/canvas/canvas-api-client'
import {CANVAS_QUOTE_TIMEOUT_MS, canvasQuoteIdentity} from '@/utils/canvas/canvas-quote'
import {normalizeListByFuncGroups} from '@/utils/model-list-by-func-batch'
import {modelSupportsCapability} from '@/utils/model-capability'
import {type ListBurstSlot, runListDedupe, stableRequestKey, unwrap} from '@/utils/business/shared'
import type {
    AgentListGroupVO,
    AgentListRequest,
    ApiEnvelope,
    UserModelListByFuncGroupVO,
    UserModelListByFuncRequest,
    UserModelListItem,
    UserModelListRequest
} from '@/types/business-api'
import {AUTH_TOKEN_STORAGE_KEY} from '@/stores/canvas/storage-keys'

const modelListByFuncInflight = new Map<string, Promise<UserModelListByFuncGroupVO[]>>()
const modelListByFuncBurst: ListBurstSlot<UserModelListByFuncGroupVO[]> = {current: null}

const modelListInflight = new Map<string, Promise<UserModelListItem[]>>()
const modelListBurst: ListBurstSlot<UserModelListItem[]> = {current: null}

const MODEL_CATALOG_BURST_MS = 30_000

const agentListInflight = new Map<string, Promise<AgentListGroupVO[]>>()
const agentListBurst: ListBurstSlot<AgentListGroupVO[]> = {current: null}

let modelSessionToken: string | undefined
let modelSessionGeneration = 0

function modelRequestKey(body: unknown): string {
    const token = typeof window === 'undefined' ? '' : window.localStorage.getItem(AUTH_TOKEN_STORAGE_KEY) || ''
    if (token !== modelSessionToken) {
        modelSessionToken = token
        modelSessionGeneration++
        modelListBurst.current = null
        modelListByFuncBurst.current = null
    }
    return `${modelSessionGeneration}:${stableRequestKey(body)}`
}

export async function userModelList(body: UserModelListRequest = {}): Promise<UserModelListItem[]> {
    const key = modelRequestKey(body)
    return runListDedupe(
        key,
        modelListInflight,
        modelListBurst,
        async () => {
            const res = await request.post<ApiEnvelope<UserModelListItem[]>>('/api/user/model/list', body)
            const data = unwrap(res)
            return Array.isArray(data) ? data : []
        },
        MODEL_CATALOG_BURST_MS
    )
}

export async function canvasUserModelList(
    body: UserModelListRequest = {},
    force = false
): Promise<UserModelListItem[]> {
    const poolCodes = canvasCatalogPools(body)
    if (poolCodes.length > 0) {
        const groups = await canvasUserModelListByFuncCodes(poolCodes, undefined, force)
        const seen = new Set<string>()
        const videoCapability =
            body.modelType === 'video' ? body.generateMode?.trim().toLowerCase().replaceAll('-', '_') : undefined
        return groups.flatMap(({models, defaultModelCode}) => {
            const ordered = [...(models ?? [])]
            const index = ordered.findIndex((model) => model.modelCode === defaultModelCode)
            if (index > 0) ordered.unshift(...ordered.splice(index, 1))
            return ordered.filter((model) => {
                if (videoCapability && !modelSupportsCapability(model, videoCapability)) return false
                if (seen.has(model.modelCode)) return false
                seen.add(model.modelCode)
                return true
            })
        })
    }
    const identity = canvasQuoteIdentity()
    const key = `${identity}:${modelRequestKey(body)}`
    return runListDedupe(
        key,
        modelListInflight,
        modelListBurst,
        async () => {
            const response = await canvasApiPost<UserModelListItem[]>('/api/user/model/list', body, {
                requestTimeoutMs: CANVAS_QUOTE_TIMEOUT_MS
            })
            if (canvasQuoteIdentity() !== identity)
                throw new Error(translateGlobal('components.supporting.utils.business.model.c752eb0a'))
            const data = unwrap(response)
            return Array.isArray(data) ? data : []
        },
        force ? 0 : MODEL_CATALOG_BURST_MS
    )
}

function canvasCatalogPools({modelType, generateMode}: UserModelListRequest): string[] {
    const mode = generateMode?.trim().toLowerCase().replaceAll('-', '_')
    if (modelType === 'text' && (!mode || mode === 'text')) return ['canvas.text.generate']
    if (modelType === 'video') return ['canvas.video.generate']
    return []
}

export async function userModelListByFuncCodes(
    funcCodes: readonly string[],
    scope?: Pick<UserModelListByFuncRequest, 'projectId' | 'episodeId'>
): Promise<UserModelListByFuncGroupVO[]> {
    const codes = [...new Set(funcCodes.map((c) => String(c || '').trim()).filter(Boolean))]
    if (!codes.length) return []
    const body: UserModelListByFuncRequest = {funcCodes: codes}
    const projectId = Number(scope?.projectId)
    if (Number.isFinite(projectId) && projectId > 0) {
        body.projectId = projectId
        if (scope?.episodeId != null && Number.isFinite(Number(scope.episodeId))) {
            body.episodeId = Number(scope.episodeId)
        }
    }
    const key = modelRequestKey({...body, funcCodes: [...codes].sort()})
    return runListDedupe(
        key,
        modelListByFuncInflight,
        modelListByFuncBurst,
        async () => {
            const res = await request.post<ApiEnvelope<UserModelListByFuncGroupVO[] | UserModelListItem[]>>(
                '/api/user/model/listByFunc',
                body
            )
            return normalizeListByFuncGroups(unwrap(res), codes)
        },
        MODEL_CATALOG_BURST_MS
    )
}

export async function canvasUserModelListByFuncCodes(
    funcCodes: readonly string[],
    projectId?: string,
    force = false
): Promise<UserModelListByFuncGroupVO[]> {
    const codes = [...new Set(funcCodes.map((code) => code.trim()).filter(Boolean))]
    if (!codes.length) return []
    const body = {funcCodes: codes, ...(projectId ? {projectId} : {})}
    const identity = canvasQuoteIdentity()
    const key = `${identity}:${modelRequestKey({...body, funcCodes: [...codes].sort()})}`
    return runListDedupe(
        key,
        modelListByFuncInflight,
        modelListByFuncBurst,
        async () => {
            const response = await canvasApiPost<UserModelListByFuncGroupVO[] | UserModelListItem[]>(
                '/api/user/model/listByFunc',
                body,
                {requestTimeoutMs: CANVAS_QUOTE_TIMEOUT_MS}
            )
            if (canvasQuoteIdentity() !== identity)
                throw new Error(translateGlobal('components.supporting.utils.business.model.c752eb0a'))
            return normalizeListByFuncGroups(unwrap(response), codes)
        },
        force ? 0 : MODEL_CATALOG_BURST_MS
    )
}

export async function userModelListByFunc(
    funcCode: string,
    scope?: Pick<UserModelListByFuncRequest, 'projectId' | 'episodeId'>
): Promise<UserModelListItem[]> {
    const normalized = String(funcCode || '').trim()
    if (!normalized) return []
    const groups = await userModelListByFuncCodes([normalized], scope)
    const hit =
        groups.find((g) => String(g.funcCode || '').trim() === normalized) ||
        groups.find((g) => Array.isArray(g.models) && g.models.length > 0)
    return Array.isArray(hit?.models) ? hit!.models! : []
}

export async function agentList(body?: AgentListRequest): Promise<AgentListGroupVO[]> {
    const payload = body ?? {}
    const key = stableRequestKey(payload)
    return runListDedupe(key, agentListInflight, agentListBurst, async () => {
        const res = await request.post<ApiEnvelope<AgentListGroupVO[]>>('/right-hand/agent/list', payload)
        const data = unwrap(res)
        return Array.isArray(data) ? data : []
    })
}
