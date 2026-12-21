package cn.tolim.righthand.application.core.asset.audio.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ReferenceAudioDeleteRequest {

    @NotNull(message = "{validation.application_core.asset.audio.dto.reference_audio_delete_request.1}")
    private Long id;
}
