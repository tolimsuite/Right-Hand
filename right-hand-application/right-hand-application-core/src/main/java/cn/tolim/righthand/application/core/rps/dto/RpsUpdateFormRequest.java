package cn.tolim.righthand.application.core.rps.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RpsUpdateFormRequest {

    @NotNull(message = "{validation.application_core.rps.dto.form_image_generate_request.1}")
    private Long id;

    @Size(max = 100, message = "{validation.application_core.rps.dto.rps_form_create_request.2}")
    private String name;

    @Size(max = 200, message = "{validation.application_core.rps.dto.rps_form_create_request.3}")
    private String changeReason;

    private String promptText;

    @JsonAlias("asset_type")
    private String assetType;

    @JsonAlias("prompt_version")
    private String promptVersion;

    @JsonAlias("appearance_id")
    private Integer appearanceId;

    private String descriptions;
    private String title;

    private String prompt;

    @JsonAlias("prompt_type")
    private String promptType;

    @JsonAlias("aspect_ratio")
    private String aspectRatio;

    private SceneViewpoints viewpoints;

    @JsonAlias("image_usage")
    private String imageUsage;

    private String reference;

    @Data
    public static class SceneViewpoints {
        private String north;
        private String south;
        private String west;
        private String east;
    }
}
