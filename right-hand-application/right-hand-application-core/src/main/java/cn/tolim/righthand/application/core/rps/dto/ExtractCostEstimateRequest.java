package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

@Data
public class ExtractCostEstimateRequest {
    @NotNull(message = "{validation.application_core.episode.dto.user_episode_create_request.1}")
    private Long projectId;

    private Long episodeId;

    private List<String> extractTypes;

    private String extractScope;
}
