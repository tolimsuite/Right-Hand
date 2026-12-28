import { describe, expect, it } from 'vitest'
import { studioPaneMenuItems } from './studioPaneMenu'

describe('studioPaneMenuItems redo', () => {
  it('exposes an enabled redo item when canRedo is true', () => {
    const redo = studioPaneMenuItems({ canPaste: true, canUndo: true, canRedo: true, saving: false, platform: 'win' })
      .find(item => item.id === 'redo')
    expect(redo).toMatchObject({ id: 'redo', label: '重做', disabled: false, shortcut: 'Ctrl+Shift+Z' })
  })

  it('disables redo when canRedo is false', () => {
    const redo = studioPaneMenuItems({ canPaste: false, canUndo: false, canRedo: false, saving: false, platform: 'mac' })
      .find(item => item.id === 'redo')
    expect(redo?.disabled).toBe(true)
    expect(redo?.shortcut).toBe('⇧⌘Z')
  })
})
