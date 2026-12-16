package com.righthand.sandbox.infrastructure.tencent;

import com.righthand.sandbox.config.SandboxSettings;
import com.righthand.sandbox.domain.SandboxDomainException;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class TencentAgsCredentialProvider {
    private final SandboxSettings settings;
    private final Environment environment;

    public TencentAgsCredentialProvider(SandboxSettings settings, Environment environment) {
        this.settings = settings;
        this.environment = environment;
    }

    public TencentAgsCredentials requireCredentials() {
        if (!settings.enabled()) {
            throw new SandboxDomainException("SANDBOX_NOT_CONFIGURED", "Sandbox integration is not enabled.");
        }
        String secretId = requiredValue(settings.secretIdEnv(), "Tencent Cloud SDK SecretId");
        String secretKey = requiredValue(settings.secretKeyEnv(), "Tencent Cloud SDK SecretKey");
        String sessionToken = environment.getProperty(settings.sessionTokenEnv());
        return new TencentAgsCredentials(
                secretId,
                secretKey,
                StringUtils.hasText(sessionToken) ? sessionToken.strip() : null);
    }

    private String requiredValue(String envName, String label) {
        String value = environment.getProperty(envName);
        if (!StringUtils.hasText(value)) {
            throw new SandboxDomainException(
                    "SANDBOX_NOT_CONFIGURED",
                    label + " is not configured. Set the " + envName + " environment value.");
        }
        return value.strip();
    }
}
