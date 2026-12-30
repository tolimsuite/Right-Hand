package cn.tolim.righthand.consumer.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record BrainIdLogoutUrlResponse(
        @Schema(description = "BrainID end-session URL; empty when no logout endpoint can be derived")
        String logoutUrl) {}
