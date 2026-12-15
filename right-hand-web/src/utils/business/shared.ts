import type {ApiEnvelope, PaginatedListResult} from '@/types/business-api';

export const API_DEFAULT_PAGE_SIZE = 20

export function unwrap<T>(res: ApiEnvelope<T>): T {
    return res.data as T
}

export function extractPageRows<T>(res: unknown): { rows: T[]; total: number } {
    const r = res as Record<string, unknown> | null
    if (!r || typeof r !== 'object') return {rows: [], total: 0}
    const rawData = r.data
    if (Array.isArray(rawData)) {
        const total = typeof r.total === 'number' ? r.total : rawData.length
        return {rows: rawData as T[], total}
    }
    const dataObj =
        rawData && typeof rawData === 'object' && !Array.isArray(rawData)
            ? (rawData as Record<string, unknown>)
            : undefined
    const pickArray = (x: unknown): T[] | null => (Array.isArray(x) ? (x as T[]) : null)
    const rows =
        pickArray(r.rows) ??
        pickArray(dataObj?.rows) ??
        pickArray(dataObj?.list) ??
        pickArray(r.list) ??
        pickArray(dataObj?.records) ??
        pickArray(r.records) ??
        []
    const totalRaw =
        (typeof r.total === 'number' ? r.total : undefined) ??
        (typeof dataObj?.total === 'number' ? (dataObj.total as number) : undefined)
    const total = typeof totalRaw === 'number' ? totalRaw : rows.length
    return {rows, total}
}

export function extractPaginatedResponse<T>(
    res: unknown,
    fallbackPageNum = 1,
    fallbackPageSize = API_DEFAULT_PAGE_SIZE
): PaginatedListResult<T> {
    const {rows, total} = extractPageRows<T>(res)
    const r = res as Record<string, unknown> | null
    const pageNum =
        r && typeof r.pageNum === 'number' && r.pageNum > 0 ? r.pageNum : fallbackPageNum
    const pageSize =
        r && typeof r.pageSize === 'number' && r.pageSize > 0 ? r.pageSize : fallbackPageSize
    return {
        rows,
        total,
        pageNum,
        pageSize,
        hasMore: pageNum * pageSize < total
    }
}

export function extractDataArray<T>(res: unknown): T[] {
    const r = res as Record<string, unknown> | null
    if (!r || typeof r !== 'object') return []
    const d = r.data
    return Array.isArray(d) ? (d as T[]) : []
}

export const OSS_UPLOAD_TIMEOUT_MS = 300000

const API_LIST_BURST_CACHE_MS = 450

export function stableRequestKey(body: unknown): string {
    if (body == null || typeof body !== 'object') return JSON.stringify(body)
    const o = body as Record<string, unknown>
    const keys = Object.keys(o).sort()
    const sorted: Record<string, unknown> = {}
    for (const k of keys) sorted[k] = o[k]
    return JSON.stringify(sorted)
}

export type ListBurstSlot<T> = {
    current: { key: string; data: T; at: number } | null
    entries?: Map<string, { data: T; at: number }>
}

export function runListDedupe<T>(
    key: string,
    inflight: Map<string, Promise<T>>,
    burst: ListBurstSlot<T>,
    fetcher: () => Promise<T>,
    burstMs = API_LIST_BURST_CACHE_MS
): Promise<T> {
    const now = Date.now()
    if (burst.current === null && burst.entries?.size) burst.entries.clear()
    const entries = burst.entries ?? new Map<string, { data: T; at: number }>()
    burst.entries = entries
    const b = entries.get(key) ?? (burst.current?.key === key
        ? {data: burst.current.data, at: burst.current.at}
        : undefined)
    if (b && now - b.at < burstMs) {
        return Promise.resolve(b.data)
    }
    if (b && now - b.at >= burstMs) entries.delete(key)
    const existing = inflight.get(key)
    if (existing) return existing
    const self: { p?: Promise<T> } = {}
    const p = (async () => {
        const data = await fetcher()
        if (inflight.get(key) === self.p) {
            burst.current = {key, data, at: Date.now()}
            entries.delete(key)
            entries.set(key, {data, at: Date.now()})
            while (entries.size > 64) {
                const oldest = entries.keys().next().value
                if (oldest == null) break
                entries.delete(oldest)
            }
        }
        return data
    })().finally(() => {
        if (inflight.get(key) === self.p) inflight.delete(key)
    })
    self.p = p
    inflight.set(key, p)
    return p
}
