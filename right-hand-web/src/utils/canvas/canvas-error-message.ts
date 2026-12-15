import {translate} from '@/locales'
import {apiErrorMessage, localizedErrorText} from '@/utils/api-error'

export function canvasErrorMessage(error: unknown, fallback?: string): string {
    const record = error && typeof error === 'object' ? error as Record<string, unknown> : null
    const payload = record?.payload && typeof record.payload === 'object'
        ? record.payload as Record<string, unknown>
        : record
    const data = payload?.data && typeof payload.data === 'object'
        ? payload.data as Record<string, unknown>
        : null
    const reason = localizedErrorText(data?.reason)
    const field = typeof data?.field === 'string' ? data.field.trim() : ''
    const allowed = Array.isArray(data?.allowedValues)
        ? data.allowedValues.filter((item): item is string => typeof item === 'string')
        : []
    return [
        apiErrorMessage(error, fallback),
        reason,
        field ? translate('components.shared.6c7cf433', {p0: field}) : '',
        allowed.length
            ? translate('components.shared.e9a20bfb', {
                p0: allowed.join(translate('components.shared.bac0ba03'))
            })
            : ''
    ]
        .filter(Boolean)
        .join(translate('components.shared.9b091a81'))
}
