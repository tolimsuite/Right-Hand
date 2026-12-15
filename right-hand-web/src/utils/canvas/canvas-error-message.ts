import { apiErrorMessage, localizedErrorText } from '@/utils/api-error'

export function canvasErrorMessage(error: unknown, fallback = '请求失败'): string {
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
  return [apiErrorMessage(error, fallback), reason, field ? `字段：${field}` : '',
    allowed.length ? `可选值：${allowed.join('、')}` : ''].filter(Boolean).join('；')
}
