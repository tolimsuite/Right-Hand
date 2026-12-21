package cn.tolim.righthand.application.core.episode.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UserEpisodeSubmitAuditRequest {

    @NotNull(message = "{validation.application_core.episode.dto.user_episode_delete_request.1}")
    private Long id;
}
