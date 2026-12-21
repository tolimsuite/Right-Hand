package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StoryboardDetailRequest {

    @NotNull(message = "{validation.application_core.rps.dto.storyboard_video_prompt_manual_request.1}")
    private Long id;
}
