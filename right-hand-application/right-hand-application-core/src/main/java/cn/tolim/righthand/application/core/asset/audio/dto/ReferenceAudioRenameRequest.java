package cn.tolim.righthand.application.core.asset.audio.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ReferenceAudioRenameRequest {

    @NotNull(message = "{validation.application_core.asset.audio.dto.reference_audio_delete_request.1}")
    private Long id;

    @NotBlank(message = "{validation.application_core.asset.audio.dto.reference_audio_rename_request.1}")
    @Size(max = 128, message = "{validation.application_core.asset.audio.dto.reference_audio_rename_request.2}")
    private String audioName;
}
