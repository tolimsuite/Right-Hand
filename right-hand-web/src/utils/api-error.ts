import {i18n, translate} from '@/locales'

type ApiErrorRecord = Record<string, unknown>
const HAN_TEXT = /\p{Script=Han}/u

function knownErrorText(text: string): string {
    if (text.toLowerCase() === 'timestamp instructions must use integer seconds') {
        return translate('components.shared.fff65bed')
    }
    return ''
}

function asRecord(value: unknown): ApiErrorRecord | null {
    return value !== null && typeof value === 'object' ? (value as ApiErrorRecord) : null
}

function nonEmptyText(value: unknown): string {
    return typeof value === 'string' ? value.trim() : ''
}

export function localizedErrorText(value: unknown): string {
    const text = nonEmptyText(value)
    return knownErrorText(text) || (HAN_TEXT.test(text) ? text : '')
}

function payloadMessage(value: unknown): string {
    const text = nonEmptyText(value)
    if (!text) return ''
    const known = knownErrorText(text)
    if (known) return known
    const hasHan = HAN_TEXT.test(text)
    return i18n.locale === 'zh-CN' ? (hasHan ? text : '') : hasHan ? '' : text
}

export function apiErrorMessage(error: unknown, fallback?: string): string {
    const safeFallback = nonEmptyText(fallback) || translate('components.shared.1dc41559')
    if (typeof error === 'string') return localizedErrorText(error) || safeFallback

    const detail = asRecord(error)
    if (!detail) return safeFallback

    const directMessage = payloadMessage(detail.msg)
    if (directMessage) return directMessage

    const response = asRecord(detail.response)
    const responseData = asRecord(response?.data)
    const responseMessage = payloadMessage(responseData?.msg) || payloadMessage(responseData?.message)
    if (responseMessage) return responseMessage

    return localizedErrorText(detail.message) || safeFallback
}

export class ApiBusinessError extends Error {
    readonly payload: ApiErrorRecord
    readonly code?: unknown
    readonly msg: string

    constructor(payload: ApiErrorRecord) {
        const message = apiErrorMessage(payload)
        super(message)
        this.name = 'ApiBusinessError'
        this.payload = payload
        this.code = payload.code
        this.msg = message

        for (const [key, value] of Object.entries(payload)) {
            if (
                key === 'name' ||
                key === 'message' ||
                key === 'stack' ||
                key === 'payload' ||
                key === 'code' ||
                key === 'msg'
            )
                continue
            Object.defineProperty(this, key, {
                configurable: true,
                enumerable: true,
                writable: true,
                value
            })
        }
    }
}

export function toApiError(error: unknown): Error {
    if (error instanceof Error) return error
    const payload = asRecord(error)
    if (payload) return new ApiBusinessError(payload)
    return new Error(apiErrorMessage(error))
}
