package cn.tolim.righthand.application.core.assistant.skill;

import lombok.Data;

@Data
public class AssistantSkillBudgetEnvelope {
    private Long assistantRuntimeRunId;
    private Long assistantParentStepId;
    private Long assistantRuntimeRunFencingToken;
    private Long assistantParentStepFencingToken;
    private String assistantOuterStableStepKey;
    private Integer assistantAttemptNo;
    private Long billingAuthorizationId;
    private Long billingAuthorizationRevision;
    private Long payerUserId;
    private Long approvalId;
    private Long skillVersionId;
    private String packageDigest;
    private String approvedScopeDigest;
    private String approvedOperationScopeJson;
    private String approvedOperationScopeDigest;
}
