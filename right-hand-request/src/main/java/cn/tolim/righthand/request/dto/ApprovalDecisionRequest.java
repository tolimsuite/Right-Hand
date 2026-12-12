package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.NotBlank;

public record ApprovalDecisionRequest(@NotBlank String decidedBy) {
}
