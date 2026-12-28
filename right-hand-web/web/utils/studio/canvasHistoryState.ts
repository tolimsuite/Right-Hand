import type { CanvasId } from '@/types/canvas-api'

/** Normalize the server-owned canvas history fields returned by load/mutate/undo/redo. */
export interface CanvasHistoryState {
  undoAvailable: boolean
  redoAvailable: boolean
  undoTargetOperationId: string | null
  redoTargetOperationId: string | null
  undoTargetObjectIds: string[]
  redoTargetObjectIds: string[]
}

export interface CanvasHistoryPayload {
  undoAvailable?: boolean
  redoAvailable?: boolean
  undoTargetOperationId?: CanvasId | null
  redoTargetOperationId?: CanvasId | null
  undoTargetObjectIds?: CanvasId[]
  redoTargetObjectIds?: CanvasId[]
}

export function canvasHistoryStateFrom(payload: CanvasHistoryPayload): CanvasHistoryState {
  const undoTargetOperationId = payload.undoTargetOperationId == null ? null : String(payload.undoTargetOperationId)
  const redoTargetOperationId = payload.redoTargetOperationId == null ? null : String(payload.redoTargetOperationId)
  return {
    undoAvailable: payload.undoAvailable ?? Boolean(undoTargetOperationId),
    redoAvailable: payload.redoAvailable ?? Boolean(redoTargetOperationId),
    undoTargetOperationId,
    redoTargetOperationId,
    undoTargetObjectIds: (payload.undoTargetObjectIds || []).map(String),
    redoTargetObjectIds: (payload.redoTargetObjectIds || []).map(String)
  }
}
