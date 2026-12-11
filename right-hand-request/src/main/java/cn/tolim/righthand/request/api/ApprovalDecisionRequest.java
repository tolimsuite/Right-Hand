package cn.tolim.righthand.request.api;

import jakarta.validation.constraints.NotBlank;

public record ApprovalDecisionRequest(@NotBlank String decidedBy) {
}
