package com.righthand.skill.service.resource;

import java.time.Instant;

public record SkillResourceDetailView(
        long id,
        String path,
        String contentType,
        int size,
        String sha256,
        String content,
        Instant createdAt) {
}
