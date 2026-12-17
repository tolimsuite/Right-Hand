package com.righthand.model.service.provider;

public record SaveModelProviderCommand(
        String code,
        String displayName,
        String protocol,
        String baseUrl,
        String apiKeyEnv,
        boolean enabled) {
}
