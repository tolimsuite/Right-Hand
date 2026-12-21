package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

@Data
public class StoryboardImageWithPromptRequest {
    @NotNull(message = "{validation.application_core.episode.dto.user_episode_create_request.1}")
    private Long projectId;

    @NotNull(message = "{validation.application_core.episode.dto.user_episode_delete_request.1}")
    private Long episodeId;

    @NotEmpty(message = "{validation.application_core.rps.dto.storyboard_image_prompt_batch_request.1}")
    private List<
                    @NotNull(message = "{validation.application_core.rps.dto.storyboard_image_prompt_batch_request.1}")
                    Long>
            storyboardIds;

    private String agentCode;

    private String modelCode;

    private Boolean overwrite;

    private String genAgentCode;

    private String genModelName;

    private String genAspectRatio;

    private String genSize;

    private String genNegativePrompt;
}
