package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class FormMultiViewImageGenerateRequest {
    @NotNull(message = "{validation.application_core.rps.dto.form_edit_chat_image_generate_request.1}")
    private Long formId;

    @NotBlank(message = "{validation.application_core.rps.dto.form_multi_view_image_generate_request.1}")
    private String imageUrl;

    @NotBlank(message = "{validation.application_core.rps.dto.form_multi_view_image_generate_request.2}")
    private String anglePrompt;

    @NotBlank(message = "{validation.application_core.rps.dto.form_edit_chat_image_generate_request.4}")
    private String modelCode;

    private String aspectRatio;
}
