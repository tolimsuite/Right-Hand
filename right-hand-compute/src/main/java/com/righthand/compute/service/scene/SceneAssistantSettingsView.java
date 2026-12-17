package com.righthand.compute.service.scene;

import java.time.Instant;

public record SceneAssistantSettingsView(
        boolean enabled,
        String poolCode,
        long eligibleNodeCount,
        Long updatedByUserId,
        Instant updatedAt) {
}
