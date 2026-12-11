package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;
import java.util.List;

public record TaskCheckpoint(List<String> providerTaskIds, List<CheckpointArtifact> artifacts,
                             String resumeToken, Instant updatedAt) {

    public TaskCheckpoint {
        providerTaskIds = List.copyOf(Validate.notNull(providerTaskIds, "providerTaskIds"));
        artifacts = List.copyOf(Validate.notNull(artifacts, "artifacts"));
        Validate.notNull(updatedAt, "updatedAt");
    }
}
