package cn.tolim.righthand.application.core.asset.audio.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ReferenceAudioUploadRequest {

    @NotNull(message = "{validation.application_core.asset.audio.dto.reference_audio_list_request.1}")
    private Long projectId;

    private Long episodeId;

    @NotBlank(message = "{validation.application_core.asset.audio.dto.reference_audio_rename_request.1}")
    @Size(max = 128, message = "{validation.application_core.asset.audio.dto.reference_audio_rename_request.2}")
    private String audioName;

    @MediaUrl
    @NotBlank(message = "{validation.application_core.asset.audio.dto.reference_audio_upload_request.1}")
    @Size(max = 500, message = "{validation.application_core.asset.audio.dto.reference_audio_upload_request.2}")
    private String audioUrl;
}
