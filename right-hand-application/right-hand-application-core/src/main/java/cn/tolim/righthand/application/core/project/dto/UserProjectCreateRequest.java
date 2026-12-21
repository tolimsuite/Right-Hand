package cn.tolim.righthand.application.core.project.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UserProjectCreateRequest {

    @NotBlank(message = "{validation.application_core.project.dto.user_project_create_request.1}")
    @Size(max = 100, message = "{validation.application_core.project.dto.user_project_create_request.2}")
    private String projectName;

    @Size(max = 500, message = "{validation.application_core.project.dto.user_project_create_request.3}")
    private String projectDesc;

    @NotBlank(message = "{validation.application_core.project.dto.user_project_create_request.4}")
    private String projectType;

    @MediaUrl
    private String coverUrl;

    private String aspectRatio;

    private String scriptType;

    @Size(max = 100, message = "{validation.application_core.project.dto.user_project_create_request.5}")
    private String videoStyleType;

    private String videoStyleValue;

    @Size(max = 20, message = "{validation.application_core.project.dto.user_project_create_request.6}")
    private String styleSource;

    private Long styleAssetId;

    private String defaultGenMode;

    private String defaultCreationMode;
}
