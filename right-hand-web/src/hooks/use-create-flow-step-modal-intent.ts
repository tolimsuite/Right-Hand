'use client'

import {useSyncExternalStore} from 'react'
import {
    type CreateFlowStepModalIntent,
    peekCreateFlowStepModalIntent,
    subscribeCreateFlowStepModalIntent
} from '@/utils/create-flow-step-modal-intent'

const getServerSnapshot = (): CreateFlowStepModalIntent | null => null

export function useCreateFlowStepModalIntent(): CreateFlowStepModalIntent | null {
    return useSyncExternalStore(
        subscribeCreateFlowStepModalIntent,
        peekCreateFlowStepModalIntent,
        getServerSnapshot
    )
}
