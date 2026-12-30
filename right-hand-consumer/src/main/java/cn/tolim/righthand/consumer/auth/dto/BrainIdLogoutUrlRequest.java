package cn.tolim.righthand.consumer.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BrainIdLogoutUrlRequest(
        @Schema(description = "Allowed RightHand URL that BrainID should redirect back to after logout")
        @NotBlank(message = "{validation.consumer.auth.brain_id_logout_url_request.1}")
        @Size(max = 2048, message = "{validation.consumer.auth.brain_id_logout_url_request.2}")
        String returnTo) {}
