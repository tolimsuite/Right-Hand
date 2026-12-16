import type {AssistantRun} from '@/types/assistant-api'

export function assistantMainApprovalReadScope(
    run: Pick<AssistantRun, 'runId' | 'nextAction'> | null | undefined
): string | null {
    if (
        !run?.runId ||
        ['PLAN_EXECUTION_APPROVAL_REQUIRED', 'CONFIRM_OPERATION_APPROVAL'].includes(run.nextAction || '')
    )
        return null
    return `${run.runId}:${run.nextAction || ''}`
}
