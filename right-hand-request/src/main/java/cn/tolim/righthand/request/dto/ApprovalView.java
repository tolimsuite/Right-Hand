package cn.tolim.righthand.request.dto;

public record ApprovalView(String approvalId, String taskId, String operationsHash, String status,
                           String requestedAt, String decidedAt, String decidedBy) {
}
