package com.righthand.sandbox.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.righthand.sandbox.infrastructure.tencent.E2bSandboxControlPlane;
import com.righthand.sandbox.infrastructure.tencent.SandboxApiKeyProvider;
import com.righthand.sandbox.infrastructure.tencent.TencentAgsCredentialProvider;
import com.righthand.sandbox.infrastructure.tencent.TencentAgsSdkControlPlane;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import tools.jackson.databind.ObjectMapper;

class SandboxSettingsTest {
    @Test
    void defaultsToSdkModeWithStandardCredentialEnvironmentNames() {
        SandboxSettings settings = SandboxSettings.from(new SandboxProperties());

        assertThat(settings.authMode()).isEqualTo(SandboxAuthMode.SDK);
        assertThat(settings.region()).isEqualTo("ap-guangzhou");
        assertThat(settings.secretIdEnv()).isEqualTo("TENCENTCLOUD_SECRET_ID");
        assertThat(settings.secretKeyEnv()).isEqualTo("TENCENTCLOUD_SECRET_KEY");
        assertThat(settings.sessionTokenEnv()).isEqualTo("TENCENTCLOUD_SESSION_TOKEN");
        assertThat(settings.sdkEndpoint()).isNull();
    }

    @Test
    void acceptsApiKeyModeCaseInsensitively() {
        SandboxProperties properties = new SandboxProperties();
        properties.getTencent().setAuthMode("api_key");

        assertThat(SandboxSettings.from(properties).authMode()).isEqualTo(SandboxAuthMode.API_KEY);
    }

    @Test
    void rejectsUnknownAuthMode() {
        SandboxProperties properties = new SandboxProperties();
        properties.getTencent().setAuthMode("oauth");

        assertThatThrownBy(() -> SandboxSettings.from(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("auth-mode");
    }

    @Test
    void normalizesSdkEndpointAndRejectsPaths() {
        SandboxProperties properties = new SandboxProperties();
        properties.getTencent().setSdkEndpoint("http://127.0.0.1:8080/");
        assertThat(SandboxSettings.from(properties).sdkEndpoint()).isEqualTo("http://127.0.0.1:8080");

        properties.getTencent().setSdkEndpoint("http://127.0.0.1:8080/prefix");
        assertThatThrownBy(() -> SandboxSettings.from(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("sdk-endpoint");
    }

    @Test
    void authModeSelectsMatchingControlPlane() {
        SandboxConfiguration configuration = new SandboxConfiguration();
        SandboxSettings apiKeySettings = settingsWithMode("API_KEY");
        assertThat(configuration.tencentSandboxControlPlane(
                        apiKeySettings,
                        new SandboxApiKeyProvider(apiKeySettings, new MockEnvironment()),
                        new TencentAgsCredentialProvider(apiKeySettings, new MockEnvironment()),
                        new ObjectMapper()))
                .isInstanceOf(E2bSandboxControlPlane.class);
        SandboxSettings sdkSettings = settingsWithMode("SDK");
        assertThat(configuration.tencentSandboxControlPlane(
                        sdkSettings,
                        new SandboxApiKeyProvider(sdkSettings, new MockEnvironment()),
                        new TencentAgsCredentialProvider(sdkSettings, new MockEnvironment()),
                        new ObjectMapper()))
                .isInstanceOf(TencentAgsSdkControlPlane.class);
    }

    private static SandboxSettings settingsWithMode(String authMode) {
        SandboxProperties properties = new SandboxProperties();
        properties.setEnabled(true);
        properties.getTencent().setAuthMode(authMode);
        return SandboxSettings.from(properties);
    }
}
