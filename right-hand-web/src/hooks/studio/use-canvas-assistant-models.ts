'use client'

import { useStudioModels } from './use-studio-catalog'

export function useCanvasAssistantModels(kind: 'image' | 'video', enabled = true) {
  return useStudioModels(kind, { canvas: true, enabled })
}
