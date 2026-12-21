package cn.tolim.righthand.application.core.projectgenconfig.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

@Data
public class SaveProjectGenConfigRequest {
    @NotNull(message = "{validation.application_core.asset.audio.dto.reference_audio_list_request.1}")
    private Long projectId;

    private Long episodeId;

    @NotEmpty(message = "{validation.application_core.projectgenconfig.dto.save_project_gen_config_request.1}")
    private List<ProjectGenConfigItem> configs;
}
