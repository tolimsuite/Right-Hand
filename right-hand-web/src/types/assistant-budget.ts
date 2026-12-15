export interface AssistantBudgetTargetRef {
    kind: 'FREE_CANVAS' | 'FLOW_ENTITY' | 'SCRIPT' | 'CANVAS_RESOURCE'
    resourceId?: string
    workspaceId?: string;
    objectId?: string;
    version?: string
    projectId?: string;
    episodeId?: string;
    entityType?: string;
    entityId?: string
    scriptId?: string;
    contentHash?: string;
    reason?: string
    selection?: { start: number; end: number; selectedTextHash: string }
}

export interface AssistantBudgetPermissions {
    allowedToolCodes: string[]
    allowedModelCodes: string[]
    allowedCapabilityCodes: string[]
    allowedMediaTypes: string[]
    targetRefs: AssistantBudgetTargetRef[]
    automaticForbiddenOperationKinds: string[]
}

export interface AssistantRunBudgetScope extends AssistantBudgetPermissions {
    scopeDigest: string
    availableModes: ('MANUAL' | 'AUTO')[]
    maxTtlSeconds: number
    maxIterations: number
    maxOperations: number
    amountScale: number
    conversationBudget?: {
        absoluteMaxCharge: string;
        perCallMaxCharge: string;
        maxIterations: number;
        maxOperations: number;
        ttlSeconds: number
    }
}

export interface AssistantRunBudgetInput extends AssistantBudgetPermissions {
    scopeDigest: string
    mode: 'MANUAL' | 'AUTO'
    absoluteMaxCharge: string
    perCallMaxCharge: string
    expiresAt: string
    maxIterations: number
    maxOperations: number
}

export interface AssistantRunBudgetPolicy extends Omit<AssistantRunBudgetInput, 'scopeDigest'> {
    scopeDigest: string
    runId: string
    runRevision: number
    lastEventSeq: number
    policyRevision: number
    authorizationId: string
    authorizationRevision: number
    status: string
    canRenew?: boolean
    renewBlockReason?: string | null
    renewalNeedsConfirmation?: boolean
    reserved: string
    settled: string
    remaining: string
    currencyUnit: 'BALANCE'
    precisionScale: 4
    usedIterations: number
    usedOperations: number
    scopeState: 'CURRENT' | 'CONTEXT_CHANGED' | 'HISTORICAL'
    availableRunBudgetScope?: AssistantRunBudgetScope | null
}

export interface AssistantBudgetRevisionResult {
    runRevision: number
    budgetPolicy: AssistantRunBudgetPolicy
    invalidatedApprovalIds: string[]
    renewedExpired?: boolean
}

export type CanvasBudget = Pick<AssistantRunBudgetInput, 'absoluteMaxCharge' | 'perCallMaxCharge'>
