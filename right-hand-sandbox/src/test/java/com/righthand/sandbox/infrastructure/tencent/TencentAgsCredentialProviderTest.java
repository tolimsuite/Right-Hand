package com.righthand.sandbox.infrastructure.tencent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.righthand.sandbox.config.SandboxProperties;
import com.righthand.sandbox.config.SandboxSettings;
import com.righthand.sandbox.domain.SandboxDomainException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class TencentAgsCredentialProviderTest {
    @Test
    void readsSecretIdSecretKeyAndOptionalSessionToken() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("TENCENTCLOUD_SECRET_ID", " secret-id ")
                .withProperty("TENCENTCLOUD_SECRET_KEY", " secret-key ")
                .withProperty("TENCENTCLOUD_SESSION_TOKEN", " session-token ");

        TencentAgsCredentials credentials = provider(environment).requireCredentials();

        assertThat(credentials.secretId()).isEqualTo("secret-id");
        assertThat(credentials.secretKey()).isEqualTo("secret-key");
        assertThat(credentials.sessionToken()).isEqualTo("session-token");
        assertThat(credentials.toString()).doesNotContain("secret-id", "secret-key", "session-token");
    }

    @Test
    void sessionTokenIsOptional() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("TENCENTCLOUD_SECRET_ID", "secret-id")
                .withProperty("TENCENTCLOUD_SECRET_KEY", "secret-key");

        assertThat(provider(environment).requireCredentials().sessionToken()).isNull();
    }

    @Test
    void missingSecretIdFailsWithoutLeakingConfiguredValues() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("TENCENTCLOUD_SECRET_KEY", "do-not-leak-this-key");

        SandboxDomainException failure = expectFailure(() -> provider(environment).requireCredentials());

        assertThat(failure.code()).isEqualTo("SANDBOX_NOT_CONFIGURED");
        assertThat(failure.getMessage()).contains("TENCENTCLOUD_SECRET_ID");
        assertThat(failure.getMessage()).doesNotContain("do-not-leak-this-key");
    }

    @Test
    void missingSecretKeyFailsWithoutLeakingSecretId() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("TENCENTCLOUD_SECRET_ID", "do-not-leak-this-id");

        SandboxDomainException failure = expectFailure(() -> provider(environment).requireCredentials());

        assertThat(failure.code()).isEqualTo("SANDBOX_NOT_CONFIGURED");
        assertThat(failure.getMessage()).contains("TENCENTCLOUD_SECRET_KEY");
        assertThat(failure.getMessage()).doesNotContain("do-not-leak-this-id");
    }

    @Test
    void disabledIntegrationIsNotConfigured() {
        SandboxProperties properties = new SandboxProperties();
        SandboxSettings settings = SandboxSettings.from(properties);
        TencentAgsCredentialProvider provider =
                new TencentAgsCredentialProvider(settings, new MockEnvironment());

        assertThat(expectFailure(provider::requireCredentials).code()).isEqualTo("SANDBOX_NOT_CONFIGURED");
    }

    private static TencentAgsCredentialProvider provider(MockEnvironment environment) {
        SandboxProperties properties = new SandboxProperties();
        properties.setEnabled(true);
        return new TencentAgsCredentialProvider(SandboxSettings.from(properties), environment);
    }

    private static SandboxDomainException expectFailure(ThrowingCallable callable) {
        Throwable thrown = catchThrowable(callable);
        assertThat(thrown).isInstanceOf(SandboxDomainException.class);
        return (SandboxDomainException) thrown;
    }
}
