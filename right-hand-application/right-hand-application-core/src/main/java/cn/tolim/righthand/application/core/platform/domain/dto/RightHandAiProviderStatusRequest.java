package cn.tolim.righthand.application.core.platform.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class RightHandAiProviderStatusRequest {
    @NotNull(message = "{validation.application_core.asset.audio.dto.audio_asset_delete_request.1}")
    private Long id;

    @NotBlank(message = "{validation.application_core.platform.domain.dto.right_hand_ai_provider_status_request.1}")
    private String status;
}
