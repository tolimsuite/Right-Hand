import { describe, expect, it } from 'vitest'
import { resolveStudioCanvasShortcut } from './studioCanvasShortcuts'

const event = (key: string, code: string, extra: Partial<{ ctrlKey: boolean; metaKey: boolean; shiftKey: boolean }> = {}) => ({
  key, code, ctrlKey: extra.ctrlKey ?? false, metaKey: false, shiftKey: extra.shiftKey ?? false
})

describe('canvas redo shortcuts', () => {
  it('maps Ctrl+Shift+Z and Ctrl+Y to redo', () => {
    expect(resolveStudioCanvasShortcut(event('z', 'KeyZ', { ctrlKey: true, shiftKey: true }))).toBe('redo')
    expect(resolveStudioCanvasShortcut(event('y', 'KeyY', { ctrlKey: true }))).toBe('redo')
  })

  it('keeps Ctrl+Z as undo and does not treat plain Z as history', () => {
    expect(resolveStudioCanvasShortcut(event('z', 'KeyZ', { ctrlKey: true }))).toBe('undo')
    expect(resolveStudioCanvasShortcut(event('z', 'KeyZ'))).toBeNull()
  })
})
