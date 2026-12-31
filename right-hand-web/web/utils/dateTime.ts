/**
 * 后端时间展示工具。
 *
 * 后端 DateTime 一般输出 UTC（ISO 字符串带 Z/偏移量），部分接口省略时区但语义仍为 UTC。
 * 用户端统一按 Asia/Shanghai（中国标准时间固定 UTC+8，无夏令时）展示，避免直接截断或依赖浏览器时区。
 */

export const DISPLAY_TIME_ZONE = 'Asia/Shanghai'

const BEIJING_OFFSET_MS = 8 * 60 * 60 * 1000

const LOCAL_PATTERN =
  /^(\d{4})-(\d{2})-(\d{2})(?:[T ](\d{2}):(\d{2})(?::(\d{2})(?:\.(\d{1,9}))?)?)?$/
const ZONED_PATTERN =
  /^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})(?::(\d{2}))?(?:\.(\d{1,9}))?(Z|[+-]\d{2}:?\d{2})$/i

export type BackendDateTimeInput = string | Date | null | undefined

export interface BeijingDateTimeParts {
  year: number
  month: number
  day: number
  hour: number
  minute: number
  second: number
}

function pad(value: number, length = 2): string {
  return String(value).padStart(length, '0')
}

function fractionToMilliseconds(fraction?: string): number {
  if (!fraction) return 0
  return Number(fraction.slice(0, 3).padEnd(3, '0'))
}

function validCalendarDate(year: number, month: number, day: number): boolean {
  if (month < 1 || month > 12 || day < 1 || day > 31) return false
  const date = new Date(Date.UTC(year, month - 1, day))
  return (
    date.getUTCFullYear() === year &&
    date.getUTCMonth() === month - 1 &&
    date.getUTCDate() === day
  )
}

/**
 * 解析后端时间戳。
 * - 带 Z 或 ±HH:mm / ±HHmm 偏移量：按该时区解析。
 * - 不带时区的日期/时间字符串（如 `2026-12-30T09:57:00`、`2026-12-30 09:57:00`）：按 UTC 解析。
 * - 空值、非法日期或非法格式：返回 null，不抛错。
 */
export function parseBackendDateTime(value: BackendDateTimeInput): Date | null {
  if (value == null) return null
  if (value instanceof Date) {
    return Number.isFinite(value.getTime()) ? new Date(value.getTime()) : null
  }
  if (typeof value !== 'string') return null
  const raw = value.trim()
  if (!raw) return null

  const local = LOCAL_PATTERN.exec(raw)
  if (local) {
    const year = Number(local[1])
    const month = Number(local[2])
    const day = Number(local[3])
    const hour = Number(local[4] ?? 0)
    const minute = Number(local[5] ?? 0)
    const second = Number(local[6] ?? 0)
    const millisecond = fractionToMilliseconds(local[7])
    if (
      !validCalendarDate(year, month, day) ||
      hour > 23 ||
      minute > 59 ||
      second > 59
    ) {
      return null
    }
    return new Date(Date.UTC(year, month - 1, day, hour, minute, second, millisecond))
  }

  const zoned = ZONED_PATTERN.exec(raw)
  if (!zoned) return null
  const year = Number(zoned[1])
  const month = Number(zoned[2])
  const day = Number(zoned[3])
  const hour = Number(zoned[4])
  const minute = Number(zoned[5])
  const second = Number(zoned[6] ?? 0)
  const millisecond = fractionToMilliseconds(zoned[7])
  const zone = zoned[8]
  if (
    !validCalendarDate(year, month, day) ||
    hour > 23 ||
    minute > 59 ||
    second > 59
  ) {
    return null
  }

  let offsetMinutes = 0
  if (zone.toUpperCase() !== 'Z') {
    const match = /^([+-])(\d{2}):?(\d{2})$/.exec(zone)
    if (!match) return null
    const offsetHour = Number(match[2])
    const offsetMinute = Number(match[3])
    if (offsetHour > 23 || offsetMinute > 59) return null
    offsetMinutes = (match[1] === '-' ? -1 : 1) * (offsetHour * 60 + offsetMinute)
  }

  const utcMillis =
    Date.UTC(year, month - 1, day, hour, minute, second, millisecond) - offsetMinutes * 60 * 1000
  const date = new Date(utcMillis)
  return Number.isFinite(date.getTime()) ? date : null
}

/** 取 Asia/Shanghai（固定 UTC+8）的日期时间分量；无法解析返回 null。 */
export function getBeijingDateTimeParts(
  value: BackendDateTimeInput
): BeijingDateTimeParts | null {
  const date = parseBackendDateTime(value)
  if (!date) return null
  const shifted = new Date(date.getTime() + BEIJING_OFFSET_MS)
  return {
    year: shifted.getUTCFullYear(),
    month: shifted.getUTCMonth() + 1,
    day: shifted.getUTCDate(),
    hour: shifted.getUTCHours(),
    minute: shifted.getUTCMinutes(),
    second: shifted.getUTCSeconds()
  }
}

/** 统一格式：YYYY-MM-DD HH:mm（北京时间）；空值/非法值返回安全兜底文案。 */
export function formatBackendDateTime(
  value: BackendDateTimeInput,
  fallback = '--'
): string {
  const parts = getBeijingDateTimeParts(value)
  if (!parts) return fallback
  return `${pad(parts.year, 4)}-${pad(parts.month)}-${pad(parts.day)} ${pad(parts.hour)}:${pad(parts.minute)}`
}

/** 统一格式：YYYY-MM-DD HH:mm:ss（北京时间）；空值/非法值返回安全兜底文案。 */
export function formatBackendDateTimeSeconds(
  value: BackendDateTimeInput,
  fallback = '--'
): string {
  const parts = getBeijingDateTimeParts(value)
  if (!parts) return fallback
  return `${pad(parts.year, 4)}-${pad(parts.month)}-${pad(parts.day)} ${pad(parts.hour)}:${pad(parts.minute)}:${pad(parts.second)}`
}

/** 统一格式：YYYY-MM-DD（北京时间）；空值/非法值返回安全兜底文案。 */
export function formatBackendDate(
  value: BackendDateTimeInput,
  fallback = '--'
): string {
  const parts = getBeijingDateTimeParts(value)
  if (!parts) return fallback
  return `${pad(parts.year, 4)}-${pad(parts.month)}-${pad(parts.day)}`
}
