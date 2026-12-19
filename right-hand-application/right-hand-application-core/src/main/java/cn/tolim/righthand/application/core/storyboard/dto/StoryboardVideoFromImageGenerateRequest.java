package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Data;

@Data
public class StoryboardVideoFromImageGenerateRequest {
    @NotEmpty(message = "分镜ID不能为空")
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
