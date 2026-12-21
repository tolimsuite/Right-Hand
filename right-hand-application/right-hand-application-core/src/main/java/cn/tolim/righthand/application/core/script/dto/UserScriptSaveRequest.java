package cn.tolim.righthand.application.core.script.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UserScriptSaveRequest {

    @NotNull(message = "{validation.application_core.episode.dto.user_episode_create_request.1}")
    private Long projectId;

    @NotNull(message = "{validation.application_core.script.dto.user_script_auto_save_request.1}")
    private Long episodeId;

    @NotBlank(message = "{validation.application_core.script.dto.script_split_preview_request.1}")
    private String originalText;

    private Long baseScriptId;

    private String baseContentHash;
}
