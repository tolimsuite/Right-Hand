import { formatBackendDate, formatBackendDateTime } from '@/utils/dateTime'

/** 画布卡片「最后更新」日期（北京时间 YYYY-MM-DD）。 */
export function formatCanvasUpdatedAt(value?: string | null): string {
  return formatBackendDate(value)
}

/** 首页「最近画布」编辑时间：编辑于 YYYY-MM-DD HH:mm（北京时间），无时间时给继续创作。 */
export function formatCanvasEditedAt(value?: string | null): string {
  const raw = typeof value === 'string' ? value.trim() : ''
  if (!raw) return '继续创作'
  const formatted = formatBackendDateTime(raw, '')
  return formatted ? `编辑于 ${formatted}` : '编辑于 --'
}
