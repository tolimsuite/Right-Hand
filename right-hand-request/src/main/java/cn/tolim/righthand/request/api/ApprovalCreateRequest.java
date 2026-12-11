package cn.tolim.righthand.request.api;

import jakarta.validation.constraints.NotBlank;

public record ApprovalCreateRequest(@NotBlank String taskId, @NotBlank String operationsHash) {
}
