package com.righthand.skill.service.version;

import java.time.Instant;

public record SkillVersionView(
        long id,
        String version,
        String manifestJson,
        String packageDigest,
        Instant createdAt) {
}
