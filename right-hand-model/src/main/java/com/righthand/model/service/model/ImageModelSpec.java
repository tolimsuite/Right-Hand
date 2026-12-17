package com.righthand.model.service.model;

import java.math.BigDecimal;

public record ImageModelSpec(
        long modelId,
        String modelCode,
        String displayName,
        long providerId,
        String providerCode,
        String protocol,
        String baseUrl,
        String apiKeyEnv,
        BigDecimal unitCost,
        String protocolDefinitionJson) {
}
