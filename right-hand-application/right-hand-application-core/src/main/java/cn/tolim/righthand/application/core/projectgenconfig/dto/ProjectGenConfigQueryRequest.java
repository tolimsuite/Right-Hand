package cn.tolim.righthand.application.core.projectgenconfig.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ProjectGenConfigQueryRequest {
    @NotNull(message = "{validation.application_core.asset.audio.dto.reference_audio_list_request.1}")
    private Long projectId;

    private Long episodeId;
}
