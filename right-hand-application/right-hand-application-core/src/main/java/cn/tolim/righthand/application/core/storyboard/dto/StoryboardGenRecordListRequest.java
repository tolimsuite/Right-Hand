package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StoryboardGenRecordListRequest {
    @NotNull(message = "{validation.application_core.storyboard.dto.storyboard_gen_record_list_request.1}")
    private Long projectId;

    @NotNull(message = "{validation.application_core.storyboard.dto.set_final_image_request.1}")
    private Long episodeId;

    private Long storyboardId;

    @NotBlank(message = "{validation.application_core.storyboard.dto.storyboard_gen_record_list_request.2}")
    private String type;
}
