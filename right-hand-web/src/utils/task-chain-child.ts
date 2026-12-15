import {parseTaskResultPayload} from '@/utils/task-chain-outcome'


function pushPositiveId(ids: number[], raw: unknown) {
    const n = Number(raw)
    if (Number.isFinite(n) && n > 0) ids.push(n)
}

export function extractChainChildTaskIds(payload: unknown): number[] {
    const o = parseTaskResultPayload(payload)
    if (!o) return []
    const ids: number[] = []

    if (Array.isArray(o.chainChildTaskIds)) {
        for (const v of o.chainChildTaskIds) pushPositiveId(ids, v)
    }
    if (!ids.length && o.chainChildTaskId != null) {
        pushPositiveId(ids, o.chainChildTaskId)
    }
    return [...new Set(ids)]
}

export function extractChainChildTaskIdsFromTaskDetail(
    detail: {
        resultData?: string | null
    } | null
): number[] {
    if (!detail) return []
    return extractChainChildTaskIds(detail.resultData ?? null)
}
