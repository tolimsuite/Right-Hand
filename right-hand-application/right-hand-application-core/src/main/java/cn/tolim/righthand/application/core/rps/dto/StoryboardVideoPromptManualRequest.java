package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class StoryboardVideoPromptManualRequest {
    @NotNull(message = "{validation.application_core.rps.dto.storyboard_video_prompt_manual_request.1}")
    private Long storyboardId;

    @NotNull(message = "{validation.application_core.rps.dto.storyboard_video_prompt_manual_request.2}")
    @Size(
            min = 1,
            max = 20_000,
            message = "{validation.application_core.rps.dto.storyboard_video_prompt_manual_request.3}")
    private String videoPrompt;
}
