package com.righthand.sandbox.config;

import com.righthand.sandbox.infrastructure.tencent.E2bSandboxControlPlane;
import com.righthand.sandbox.infrastructure.tencent.SandboxApiKeyProvider;
import com.righthand.sandbox.infrastructure.tencent.TencentAgsCredentialProvider;
import com.righthand.sandbox.infrastructure.tencent.TencentAgsSdkControlPlane;
import com.righthand.sandbox.infrastructure.tencent.TencentSandboxControlPlane;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SandboxProperties.class)
public class SandboxConfiguration {
    @Bean
    SandboxSettings sandboxSettings(SandboxProperties properties) {
        return SandboxSettings.from(properties);
    }

    @Bean
    TencentSandboxControlPlane tencentSandboxControlPlane(
            SandboxSettings settings,
            SandboxApiKeyProvider apiKeyProvider,
            TencentAgsCredentialProvider credentialProvider,
            ObjectMapper objectMapper) {
        return settings.authMode() == SandboxAuthMode.API_KEY
                ? new E2bSandboxControlPlane(settings, apiKeyProvider, objectMapper)
                : new TencentAgsSdkControlPlane(settings, credentialProvider);
    }
}
