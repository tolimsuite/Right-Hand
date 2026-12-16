package com.righthand.model.service;

public record SaveModelProviderCommand(
        String code,
        String displayName,
        String protocol,
        String baseUrl,
        String apiKeyEnv,
        boolean enabled) {
}
