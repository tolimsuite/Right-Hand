package cn.tolim.righthand.application.core.runtime.assistant.execution;

import java.util.List;

public record AssistantPlanExecutionResult(
        Long childStepId,
        String status,
        String nextAction,
        List<String> outputArtifactRefs,
        Long mediaTaskId,
        String safeSummary,
        String errorCode,
        boolean retryable) {
    public AssistantPlanExecutionResult {
        outputArtifactRefs = outputArtifactRefs == null ? List.of() : List.copyOf(outputArtifactRefs);
    }
}
