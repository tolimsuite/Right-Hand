'use client'

import { message } from 'antd'
import { useRouter } from 'next/navigation'
import { useCallback, useRef, useState } from 'react'
import type { CanvasHomeAssistantInput } from '@/utils/canvas/canvas-home-assistant-draft'
import { writeLocalStudioPrompt } from '@/utils/studio/local-prompt'

export function useCreateDefaultCanvasProject() {
  const router = useRouter()
  const activeRef = useRef(false)
  const [creating, setCreating] = useState(false)

  const createAndEnter = useCallback(async (assistantDraft?: string | CanvasHomeAssistantInput) => {
    if (activeRef.current) return false
    activeRef.current = true
    setCreating(true)
    try {
      const prompt = typeof assistantDraft === 'string' ? assistantDraft : assistantDraft?.prompt ?? ''
      if (prompt.trim()) writeLocalStudioPrompt(window.localStorage, prompt)
      router.push('/studio')
      return true
    } catch (error: unknown) {
      message.error(error instanceof Error ? error.message : '创建自由画布失败')
      return false
    } finally {
      activeRef.current = false
      setCreating(false)
    }
  }, [router])

  return { createAndEnter, creating }
}
