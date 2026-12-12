package cn.tolim.righthand.agent.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TaskCheckpointDto(List<String> providerTaskIds, List<CheckpointArtifactDto> artifacts,
                                String resumeToken, String updatedAt) {
}
