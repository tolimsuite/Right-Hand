package cn.tolim.righthand.application.core.rps.voice.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class RoleVoiceUnbindRequest {
    @NotNull(message = "角色不能空")
    private Long assetId;
}
