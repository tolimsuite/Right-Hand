package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

@Data
public class StoryboardAudioBatchRequest {

    @NotNull(message = "{validation.application_core.episode.dto.user_episode_create_request.1}")
    private Long projectId;

    @NotNull(message = "{validation.application_core.episode.dto.user_episode_delete_request.1}")
    private Long episodeId;

    private List<Long> storyboardIds;

    private Long voiceLibraryId;

    private Long voiceModelId;

    private String timbreCode;

    private Boolean overwrite;

    private String emotion;

    @Min(value = 1, message = "{validation.application_core.storyboard.dto.generate_audio_request.2}")
    @Max(value = 5, message = "{validation.application_core.storyboard.dto.generate_audio_request.2}")
    private Integer emotionScale;

    @Min(value = -50, message = "{validation.application_core.storyboard.dto.generate_audio_request.3}")
    @Max(value = 100, message = "{validation.application_core.storyboard.dto.generate_audio_request.3}")
    private Integer speechRate;

    @Min(value = -50, message = "{validation.application_core.storyboard.dto.generate_audio_request.4}")
    @Max(value = 100, message = "{validation.application_core.storyboard.dto.generate_audio_request.4}")
    private Integer loudnessRate;

    @Min(value = -12, message = "{validation.application_core.storyboard.dto.generate_audio_request.5}")
    @Max(value = 12, message = "{validation.application_core.storyboard.dto.generate_audio_request.5}")
    private Integer pitch;

    private String resolution;
}
