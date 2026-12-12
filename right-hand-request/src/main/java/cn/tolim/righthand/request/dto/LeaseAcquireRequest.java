package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.NotBlank;

public record LeaseAcquireRequest(@NotBlank String nodeId, Long ttlSeconds) {
}
