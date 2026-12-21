package cn.tolim.righthand.application.core.episode.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UserEpisodeCreateRequest {

    @NotNull(message = "{validation.application_core.episode.dto.user_episode_create_request.1}")
    private Long projectId;

    @NotBlank(message = "{validation.application_core.episode.dto.user_episode_create_request.2}")
    @Size(max = 100, message = "{validation.application_core.episode.dto.user_episode_create_request.3}")
    private String comicTitle;

    @Size(max = 500, message = "{validation.application_core.episode.dto.user_episode_create_request.4}")
    private String comicDesc;

    @MediaUrl
    @Size(max = 500, message = "{validation.application_core.discovery.dto.user_discovery_submit_request.2}")
    private String comicCoverUrl;

    private String genMode;

    private String creationMode;
}
