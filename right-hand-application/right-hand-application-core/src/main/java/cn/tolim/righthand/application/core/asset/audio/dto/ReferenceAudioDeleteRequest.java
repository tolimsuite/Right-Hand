package cn.tolim.righthand.application.core.asset.audio.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ReferenceAudioDeleteRequest {

    @NotNull(message = "主键不能空")
    private Long id;
}
