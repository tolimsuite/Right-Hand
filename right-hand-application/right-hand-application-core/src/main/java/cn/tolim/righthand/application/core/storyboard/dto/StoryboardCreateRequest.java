package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StoryboardCreateRequest {

    @NotNull(message = "{validation.application_core.episode.dto.user_episode_create_request.1}")
    private Long projectId;

    private Long episodeId;

    private String title;

    private Long sourceStoryboardId;

    @jakarta.validation.constraints.Min(
            value = 0,
            message = "{validation.application_core.storyboard.dto.storyboard_create_request.1}")
    private Long insertAfterSort;
}
