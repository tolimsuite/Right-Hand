package com.righthand.skill.service.skill;

import com.righthand.skill.service.version.SkillVersionView;
import java.time.Instant;
import java.util.List;

public record SkillDetailView(
        long id,
        String code,
        String name,
        String description,
        String status,
        Long ownerUserId,
        Instant createdAt,
        Instant updatedAt,
        List<SkillVersionView> versions) {
    public SkillDetailView {
        versions = List.copyOf(versions);
    }
}
