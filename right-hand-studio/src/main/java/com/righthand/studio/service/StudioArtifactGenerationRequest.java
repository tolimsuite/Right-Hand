package com.righthand.studio.service;

import com.righthand.model.service.AvailableModelView;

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
