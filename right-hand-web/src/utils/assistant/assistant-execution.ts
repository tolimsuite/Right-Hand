import {translate as translateGlobal} from '@/locales'
import type {AssistantOperationApproval, AssistantSessionSnapshot} from '@/types/assistant-api'
import type {AssistantRunBudgetPolicy} from '@/types/assistant-budget'
import {assistantBudgetUnits} from './assistant-budget'

const statusKeys: Record<string, string> = {
    PROPOSED: 'components.supporting.assistant.execution.status.proposed',
    APPROVED: 'components.supporting.assistant.execution.status.approved',
    SUPERSEDED: 'components.supporting.assistant.execution.status.superseded',
    REVOKED: 'components.supporting.assistant.execution.status.revoked',
    PREPARING: 'components.supporting.assistant.execution.status.preparing',
    AWAITING_APPROVAL: 'components.supporting.assistant.execution.status.awaiting_approval',
    WAITING_APPROVAL: 'components.supporting.assistant.execution.status.awaiting_approval',
    PAUSING: 'components.supporting.assistant.execution.status.pausing',
    STOPPING: 'components.supporting.assistant.execution.status.stopping',
    PROCESSING: 'components.supporting.assistant.execution.status.processing',
    RETRY_WAIT: 'components.supporting.assistant.execution.status.retry_wait',
    READY: 'components.supporting.assistant.execution.status.ready',
    SUBMITTING: 'components.supporting.assistant.execution.status.submitting',
    INFLIGHT: 'components.supporting.assistant.execution.status.inflight',
    RUNNING: 'components.supporting.assistant.execution.status.running',
    RECONCILING: 'components.supporting.assistant.execution.status.reconciling',
    DECISION_READY: 'components.supporting.assistant.execution.status.decision_ready',
    SUCCEEDED: 'components.supporting.assistant.execution.status.succeeded',
    COMPLETED: 'components.supporting.assistant.execution.status.succeeded',
    FAILED: 'components.supporting.assistant.execution.status.failed',
    FAILED_PRETASK: 'components.supporting.assistant.execution.status.failed_pretask',
    CANCELLED_PRETASK: 'components.supporting.assistant.execution.status.cancelled_pretask',
    CANCELLED: 'components.supporting.assistant.execution.status.cancelled',
    PAUSED: 'components.supporting.assistant.execution.status.paused',
    STOPPED: 'components.supporting.assistant.execution.status.stopped',
    WAITING_TASK: 'components.supporting.assistant.execution.status.waiting_task',
    WAITING_SKILL: 'components.supporting.assistant.execution.status.waiting_skill',
    QUOTED: 'components.supporting.assistant.execution.status.awaiting_approval',
    ACCEPTED: 'components.supporting.assistant.execution.status.accepted',
    INVALIDATED: 'components.supporting.assistant.execution.status.invalidated',
    PENDING: 'components.supporting.assistant.execution.status.pending',
    QUEUED: 'components.supporting.assistant.execution.status.queued'
}

export function assistantExecutionStatus(status: string): string {
    const key = statusKeys[status]
    return key
        ? translateGlobal(key)
        : translateGlobal('components.supporting.utils.assistant.assistant.execution.c72eab4e')
}

export function assistantSavedArtifactCount(refs: readonly string[]): number {
    return new Set(refs.filter((ref) => /^artifact:.+:[1-9][0-9]*$/.test(ref))).size
}

export function assistantOperationTitle(operationKind?: string): string {
    return (
        (
            {
                ASSISTANT_ITERATION: translateGlobal(
                    'components.supporting.utils.assistant.assistant.execution.c255d3bd'
                ),
                ASSISTANT_DECISION: translateGlobal(
                    'components.supporting.utils.assistant.assistant.execution.c3cc061a'
                ),
                MAIN_AGENT: translateGlobal('components.supporting.utils.assistant.assistant.execution.c3cc061a'),
                ASSISTANT_TOOL: translateGlobal('components.supporting.utils.assistant.assistant.execution.a3bc44a9'),
                ASSISTANT_SKILL: translateGlobal('components.supporting.utils.assistant.assistant.execution.dce5ccd8'),
                TOOL: translateGlobal('components.supporting.utils.assistant.assistant.execution.a3bc44a9'),
                TOOL_EXECUTE: translateGlobal('components.supporting.utils.assistant.assistant.execution.a3bc44a9'),
                SKILL: translateGlobal('components.supporting.utils.assistant.assistant.execution.dce5ccd8'),
                SKILL_INVOKE: translateGlobal('components.supporting.utils.assistant.assistant.execution.dce5ccd8'),
                TEXT_GENERATION: translateGlobal('components.supporting.utils.assistant.assistant.execution.352b7ac1'),
                TEXT_GENERATE: translateGlobal('components.supporting.utils.assistant.assistant.execution.352b7ac1'),
                IMAGE_GENERATE: translateGlobal('components.supporting.utils.assistant.assistant.execution.33c5f831'),
                VIDEO_GENERATE: translateGlobal('components.supporting.utils.assistant.assistant.execution.9d70f727'),
                AUDIO_GENERATE: translateGlobal('components.supporting.utils.assistant.assistant.execution.692d932f'),
                MUSIC_GENERATE: translateGlobal('components.supporting.utils.assistant.assistant.execution.4da848e4'),
                ARTIFACT_ADOPT: translateGlobal('components.supporting.utils.assistant.assistant.execution.c6fc1833')
            } as Record<string, string>
        )[operationKind || ''] || translateGlobal('components.supporting.utils.assistant.assistant.execution.c8c29cd4')
    )
}

