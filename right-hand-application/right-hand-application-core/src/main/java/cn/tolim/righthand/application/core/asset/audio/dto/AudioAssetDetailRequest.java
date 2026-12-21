package cn.tolim.righthand.application.core.asset.audio.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AudioAssetDetailRequest {

    @NotNull(message = "{validation.application_core.asset.audio.dto.audio_asset_delete_request.1}")
    private Long id;
}
