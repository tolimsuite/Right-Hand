package com.righthand.model.service.model;

import java.math.BigDecimal;

public record SaveModelCommand(
        long providerId,
        String modelCode,
        String displayName,
        String capability,
        BigDecimal unitCost,
        boolean enabled) {
}
