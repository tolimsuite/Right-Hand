package com.righthand.skill.service.resource;

import java.time.Instant;

public record SkillResourceView(
        long id,
        String path,
        String contentType,
        int size,
        String sha256,
        Instant createdAt) {
}
