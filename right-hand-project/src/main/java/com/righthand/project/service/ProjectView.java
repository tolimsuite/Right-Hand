package com.righthand.project.service;

import java.time.Instant;

public record ProjectView(
        long id,
        String name,
        String description,
        long ownerUserId,
        long workspaceId,
        Instant createdAt,
        Instant updatedAt) {
}
