'use client'

import {create} from 'zustand'
import type {GridStoryboardDropTarget} from '@/utils/studio/grid-storyboard-transfer'

interface GridStoryboardDragState {
    returningNodeId: string | null
    dropTarget: GridStoryboardDropTarget | null
    beginReturn: (nodeId: string) => void
    setDropTarget: (target: GridStoryboardDropTarget | null) => void
    clear: () => void
}

export const useGridStoryboardDragStore = create<GridStoryboardDragState>((set) => ({
    returningNodeId: null,
    dropTarget: null,
    beginReturn: (returningNodeId) => set({returningNodeId, dropTarget: null}),
    setDropTarget: (dropTarget) => set({dropTarget}),
    clear: () => set({returningNodeId: null, dropTarget: null})
}))
