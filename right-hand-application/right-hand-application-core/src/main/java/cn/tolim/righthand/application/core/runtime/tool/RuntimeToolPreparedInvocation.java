package cn.tolim.righthand.application.core.runtime.tool;

import cn.tolim.righthand.application.core.assistant.budget.AssistantBudgetOperationScope;
import cn.tolim.righthand.application.core.runtime.assistant.RuntimeLease;
import cn.tolim.righthand.application.core.runtime.service.RuntimeToolRegistry;
import lombok.Data;

@Data
public class RuntimeToolPreparedInvocation {
    private RuntimeToolRegistry.Descriptor descriptor;
    private Long runId;
    private Long userId;
    private Long runtimeStepId;
    private Long planRevision;
    private String stableStepId;
    private Integer attemptNo;
    private String operationKind;
    private String toolCode;
    private String contractVersion;
    private String schemaDigest;
    private String argumentsJson;
    private String argumentsDigest;
    private String contextManifestJson;
    private Long approvalId;
    private String approvedScopeDigest;
    private String idempotencyKey;
    private RuntimeLease runLease;
    private RuntimeLease stepLease;
    private AssistantBudgetOperationScope operationScope;
    private String preparedPayloadJson;
    private String preparedPayloadDigest;
    private RuntimeToolBillingIntent billingIntent;
}
