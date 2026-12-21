package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.Collections;
import java.util.List;
import lombok.Data;

@Data
public class StoryboardEditImageGenerateRequest {
    @NotNull(message = "{validation.application_core.storyboard.dto.delete_gen_record_request.1}")
    private Long storyboardId;

    @NotBlank(message = "{validation.application_core.storyboard.dto.storyboard_edit_image_generate_request.1}")
    private String referenceImage;

    @NotBlank(message = "{validation.application_core.rps.dto.form_edit_chat_image_generate_request.3}")
    private String prompt;

    @NotBlank(message = "{validation.application_core.rps.dto.form_edit_chat_image_generate_request.4}")
    private String modelCode;

    @NotBlank(message = "{validation.application_core.rps.dto.form_edit_chat_image_generate_request.5}")
    private String aspectRatio;

    @NotBlank(message = "{validation.application_core.rps.dto.form_edit_chat_image_generate_request.6}")
    private String size;

    @NotNull(message = "{validation.application_core.rps.dto.form_edit_chat_image_generate_request.7}")
    @Min(value = 1, message = "{validation.application_core.rps.dto.form_edit_chat_image_generate_request.8}")
    @Max(value = 4, message = "{validation.application_core.rps.dto.form_edit_chat_image_generate_request.8}")
    private Integer imageCount;

    public List<String> referenceImagesAsList() {
        return referenceImage == null || referenceImage.isBlank()
                ? Collections.emptyList()
                : Collections.singletonList(referenceImage);
    }
}
