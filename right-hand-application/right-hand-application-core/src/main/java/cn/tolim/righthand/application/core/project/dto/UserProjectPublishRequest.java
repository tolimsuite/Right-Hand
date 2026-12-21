package cn.tolim.righthand.application.core.project.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UserProjectPublishRequest {

    @NotNull(message = "{validation.application_core.episode.dto.user_episode_create_request.1}")
    private Long id;

    @NotBlank(message = "{validation.application_core.project.dto.user_project_publish_request.1}")
    @Size(max = 500, message = "{validation.application_core.project.dto.user_project_publish_request.2}")
    private String projectDesc;

    @NotBlank(message = "{validation.application_core.project.dto.user_project_publish_request.3}")
    @Size(max = 500, message = "{validation.application_core.discovery.dto.user_discovery_submit_request.2}")
    private String coverUrl;
}
