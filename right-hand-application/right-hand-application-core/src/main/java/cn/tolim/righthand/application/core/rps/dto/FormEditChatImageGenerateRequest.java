package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;

@Data
public class FormEditChatImageGenerateRequest {
    @NotNull(message = "{validation.application_core.rps.dto.form_edit_chat_image_generate_request.1}")
    private Long formId;

    @NotBlank(message = "{validation.application_core.rps.dto.form_edit_chat_image_generate_request.2}")
    private String genMode;

    private List<String> referenceImages;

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
        List<String> result = new ArrayList<>();
        if (referenceImages == null) {
            return result;
        }
        for (String url : referenceImages) {
            if (url != null && !url.isBlank()) {
                result.add(url.trim());
            }
        }
        return result;
    }
}
