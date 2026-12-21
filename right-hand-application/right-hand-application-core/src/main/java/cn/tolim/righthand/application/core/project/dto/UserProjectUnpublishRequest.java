package cn.tolim.righthand.application.core.project.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UserProjectUnpublishRequest {

    @NotNull(message = "{validation.application_core.episode.dto.user_episode_create_request.1}")
    private Long id;
}
