package com.righthand.studio.service;

public record StudioGenerationJobCommand(
        String stage,
        String artifactType,
        String modelCode,
        String input,
        String size,
        Long workspaceId,
        String nodeId,
        String clientRequestId) {
}
