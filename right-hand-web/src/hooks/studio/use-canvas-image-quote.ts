'use client'

import type { UserImageGenerationRequest } from '@/types/generation-api'
import { userGenerationImageQuote } from '@/utils/business/generation'
import { useCanvasQuote } from './use-canvas-quote'

export function requestCanvasImageQuote(request: UserImageGenerationRequest) {
  return userGenerationImageQuote(request)
}

export function useCanvasImageQuote(request: UserImageGenerationRequest | null) {
  return useCanvasQuote('image', request, userGenerationImageQuote)
}
