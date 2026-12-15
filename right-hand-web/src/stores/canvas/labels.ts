import { create } from 'zustand'
import type { LabelId } from '@/utils/studio/node-labels'

export const useLabels = create<{
  scopeKey: string | null
  active: LabelId | null
  activate: (scopeKey: string, active: LabelId | null) => void
}>((set) => ({ scopeKey: null, active: null, activate: (scopeKey, active) => set({ scopeKey, active }) }))
