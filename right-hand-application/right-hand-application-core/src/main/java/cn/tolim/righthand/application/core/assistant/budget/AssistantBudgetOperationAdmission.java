package cn.tolim.righthand.application.core.assistant.budget;

public record AssistantBudgetOperationAdmission(
        Long authorizationId,
        Long authorizationRevision,
        Long policyRevision,
        String policyMode,
        String scopeDigest,
        boolean scopeOnly) {}
