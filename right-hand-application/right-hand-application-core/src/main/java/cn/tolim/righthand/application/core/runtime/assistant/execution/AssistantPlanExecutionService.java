package cn.tolim.righthand.application.core.runtime.assistant.execution;

import cn.tolim.righthand.application.core.runtime.assistant.AssistantDecisionValidationFeedback;

public interface AssistantPlanExecutionService {
    AssistantPlanExecutionResult applyDecision(AssistantPlanExecutionCommand command);

    boolean hasNoOperationEvidence(AssistantPlanExecutionCommand command);

    boolean hasNoOperationEvidence(AssistantRejectedDecisionEvidenceCommand command);

    AssistantDecisionValidationFeedback requireRejectedDecisionFeedback(
            AssistantPlanExecutionCommand command, AssistantPlanDecisionRejectedException.Reason expectedReason);

    AssistantPlanExecutionConfirmation confirm(AssistantPlanExecutionConfirmCommand command);

    AssistantPlanExecutionQuoted quote(AssistantPlanExecutionQuoteCommand command);
}
