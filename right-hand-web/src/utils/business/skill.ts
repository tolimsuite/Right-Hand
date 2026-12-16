import {translate as translateGlobal} from '@/locales'
import type {ApiEnvelope} from '@/types/business-api'
import type {
    UserSkillDefinition,
    UserSkillInputResponseRequest,
    UserSkillRuntimeEventsPage,
    UserSkillRuntimeHistoryPage,
    UserSkillRuntimeHistoryRequest,
    UserSkillRuntimeInvokeRequest,
    UserSkillRuntimeRunHandle
} from '@/types/user-skill'
import {request} from '@/utils/api'
import {type ListBurstSlot, runListDedupe, stableRequestKey} from '@/utils/business/shared'

const catalogInflight = new Map<string, Promise<UserSkillDefinition[]>>()
const catalogBurst: ListBurstSlot<UserSkillDefinition[]> = {current: null}
type MutationSlot<T> = {fingerprint: string; promise: Promise<T>}
const runtimeInvokeInflight = new Map<string, MutationSlot<UserSkillRuntimeRunHandle>>()
const runtimeInputInflight = new Map<string, MutationSlot<UserSkillRuntimeRunHandle>>()
const runtimeDetailInflight = new Map<number, Promise<UserSkillRuntimeRunHandle>>()
const runtimeHistoryInflight = new Map<string, Promise<UserSkillRuntimeHistoryPage>>()
const runtimeHistoryBurst: ListBurstSlot<UserSkillRuntimeHistoryPage> = {current: null}
const runtimeEventsInflight = new Map<string, Promise<UserSkillRuntimeEventsPage>>()
const runtimeCancelInflight = new Map<number, Promise<void>>()

function runMutationOnce<T>(
    map: Map<string, MutationSlot<T>>,
    key: string,
    fingerprint: string,
    task: () => Promise<T>
): Promise<T> {
    const existing = map.get(key)
    if (existing) {
        return existing.fingerprint === fingerprint
            ? existing.promise
            : Promise.reject(new Error(translateGlobal('components.supporting.utils.business.skill.b6868f98')))
    }
    const holder: {promise?: Promise<T>} = {}
    const pending = task().finally(() => {
        if (map.get(key)?.promise === holder.promise) map.delete(key)
    })
    holder.promise = pending
    map.set(key, {fingerprint, promise: pending})
    return pending
}

export function userSkillRuntimeCatalog(force = false): Promise<UserSkillDefinition[]> {
    if (force) catalogBurst.current = null
    const body = {}
    const key = stableRequestKey(body)
    return runListDedupe(key, catalogInflight, catalogBurst, async () => {
        const response = await request.post<ApiEnvelope<UserSkillDefinition[]>>(
            '/api/user/skill/execution/catalog',
            body
        )
        return Array.isArray(response.data) ? response.data : []
    })
}

export function userSkillRuntimeInvoke(body: UserSkillRuntimeInvokeRequest): Promise<UserSkillRuntimeRunHandle> {
    const requestIdentity = {...body, force: undefined}
    const scopeKey = stableRequestKey({
        skillCode: body.skillCode,
        idempotencyKey: body.idempotencyKey
    })
    return runMutationOnce(runtimeInvokeInflight, scopeKey, stableRequestKey(requestIdentity), async () => {
        const response = await request.post<ApiEnvelope<UserSkillRuntimeRunHandle>>(
            '/api/user/skill/execution/invoke',
            body
        )
        if (!response.data?.runId)
            throw new Error(response.msg || translateGlobal('components.supporting.utils.business.skill.5a42d154'))
        return response.data
    })
}

export function userSkillRuntimeRespondInput(body: UserSkillInputResponseRequest): Promise<UserSkillRuntimeRunHandle> {
    const key = `${body.runId}:${body.requestId}:${body.responseKey}`
    return runMutationOnce(runtimeInputInflight, key, stableRequestKey(body), async () => {
        const response = await request.post<ApiEnvelope<UserSkillRuntimeRunHandle>>(
            '/api/user/skill/execution/input/respond',
            body
        )
        if (!response.data?.runId)
            throw new Error(response.msg || translateGlobal('components.supporting.utils.business.skill.983ad6a5'))
        return response.data
    })
}

export function userSkillRuntimeRunDetail(runId: number): Promise<UserSkillRuntimeRunHandle> {
    const existing = runtimeDetailInflight.get(runId)
    if (existing) return existing
    const pending = request
        .post<ApiEnvelope<UserSkillRuntimeRunHandle>>('/api/user/skill/execution/run/detail', {runId})
        .then((response) => {
            if (!response.data?.runId)
                throw new Error(response.msg || translateGlobal('components.supporting.utils.business.skill.81ac8ed4'))
            return response.data
        })
        .finally(() => {
            if (runtimeDetailInflight.get(runId) === pending) runtimeDetailInflight.delete(runId)
        })
    runtimeDetailInflight.set(runId, pending)
    return pending
}

export function userSkillRuntimeRunHistory(body: UserSkillRuntimeHistoryRequest): Promise<UserSkillRuntimeHistoryPage> {
    const key = stableRequestKey(body)
    return runListDedupe(key, runtimeHistoryInflight, runtimeHistoryBurst, async () => {
        const response = await request.post<ApiEnvelope<UserSkillRuntimeHistoryPage>>(
            '/api/user/skill/execution/run/history',
            body
        )
        return {
            data: Array.isArray(response.data?.data) ? response.data.data : [],
            hasMore: response.data?.hasMore === true
        }
    })
}

export function userSkillRuntimeRunEvents(runId: number, afterSeq = 0): Promise<UserSkillRuntimeEventsPage> {
    const key = stableRequestKey({runId, afterSeq})
    const existing = runtimeEventsInflight.get(key)
    if (existing) return existing
    const pending = request
        .post<ApiEnvelope<UserSkillRuntimeEventsPage>>('/api/user/skill/execution/run/events', {runId, afterSeq})
        .then((response) => {
            if (!response.data?.run?.runId)
                throw new Error(response.msg || translateGlobal('components.supporting.utils.business.skill.3d206bc3'))
            return {
                data: Array.isArray(response.data.data) ? response.data.data : [],
                run: response.data.run
            }
        })
        .finally(() => {
            if (runtimeEventsInflight.get(key) === pending) runtimeEventsInflight.delete(key)
        })
    runtimeEventsInflight.set(key, pending)
    return pending
}

export function userSkillRuntimeRunCancel(runId: number): Promise<void> {
    const existing = runtimeCancelInflight.get(runId)
    if (existing) return existing
    const pending = request
        .post<ApiEnvelope<unknown>>('/api/user/skill/execution/run/cancel', {runId})
        .then(() => undefined)
        .finally(() => {
            if (runtimeCancelInflight.get(runId) === pending) runtimeCancelInflight.delete(runId)
        })
    runtimeCancelInflight.set(runId, pending)
    return pending
}
