'use client'

import { useContext } from 'react'
import { createFlowShellContext,type CreateFlowShellContext } from '@/utils/create-flow-injection'
export function useCreateFlowShell(): CreateFlowShellContext {
  const ctx = useContext(createFlowShellContext)
  if (!ctx) {
    throw new Error('useCreateFlowShell: 必须在创作流程布局内使用')
  }
  return ctx
}
