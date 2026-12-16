import {translate as translateGlobal} from '@/locales'

export interface FormImageBatchCompleteData {
    totalCount?: number
    successCount?: number
    failCount?: number
    successItems?: unknown[]
    failedItems?: Array<{formId?: number; assetId?: number; index?: number; message?: string}>
}

export type FormImageBatchCompleteOutcome =
    | {ok: true; successCount: number; failCount: number; partialFailMessages?: string[]}
    | {ok: false; errorMessage: string; failCount?: number}

function parseResultPayload(raw: unknown): FormImageBatchCompleteData | null {
    if (raw == null) return null
    if (typeof raw === 'object' && !Array.isArray(raw)) return raw as FormImageBatchCompleteData
    if (typeof raw === 'string') {
        const text = raw.trim()
        if (!text) return null
        try {
            const parsed = JSON.parse(text) as unknown
            return typeof parsed === 'object' && parsed != null && !Array.isArray(parsed)
                ? (parsed as FormImageBatchCompleteData)
                : null
        } catch {
            return null
        }
    }
    return null
}

export function uniqueFailMessages(messages: Array<string | null | undefined>): string[] {
    const seen = new Set<string>()
    const out: string[] = []
    for (const raw of messages) {
        if (raw == null) continue
        const parts = String(raw)
            .split(/[；;]+/)
            .map((s) => s.trim())
            .filter(Boolean)
        for (const part of parts) {
            if (seen.has(part)) continue
            seen.add(part)
            out.push(part)
        }
    }
    return out
}

export function uniqueJoinFailMessages(
    messages: Array<string | null | undefined>,
    separator = translateGlobal('components.shared.9b091a81')
): string {
    return uniqueFailMessages(messages).join(separator)
}

export function resolveFormImageBatchCompleteOutcome(data: unknown): FormImageBatchCompleteOutcome | null {
    const o = parseResultPayload(data)
    if (!o) return null

    const failedItems = Array.isArray(o.failedItems) ? o.failedItems : []
    const successItems = Array.isArray(o.successItems) ? o.successItems : []
    const total = typeof o.totalCount === 'number' ? o.totalCount : undefined
    const success = typeof o.successCount === 'number' ? o.successCount : undefined
    const fail = typeof o.failCount === 'number' ? o.failCount : undefined

    const hasBatchFields =
        total != null || success != null || fail != null || failedItems.length > 0 || successItems.length > 0
    if (!hasBatchFields) return null

    const successCount = success ?? successItems.length
    const failCount = fail ?? failedItems.length
    const failMessages = uniqueFailMessages(failedItems.map((x) => String(x?.message ?? '').trim()).filter(Boolean))

    if (successCount <= 0 && failCount > 0) {
        const errorMessage =
            uniqueJoinFailMessages(failMessages) ||
            translateGlobal('components.supporting.utils.form.image.task.outcome.ec00724d')
        return {ok: false as const, errorMessage, failCount}
    }

    if (successCount > 0 && failCount > 0) {
        return {
            ok: true as const,
            successCount,
            failCount,
            partialFailMessages: failMessages
        }
    }

    return {ok: true as const, successCount: Math.max(successCount, 0), failCount: Math.max(failCount, 0)}
}

export type Step3FormImageTrackDoneRes =
    | {type: 'complete'; data: unknown}
    | {type: 'partial_failed'; data: unknown; errorMessage?: string}
    | {type: 'error'; errorMessage?: string}

export function resolveStep3FormImageTrackDoneOutcome(payload: {
    didFinalizeStep3Task: boolean
    res: Step3FormImageTrackDoneRes | null | undefined
}): {ok: boolean; errorMessage?: string} {
    if (!payload.didFinalizeStep3Task || payload.res == null) {
        return {
            ok: false,
            errorMessage: translateGlobal('components.supporting.utils.form.image.task.outcome.9fb87542')
        }
    }
    const res = payload.res
    if (res.type === 'error') {
        return {
            ok: false,
            errorMessage:
                String(res.errorMessage || '').trim() ||
                translateGlobal('components.supporting.utils.form.image.task.outcome.9fb87542')
        }
    }
    if (res.type === 'complete' || res.type === 'partial_failed') {
        const batch = resolveFormImageBatchCompleteOutcome(res.data)
        if (batch?.ok === false) {
            return {ok: false, errorMessage: batch.errorMessage}
        }
        return {ok: true}
    }
    return {ok: false, errorMessage: translateGlobal('components.supporting.utils.form.image.task.outcome.9fb87542')}
}
