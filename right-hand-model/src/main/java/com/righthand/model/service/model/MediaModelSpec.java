package com.righthand.model.service.model;

import java.math.BigDecimal;

public record MediaModelSpec(
        String modelCode,
        String capability,
        String protocol,
        BigDecimal unitCost,
        String providerCode,
        String baseUrl,
        String apiKeyEnv,
        String protocolDefinitionJson) {
}
