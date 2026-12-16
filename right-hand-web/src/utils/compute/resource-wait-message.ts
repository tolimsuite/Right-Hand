import {translate as translateGlobal} from '@/locales'

export interface ComputeResourceStatus {
    errorCode?: string
    safeMessage?: string
    providerAcceptanceState?: string
}

export function computeResourceStatusMessage(step?: ComputeResourceStatus): string | undefined {
    if (step?.providerAcceptanceState !== 'NOT_SUBMITTED') return undefined
    if (step.errorCode === 'COMPUTE_RESOURCE_MAINTENANCE')
        return translateGlobal('components.supporting.utils.compute.resource.wait.message.d79450e7')
    if (step.errorCode === 'TOOL_WAITING_RESOURCE')
        return (
            step.safeMessage?.trim() ||
            translateGlobal('components.supporting.utils.compute.resource.wait.message.2b7db08b')
        )
    return undefined
}
