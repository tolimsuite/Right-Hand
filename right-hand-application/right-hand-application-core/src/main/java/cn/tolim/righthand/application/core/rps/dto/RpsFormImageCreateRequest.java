package cn.tolim.righthand.application.core.rps.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RpsFormImageCreateRequest {
    @NotNull(message = "{validation.application_core.rps.dto.form_image_generate_request.1}")
    private Long formId;

    @NotBlank(message = "{validation.application_core.rps.dto.rps_form_image_create_request.1}")
    @MediaUrl
    private String imageUrl;

    @Size(max = 120, message = "{validation.application_core.rps.dto.rps_form_image_create_request.2}")
    private String name;

    @NotBlank(message = "{validation.application_core.rps.dto.rps_form_image_create_request.3}")
    private String sourceType;
}
