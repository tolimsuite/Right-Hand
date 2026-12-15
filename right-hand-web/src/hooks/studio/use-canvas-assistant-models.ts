'use client'

import { useModels as useStudioModels } from './use-catalog'

export function useCanvasAssistantModels(kind: 'image' | 'video', enabled = true) {
  return useStudioModels(kind, { canvas: true, enabled })
}
