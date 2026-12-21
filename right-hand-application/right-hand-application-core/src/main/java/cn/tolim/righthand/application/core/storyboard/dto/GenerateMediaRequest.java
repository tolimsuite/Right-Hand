package cn.tolim.righthand.application.core.storyboard.dto;

import cn.tolim.righthand.application.core.domain.dto.GenerationParams;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class GenerateMediaRequest {

    @NotNull(message = "{validation.application_core.rps.dto.storyboard_video_prompt_manual_request.1}")
    private Long storyboardId;

    @NotBlank(message = "{validation.application_core.storyboard.dto.generate_media_request.1}")
    private String genType;

    @NotNull(message = "{validation.application_core.storyboard.dto.generate_media_request.2}")
    private Long modelId;

    private String userInputText;

    private Long baseImageId;

    private Long firstImageId;

    private Long lastImageId;

    private Integer videoDuration;

    private String aspectRatio;

    private String soundDesc;

    private GenerationParams genParams;
}
