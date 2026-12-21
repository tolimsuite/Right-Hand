package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class GenRecordListRequest {

    @NotNull(message = "{validation.application_core.rps.dto.storyboard_video_prompt_manual_request.1}")
    private Long storyboardId;

    private String genType;
}
