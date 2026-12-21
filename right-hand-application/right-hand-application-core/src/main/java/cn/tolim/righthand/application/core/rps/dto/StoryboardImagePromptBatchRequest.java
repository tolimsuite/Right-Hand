package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Data;

@Data
public class StoryboardImagePromptBatchRequest {
    @NotNull(message = "{validation.application_core.episode.dto.user_episode_create_request.1}")
    private Long projectId;

    @NotNull(message = "{validation.application_core.episode.dto.user_episode_delete_request.1}")
    private Long episodeId;

    @NotEmpty(message = "{validation.application_core.rps.dto.storyboard_image_prompt_batch_request.1}")
    @Size(max = 100, message = "{validation.application_core.rps.dto.storyboard_image_prompt_batch_request.2}")
    private List<
                    @NotNull(message = "{validation.application_core.rps.dto.storyboard_image_prompt_batch_request.1}")
                    Long>
            storyboardIds;

    private String agentCode;

    private String modelCode;

    private Boolean overwrite;
}
