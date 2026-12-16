package com.righthand.sandbox.infrastructure.tencent;

import com.righthand.sandbox.config.SandboxSettings;
import com.righthand.sandbox.domain.SandboxDomainException;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class SandboxApiKeyProvider {
    private final SandboxSettings settings;
    private final Environment environment;

    public SandboxApiKeyProvider(SandboxSettings settings, Environment environment) {
        this.settings = settings;
        this.environment = environment;
    }

    public String requireApiKey() {
        if (!settings.enabled()) {
            throw new SandboxDomainException("SANDBOX_NOT_CONFIGURED", "Sandbox integration is not enabled.");
        }
        String apiKey = environment.getProperty(settings.apiKeyEnv());
        if (!StringUtils.hasText(apiKey)) {
            throw new SandboxDomainException(
                    "SANDBOX_NOT_CONFIGURED",
                    "Sandbox API key is not configured. Set the " + settings.apiKeyEnv() + " environment value.");
        }
        return apiKey.strip();
    }
}
