package cn.tolim.righthand.application.core.runtime.assistant.execution;

import cn.tolim.righthand.application.core.runtime.assistant.RuntimeLease;

public record AssistantRejectedDecisionEvidenceCommand(
        Long runId, Long mainAgentStepId, RuntimeLease lease, Long failedTextTaskId) {
    public AssistantRejectedDecisionEvidenceCommand(Long runId, Long mainAgentStepId, RuntimeLease lease) {
        this(runId, mainAgentStepId, lease, null);
    }
}
