package cn.tolim.righthand.application.core.rps.voice.dto;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import lombok.Data;

@Data
public class RoleVoiceBindRequest {
    @NotNull(message = "角色不能空")
    private Long assetId;

    private Long voiceLibraryId;

    private Long personalAudioAssetId;

    private BigDecimal overrideSpeed;

    private BigDecimal overridePitch;

    private String overrideEmotion;

    private Long referenceAudioId;
}
