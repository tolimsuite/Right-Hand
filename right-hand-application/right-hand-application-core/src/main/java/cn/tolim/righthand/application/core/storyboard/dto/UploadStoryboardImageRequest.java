package cn.tolim.righthand.application.core.storyboard.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class UploadStoryboardImageRequest {

    @NotNull(message = "{validation.application_core.storyboard.dto.upload_storyboard_image_request.1}")
    private Long projectId;

    @NotNull(message = "{validation.application_core.storyboard.dto.upload_storyboard_image_request.2}")
    private Long episodeId;

    @NotNull(message = "{validation.application_core.rps.dto.storyboard_image_prompt_batch_request.1}")
    private Long storyboardId;

    @NotBlank(message = "{validation.application_core.storyboard.dto.upload_storyboard_image_request.3}")
    @MediaUrl
    private String imageUrl;

    @Pattern(
            regexp = "image|video",
            message = "{validation.application_core.storyboard.dto.upload_storyboard_image_request.4}")
    private String mediaType = "image";

    private Integer videoDuration;
}
