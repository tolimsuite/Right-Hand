import { describe, expect, it } from 'vitest'
import { canvasHistoryStateFrom } from './canvasHistoryState'

describe('canvasHistoryStateFrom', () => {
  it('normalizes server ids and object id arrays', () => {
    expect(canvasHistoryStateFrom({
      undoAvailable: true,
      redoAvailable: true,
      undoTargetOperationId: 123,
      redoTargetOperationId: 'undo_4',
      undoTargetObjectIds: [1, 'node-a'],
      redoTargetObjectIds: ['node-b']
    })).toEqual({
      undoAvailable: true,
      redoAvailable: true,
      undoTargetOperationId: '123',
      redoTargetOperationId: 'undo_4',
      undoTargetObjectIds: ['1', 'node-a'],
      redoTargetObjectIds: ['node-b']
    })
  })

  it('falls back to target presence when the boolean fields are absent', () => {
    const state = canvasHistoryStateFrom({ undoTargetOperationId: 'op-1' })
    expect(state.undoAvailable).toBe(true)
    expect(state.redoAvailable).toBe(false)
    expect(state.undoTargetObjectIds).toEqual([])
  })
})
