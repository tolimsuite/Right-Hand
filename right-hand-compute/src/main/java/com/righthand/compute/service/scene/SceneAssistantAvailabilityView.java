package com.righthand.compute.service.scene;

public record SceneAssistantAvailabilityView(
        boolean available,
        boolean globalEnabled,
        boolean userEnabled,
        String poolCode,
        long eligibleNodeCount,
        String reason) {
}
