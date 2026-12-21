package cn.tolim.righthand.application.core.rps.voice.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class RoleVoiceUnbindRequest {
    @NotNull(message = "{validation.application_core.rps.voice.dto.role_voice_bind_request.1}")
    private Long assetId;
}
