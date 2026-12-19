package cn.tolim.righthand.application.core.runtime.assistant.admission;

import cn.tolim.righthand.application.core.runtime.assistant.RuntimeLease;
import lombok.Data;

@Data
public class RuntimeOperationSubmissionClaim {
    private Long runId;
    private Long userId;
    private Long stepId;
    private Long approvalId;
    private String operationKind;
    private String idempotencyKey;
    private RuntimeLease runLease;
    private RuntimeLease stepLease;
}
