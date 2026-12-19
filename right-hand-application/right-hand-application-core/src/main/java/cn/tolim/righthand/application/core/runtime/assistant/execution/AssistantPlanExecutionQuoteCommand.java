package cn.tolim.righthand.application.core.runtime.assistant.execution;

public record AssistantPlanExecutionQuoteCommand(
        Long userId,
        Long runId,
        Long approvalId,
        long expectedRunRevision,
        long expectedApprovalRevision,
        String clientRequestId,
        String referenceRevalidationToken) {
    public AssistantPlanExecutionQuoteCommand(
            Long userId,
            Long runId,
            Long approvalId,
            long expectedRunRevision,
            long expectedApprovalRevision,
            String clientRequestId) {
        this(userId, runId, approvalId, expectedRunRevision, expectedApprovalRevision, clientRequestId, null);
    }
}
