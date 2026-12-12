package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.NotBlank;

public record LeaseRenewRequest(@NotBlank String token, Long ttlSeconds) {
}
