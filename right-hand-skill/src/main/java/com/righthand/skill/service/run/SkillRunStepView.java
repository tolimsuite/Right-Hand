package com.righthand.skill.service.run;

import java.time.Instant;

public record SkillRunStepView(
        long id,
        int stepNo,
        String instruction,
        String output,
        String status,
        String errorCode,
        String errorMessage,
        Instant createdAt,
        Instant updatedAt) {
}
