package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.NotBlank;

public record ApprovalCreateRequest(@NotBlank String taskId, @NotBlank String operationsHash) {
}