export function assistantOperationWithinApprovedScope(
    approval: AssistantOperationApproval,
    budget: AssistantRunBudgetPolicy | null,
    now: number
): boolean {
    const charge = assistantBudgetUnits(approval.maxCharge),
        remaining = budget ? assistantBudgetUnits(budget.remaining) : null,
        perCall = budget ? assistantBudgetUnits(budget.perCallMaxCharge) : null
    return (
        approval.hardUpperBoundAvailable &&
        assistantBudgetUnits(approval.quotedUpperBound) === charge &&
        !!budget &&
        budget.status === 'ACTIVE' &&
        budget.scopeState === 'CURRENT' &&
        budget.currencyUnit === 'BALANCE' &&
        budget.precisionScale === 4 &&
        approval.currencyUnit === 'BALANCE' &&
        Date.parse(budget.expiresAt) > now &&
        charge !== null &&
        remaining !== null &&
        perCall !== null &&
        charge <= remaining &&
        charge <= perCall &&
        (!approval.modelCode || budget.allowedModelCodes.includes(approval.modelCode)) &&
        (!approval.toolCode || budget.allowedToolCodes.includes(approval.toolCode)) &&
        (approval.capabilityCodes || []).every((code) => budget.allowedCapabilityCodes.includes(code)) &&
        (approval.mediaTypes || []).every((type) => budget.allowedMediaTypes.includes(type)) &&
        budget.usedOperations < budget.maxOperations
    )
}

export function assistantOperationBudgetAvailable(
    approval: AssistantOperationApproval,
    budget: AssistantRunBudgetPolicy | null,
    now: number
): boolean {
    return (
        assistantOperationWithinApprovedScope(approval, budget, now) &&
        !!approval.expiresAt &&
        Date.parse(approval.expiresAt) > now
    )
}

export function assistantOperationNeedsMediaConfirmation(snapshot: AssistantSessionSnapshot): boolean {
    return (
        snapshot.activeRun?.automaticTextExecution === true &&
        snapshot.activeRun.executionPreference !== 'AUTO' &&
        (snapshot.approval?.mediaTypes || []).some((type) => type === 'IMAGE' || type === 'VIDEO')
    )
}

export function assistantOperationStepPending(snapshot: AssistantSessionSnapshot): boolean {
    const run = snapshot.activeRun,
        a = snapshot.approval,
        plan = snapshot.plan
    if (
        !run ||
        run.status !== 'WAITING_APPROVAL' ||
        run.stopRequested ||
        run.nextAction !== 'CONFIRM_OPERATION_APPROVAL' ||
        snapshot.inputRequest?.status === 'SUSPENDED' ||
        !a ||
        a.scopeKind !== 'PLAN_EXECUTION' ||
        typeof a.stepId !== 'string' ||
        !/^[1-9]\d{0,18}$/.test(a.stepId) ||
        !Number.isSafeInteger(a.approvalRevision) ||
        a.approvalRevision < 0 ||
        !Number.isSafeInteger(a.planRevision) ||
        a.planRevision < 0 ||
        !plan ||
        plan.status !== 'APPROVED' ||
        plan.replanRequired ||
        plan.revision !== a.planRevision
    )
        return false
    const steps = snapshot.steps.filter((step) => step.stepId === a.stepId)
    if (steps.length !== 1) return false
    const step = steps[0]
    return (
        step.approvalId === a.approvalId &&
        step.planRevision === a.planRevision &&
        step.status === 'AWAITING_APPROVAL' &&
        step.providerAcceptanceState === 'NOT_SUBMITTED' &&
        !step.mediaTaskId &&
        !(step.outputArtifactRefs || []).length
    )
}

export function assistantOperationConfirmationAvailable(snapshot: AssistantSessionSnapshot): boolean {
    return (
        assistantOperationStepPending(snapshot) &&
        snapshot.approval?.status === 'QUOTED' &&
        snapshot.approval.allowedActions.includes('CONFIRM_APPROVAL')
    )
}
