import { create } from 'zustand'
import type { StudioLabelId } from '@/utils/studio/studio-node-labels'

export const useStudioLabels = create<{
  scopeKey: string | null
  active: StudioLabelId | null
  activate: (scopeKey: string, active: StudioLabelId | null) => void
}>((set) => ({ scopeKey: null, active: null, activate: (scopeKey, active) => set({ scopeKey, active }) }))
