package com.righthand.skill.service.skill;

import java.time.Instant;

public record SkillView(
        long id,
        String code,
        String name,
        String description,
        String status,
        Long ownerUserId,
        Instant createdAt,
        Instant updatedAt) {
}
