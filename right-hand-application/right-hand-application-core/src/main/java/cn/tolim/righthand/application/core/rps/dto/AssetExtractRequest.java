package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import lombok.Data;

@Data
public class AssetExtractRequest {
    @NotNull(message = "{validation.application_core.episode.dto.user_episode_create_request.1}")
    private Long projectId;

    private Long episodeId;

    @NotEmpty(message = "{validation.application_core.rps.dto.asset_extract_request.1}")
    @Size(max = 3, message = "{validation.application_core.rps.dto.asset_extract_request.2}")
    private List<String> extractTypes;

    private String extractScope;

    @NotEmpty(message = "{validation.application_core.agent.dto.agent_info_request.1}")
    private Map<String, String> agentCodes;

    private Map<String, String> modelCodes;

    private Boolean overwrite;
}
