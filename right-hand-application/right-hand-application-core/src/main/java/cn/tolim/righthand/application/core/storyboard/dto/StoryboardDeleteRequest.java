package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Data;

@Data
public class StoryboardDeleteRequest {

    @NotEmpty(message = "{validation.application_core.rps.dto.storyboard_video_prompt_manual_request.1}")
    private List<Long> ids;
}
