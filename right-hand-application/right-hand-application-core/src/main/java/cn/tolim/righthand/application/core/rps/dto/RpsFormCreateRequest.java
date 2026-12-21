package cn.tolim.righthand.application.core.rps.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Data;

@Data
public class RpsFormCreateRequest {

    @NotNull(message = "{validation.application_core.episode.dto.user_episode_create_request.1}")
    private Long projectId;

    @NotNull(message = "{validation.application_core.episode.dto.user_episode_delete_request.1}")
    private Long episodeId;

    @NotNull(message = "{validation.application_core.rps.dto.rps_form_create_request.1}")
    private Long assetId;

    @MediaUrl
    private String imageUrl;

    @Size(max = 100, message = "{validation.application_core.rps.dto.rps_form_create_request.2}")
    private String name;

    @Size(max = 200, message = "{validation.application_core.rps.dto.rps_form_create_request.3}")
    private String changeReason;

    private String sourceType;
    private String promptText;

    @JsonAlias("asset_type")
    private String assetType;

    @JsonAlias("prompt_version")
    private String promptVersion;

    @JsonAlias("appearance_id")
    private Integer appearanceId;

    private String descriptions;
    private String summary;

    private String introduction;

    @JsonAlias("has_crowd")
    private Integer hasCrowd;

    @JsonAlias("crowd_description")
    private String crowdDescription;

    @JsonAlias("available_slots")
    private List<String> availableSlots;
}
