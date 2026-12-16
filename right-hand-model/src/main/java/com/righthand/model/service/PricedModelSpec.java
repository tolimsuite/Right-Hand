package com.righthand.model.service;

import java.math.BigDecimal;

public record PricedModelSpec(
        long modelId,
        String modelCode,
        String displayName,
        String capability,
        BigDecimal unitCost) {
}
