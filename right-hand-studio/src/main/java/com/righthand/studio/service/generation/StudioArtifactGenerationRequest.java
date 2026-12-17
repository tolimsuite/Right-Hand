package com.righthand.studio.service.generation;

import com.righthand.model.service.model.AvailableModelView;
import com.righthand.studio.service.stage.StudioStage;

public record StudioArtifactGenerationRequest(
        long jobId,
        long episodeId,
        long ownerUserId,
        StudioStage stage,
        StudioArtifactType artifactType,
        String input,
        String size,
        Long workspaceId,
        String nodeId,
        AvailableModelView model) {
}
