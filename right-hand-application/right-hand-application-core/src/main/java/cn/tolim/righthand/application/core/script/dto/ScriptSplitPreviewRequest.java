package cn.tolim.righthand.application.core.script.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ScriptSplitPreviewRequest {
    private Long firstEpisodeNo;

    @NotNull(message = "{validation.application_core.episode.dto.user_episode_create_request.1}")
    private Long projectId;

    @NotBlank(message = "{validation.application_core.script.dto.script_split_preview_request.1}")
    @Size(max = 4_000_000, message = "{validation.application_core.script.dto.script_split_preview_request.2}")
    private String scriptText;

    @Size(max = 100, message = "{validation.application_core.script.dto.script_split_preview_request.3}")
    private String episodeKeyword;
}
