package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

@Data
public class StoryboardImageReferenceResolveRequest {
    @NotNull(message = "{validation.application_core.episode.dto.user_episode_create_request.1}")
    private Long projectId;

    @NotNull(message = "{validation.application_core.episode.dto.user_episode_delete_request.1}")
    private Long episodeId;

    private String imagePrompt;

    private List<Long> referenceAudioRecordIds;

    private List<Long> referenceAudioIds;
}
