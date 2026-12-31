import { describe, expect, it } from 'vitest'
import { formatCanvasEditedAt, formatCanvasUpdatedAt } from './canvasProjectTime'

describe('canvas project time display', () => {
  it('最近画布显示北京时间「编辑于 YYYY-MM-DD HH:mm」', () => {
    expect(formatCanvasEditedAt('2026-12-30T09:57:00Z')).toBe('编辑于 2026-12-30 17:57')
    expect(formatCanvasEditedAt('2026-12-30T09:50:00Z')).toBe('编辑于 2026-12-30 17:50')
    expect(formatCanvasEditedAt('2026-12-30T09:57:00')).toBe('编辑于 2026-12-30 17:57')
  })

  it('最近画布正确处理跨日边界', () => {
    expect(formatCanvasEditedAt('2026-12-30T16:30:00Z')).toBe('编辑于 2026-12-31 00:30')
    expect(formatCanvasEditedAt('2026-12-31T16:00:00Z')).toBe('编辑于 2027-01-01 00:00')
  })

  it('最近画布无时间显示继续创作，非法值安全兜底', () => {
    expect(formatCanvasEditedAt('')).toBe('继续创作')
    expect(formatCanvasEditedAt('   ')).toBe('继续创作')
    expect(formatCanvasEditedAt(null)).toBe('继续创作')
    expect(formatCanvasEditedAt(undefined)).toBe('继续创作')
    expect(formatCanvasEditedAt('not-a-date')).toBe('编辑于 --')
    expect(formatCanvasEditedAt('not-a-date')).not.toContain('Invalid Date')
  })

  it('画布作品库更新日期按北京时间显示日期', () => {
    expect(formatCanvasUpdatedAt('2026-12-30T09:57:00Z')).toBe('2026-12-30')
    expect(formatCanvasUpdatedAt('2026-12-30T16:30:00Z')).toBe('2026-12-31')
    expect(formatCanvasUpdatedAt('')).toBe('--')
    expect(formatCanvasUpdatedAt('not-a-date')).toBe('--')
  })
})
