package cn.tolim.righthand.domain.approval;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Operation;

import java.time.Instant;
import java.util.List;
import java.util.regex.Pattern;

public record OperationApproval(Id approvalId, Id taskId, String operationsHash, List<Operation> operations,
                                ApprovalStatus status, Instant requestedAt, Instant decidedAt, String decidedBy) {

    // Cancelling a task closes its pending approvals without a human decider, so the actor is recorded as system.
    public static final String SYSTEM_DECIDER = "system";

    private static final Pattern OPERATIONS_HASH = Pattern.compile("^[0-9a-f]{64}$");

    public OperationApproval {
        Validate.notNull(approvalId, "approvalId");
        Validate.notNull(taskId, "taskId");
        Validate.matches(operationsHash, "operationsHash", OPERATIONS_HASH);
        operations = List.copyOf(Validate.notNull(operations, "operations"));
        Validate.notNull(status, "status");
        Validate.notNull(requestedAt, "requestedAt");
        boolean decided = status != ApprovalStatus.PENDING;
        Validate.isTrue(decided == (decidedAt != null), CommunalErrorCode.INVALID_ARGUMENT, "decidedAt");
        Validate.isTrue(decided == (decidedBy != null && !decidedBy.isBlank()),
                CommunalErrorCode.INVALID_ARGUMENT, "decidedBy");
    }
}
