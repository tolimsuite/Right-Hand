package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StoryboardImageUpscaleRequest {
    @NotNull(message = "{validation.application_core.storyboard.dto.delete_gen_record_request.2}")
    private Long genRecordId;

    @NotBlank(message = "{validation.application_core.rps.dto.form_edit_chat_image_generate_request.4}")
    private String modelCode;

    private String resolution;
}
