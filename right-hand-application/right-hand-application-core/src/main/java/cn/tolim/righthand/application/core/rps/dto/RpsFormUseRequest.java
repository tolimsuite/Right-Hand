package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class RpsFormUseRequest {

    @NotNull(message = "{validation.application_core.rps.dto.form_image_generate_request.1}")
    private Long id;
}
