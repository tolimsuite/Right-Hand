package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

@Data
public class StoryboardVideoWithPromptRequest {
    @NotNull(message = "{validation.application_core.episode.dto.user_episode_create_request.1}")
    private Long projectId;

    @NotNull(message = "{validation.application_core.episode.dto.user_episode_delete_request.1}")
    private Long episodeId;

    private List<Long> storyboardIds;

    private String agentCode;

    private String modelCode;

    private Boolean overwrite;

    private String continuityMode;

    private Long previousStoryboardId;

    private String genModelName;

    private String genAspectRatio;

    private String genResolution;

    private Integer genDurationSeconds;

    private Boolean genGenerateAudio;
}
