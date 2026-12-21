package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Data;

@Data
public class StoryboardVideoFromImageGenerateRequest {
    @NotEmpty(message = "{validation.application_core.rps.dto.storyboard_video_prompt_manual_request.1}")
    private List<Long> storyboardIds;

    private List<String> images;

    private String modelName;

    private String videoPrompt;

    private Long baseImageRecordId;

    private String aspectRatio;

    private String resolution;

    private Integer durationSeconds;

    private Integer count;

    private Boolean generateAudio;

    private List<Long> referenceAudioRecordIds;

    private List<Long> referenceAudioIds;

    private String userInputText;
}
