package cn.tolim.righthand.application.core.runtime.assistant;

import lombok.Builder;
import lombok.Value;

public interface AssistantRuntimeSubmissionScopeGuard {
    String supportedContextKind();

    void assertStillAuthorized(Context context);

    @Value
    @Builder
    class Context {
        String contextKind;
        Long runId;
        Long userId;
        Long projectId;
        Long workspaceId;
        String objectId;
        Long objectVersion;
        String executorStrategy;
        String runtimeLeaseOwner;
        Long runtimeFencingToken;
        Long stepId;
        String toolCode;
        String operationKind;
        Long submissionFencingToken;
        Long mediaTaskId;
        String submissionPhase;
    }
}
