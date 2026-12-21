package cn.tolim.righthand.application.core.rps.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Data;

@Data
public class RpsFormImageUpdateRequest {
    @NotNull(message = "{validation.application_core.rps.dto.form_card_image_generate_request.1}")
    private Long imageId;

    @Size(max = 120, message = "{validation.application_core.rps.dto.rps_form_image_create_request.2}")
    private String name;

    @MediaUrl
    private String imageUrl;

    private Integer descriptionIndex;

    private List<String> referenceImages;
}
