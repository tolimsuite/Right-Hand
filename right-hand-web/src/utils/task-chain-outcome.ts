import {translate as translateGlobal} from '@/locales'

export interface TaskChainFailure {
    message: string
    childTaskType?: string
}

export function parseTaskResultPayload(payload: unknown): Record<string, unknown> | null {
    let current = payload
    for (let depth = 0; depth < 2 && typeof current === 'string'; depth++) {
        const text = current.trim()
        if (!text) return null
        try {
            current = JSON.parse(text)
        } catch {
            return null
        }
    }
    if (!current || typeof current !== 'object' || Array.isArray(current)) return null
    return current as Record<string, unknown>
}

export function parseTaskChainFailure(payload: unknown): TaskChainFailure | null {
    const data = parseTaskResultPayload(payload)
    if (!data || data.chainFailed !== true) return null
    const message =
        String(data.chainMessage ?? '').trim() ||
        translateGlobal('components.supporting.utils.task.chain.outcome.f7a3b9a7')
    const childTaskType = String(data.chainChildTaskType ?? '').trim()
    return {
        message,
        ...(childTaskType ? {childTaskType} : {})
    }
}
