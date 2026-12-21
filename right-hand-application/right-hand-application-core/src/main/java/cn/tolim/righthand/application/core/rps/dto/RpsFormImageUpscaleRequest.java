package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class RpsFormImageUpscaleRequest {
    @NotNull(message = "{validation.application_core.rps.dto.form_card_image_generate_request.1}")
    private Long imageId;

    @NotBlank(message = "{validation.application_core.rps.dto.rps_form_image_upscale_request.1}")
    private String modelCode;

    private String resolution;
}
