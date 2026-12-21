package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Data;

@Data
public class StoryboardImageGenerateRequest {
    @NotEmpty(message = "{validation.application_core.rps.dto.storyboard_video_prompt_manual_request.1}")
    private List<Long> storyboardIds;

    private String agentCode;

    private String imagePrompt;

    private List<StoryboardImageReference> imageReferences;

    private String modelName;

    private String aspectRatio;

    private String size;

    private Integer count;

    private String negativePrompt;

    private String userInputText;
}
