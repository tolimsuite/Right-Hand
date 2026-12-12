package cn.tolim.righthand.request.dto;

import java.util.List;

public record ApprovalView(String approvalId, String taskId, String operationsHash, String status,
                           List<OperationDto> operations, String requestedAt, String decidedAt, String decidedBy) {
}
