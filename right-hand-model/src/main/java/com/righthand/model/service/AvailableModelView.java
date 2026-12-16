package com.righthand.model.service;

import java.math.BigDecimal;

public record AvailableModelView(
        String modelCode,
        String displayName,
        String capability,
        BigDecimal unitCost,
        String providerCode,
        String providerDisplayName,
        String protocol) {
}
