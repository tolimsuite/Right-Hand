package com.righthand.model.service;

import java.time.Instant;

public record ModelProviderView(
        long id,
        String code,
        String displayName,
        String protocol,
        String baseUrl,
        String apiKeyEnv,
        boolean enabled,
        Instant createdAt,
        Instant updatedAt) {
}
