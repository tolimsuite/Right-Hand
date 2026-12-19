package cn.tolim.righthand.application.core.asset.audio.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AudioAssetDetailRequest {

    @NotNull(message = "主键不能为空")
    private Long id;
}
