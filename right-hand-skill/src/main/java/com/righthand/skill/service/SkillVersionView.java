package com.righthand.skill.service;

import java.time.Instant;

public record SkillVersionView(
        long id,
        String version,
        String manifestJson,
        String packageDigest,
        Instant createdAt) {
}
