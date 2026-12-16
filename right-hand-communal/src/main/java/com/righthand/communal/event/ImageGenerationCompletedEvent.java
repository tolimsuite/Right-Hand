package com.righthand.communal.event;

public record ImageGenerationCompletedEvent(
        long taskId,
        long ownerUserId,
        Long workspaceId,
        String nodeId,
        long assetId,
        String imageUrl) {
    public ImageGenerationCompletedEvent {
        if ((workspaceId == null) != (nodeId == null)) {
            throw new IllegalArgumentException("workspaceId and nodeId must be present together.");
        }
        if (nodeId != null && nodeId.isBlank()) {
            throw new IllegalArgumentException("nodeId must not be blank.");
        }
        if (imageUrl == null || imageUrl.isBlank()) {
            throw new IllegalArgumentException("imageUrl must not be blank.");
        }
    }
}