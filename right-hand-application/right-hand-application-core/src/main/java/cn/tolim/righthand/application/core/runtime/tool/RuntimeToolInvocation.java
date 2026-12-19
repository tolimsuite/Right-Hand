package cn.tolim.righthand.application.core.runtime.tool;

import cn.tolim.righthand.application.core.assistant.budget.AssistantBudgetOperationScope;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext;
import cn.tolim.righthand.application.core.runtime.assistant.RuntimeLease;
import com.alibaba.fastjson2.annotation.JSONField;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
public class RuntimeToolInvocation {
    private Long runId;
    private Long userId;
    private Long planRevision;
    private Long runtimeStepId;
    private String stableStepId;
    private Integer attemptNo;
    private String operationKind;
    private String toolCode;
    private String contractVersion;
    private String schemaDigest;
    private String argumentsJson;
    private String argumentsDigest;
    private String contextManifestJson;

    @JsonIgnore
    @JSONField(serialize = false, deserialize = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private transient String verifiedPresentationRevisionsJson;

    private Long approvalId;
    private String approvedScopeDigest;
    private String idempotencyKey;
    private RuntimeLease lease;
    private AssistantBudgetOperationScope operationScope;

    @JsonIgnore
    @JSONField(serialize = false, deserialize = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private transient String assistantReferencePrompt;

    @JsonIgnore
    @JSONField(serialize = false, deserialize = false)
    private BillingBudgetContext billingBudgetContext;
}
