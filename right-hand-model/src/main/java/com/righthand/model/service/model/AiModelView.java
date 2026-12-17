package com.righthand.model.service.model;

import java.math.BigDecimal;
import java.time.Instant;

public record AiModelView(
        long id,
        long providerId,
        String modelCode,
        String displayName,
        String capability,
        BigDecimal unitCost,
        boolean enabled,
        Instant createdAt,
        Instant updatedAt) {
}
