'use client'

import { useSyncExternalStore } from 'react'
import {
  peekCreateFlowStepModalIntent,
  subscribeCreateFlowStepModalIntent,
  type CreateFlowStepModalIntent
} from '@/utils/create-flow-step-modal-intent'

const getServerSnapshot = (): CreateFlowStepModalIntent | null => null

export function useCreateFlowStepModalIntent(): CreateFlowStepModalIntent | null {
  return useSyncExternalStore(
    subscribeCreateFlowStepModalIntent,
    peekCreateFlowStepModalIntent,
    getServerSnapshot
  )
}
