import { describe, expect, it } from 'vitest'
import {
  formatBackendDate,
  formatBackendDateTime,
  formatBackendDateTimeSeconds,
  getBeijingDateTimeParts,
  parseBackendDateTime
} from './dateTime'

describe('backend dateTime display (Asia/Shanghai UTC+8)', () => {
  it('将 UTC Z 字符串转换为北京时间', () => {
    expect(formatBackendDateTime('2026-12-30T09:57:00Z')).toBe('2026-12-30 17:57')
    expect(formatBackendDateTime('2026-12-30T09:50:00.000Z')).toBe('2026-12-30 17:50')
    expect(formatBackendDateTime('2026-12-30T09:57:00.123456Z')).toBe('2026-12-30 17:57')
  })

  it('将无时区的后端 DateTime 按 UTC 解析再转北京时间', () => {
    expect(formatBackendDateTime('2026-12-30T09:57:00')).toBe('2026-12-30 17:57')
    expect(formatBackendDateTime('2026-12-30 09:57:00')).toBe('2026-12-30 17:57')
    expect(formatBackendDateTime('2026-12-30T09:57:00.5')).toBe('2026-12-30 17:57')
    expect(parseBackendDateTime('2026-12-30T09:57:00')?.toISOString()).toBe(
      '2026-12-30T09:57:00.000Z'
    )
  })

  it('保留带偏移量时间戳的实际时刻', () => {
    expect(formatBackendDateTime('2026-12-30T17:57:00+08:00')).toBe('2026-12-30 17:57')
    expect(formatBackendDateTime('2026-12-30T04:57:00-05:00')).toBe('2026-12-30 17:57')
    expect(formatBackendDateTime('2026-12-30T17:57:00+0800')).toBe('2026-12-30 17:57')
    expect(formatBackendDate('2026-12-30T17:57:00+08:00')).toBe('2026-12-30')
  })

  it('处理跨日、跨月、跨年边界', () => {
    expect(formatBackendDateTime('2026-12-30T16:30:00Z')).toBe('2026-12-31 00:30')
    expect(formatBackendDateTime('2026-12-31T16:00:00Z')).toBe('2027-01-01 00:00')
    expect(formatBackendDateTime('2026-02-28T16:00:00Z')).toBe('2026-03-01 00:00')
    expect(formatBackendDateTime('2024-02-28T16:00:00Z')).toBe('2024-02-29 00:00')
    expect(formatBackendDateTime('2026-12-30T16:30:00')).toBe('2026-12-31 00:30')
    expect(formatBackendDate('2026-12-30T16:30:00Z')).toBe('2026-12-31')
  })

  it('输出秒级格式与日期格式', () => {
    expect(formatBackendDateTimeSeconds('2026-12-30T09:57:05Z')).toBe('2026-12-30 17:57:05')
    expect(formatBackendDate('2026-12-30T09:57:05Z')).toBe('2026-12-30')
    expect(getBeijingDateTimeParts('2026-12-30T16:00:05Z')).toEqual({
      year: 2026,
      month: 12,
      day: 31,
      hour: 0,
      minute: 0,
      second: 5
    })
  })

  it('支持 Date 输入', () => {
    expect(formatBackendDateTime(new Date('2026-12-30T09:57:00Z'))).toBe('2026-12-30 17:57')
  })

  it('空值与非法值安全兜底，不输出 Invalid Date', () => {
    const invalidValues = [
      '',
      '   ',
      'not-a-date',
      '2026-13-01 00:00:00',
      '2026-02-30T00:00:00Z',
      '2026-12-30T25:00:00',
      '2026-12-30T09:57:00+25:00',
      null,
      undefined,
      new Date('invalid')
    ]
    for (const value of invalidValues) {
      expect(formatBackendDateTime(value)).toBe('--')
      expect(formatBackendDateTime(value, '')).toBe('')
      expect(formatBackendDateTimeSeconds(value, '—')).toBe('—')
      expect(formatBackendDate(value)).toBe('--')
      expect(parseBackendDateTime(value)).toBeNull()
      expect(formatBackendDateTime(value)).not.toContain('Invalid Date')
    }
  })
})
