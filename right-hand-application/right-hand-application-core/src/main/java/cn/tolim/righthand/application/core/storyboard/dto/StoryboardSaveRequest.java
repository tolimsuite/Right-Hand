package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StoryboardSaveRequest {

    @NotNull(message = "{validation.application_core.rps.dto.storyboard_video_prompt_manual_request.1}")
    private Long id;

    private String title;

    private String storyScript;

    private java.util.List<StoryboardImageReference> scriptImageReferences;

    private String dialogueText;

    private Integer sortOrder;
}
