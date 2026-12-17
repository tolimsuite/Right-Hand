package com.righthand.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.righthand.sandbox.domain.SandboxDomainException;
import com.righthand.sandbox.service.SandboxService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@ActiveProfiles("test")
class SandboxSdkCredentialsIntegrationTest {
    @DynamicPropertySource
    static void sandboxProperties(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.datasource.url",
                () -> "jdbc:h2:mem:right_hand_sandbox_sdk_missing;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        registry.add("right-hand.sandbox.enabled", () -> "true");
        registry.add("right-hand.sandbox.cleanup-enabled", () -> "false");
        registry.add("right-hand.sandbox.tencent.auth-mode", () -> "SDK");
        registry.add("right-hand.sandbox.tencent.secret-id-env", () -> "SANDBOX_SDK_TEST_MISSING_SECRET_ID");
        registry.add("right-hand.sandbox.tencent.secret-key-env", () -> "SANDBOX_SDK_TEST_MISSING_SECRET_KEY");
        registry.add(
                "right-hand.sandbox.tencent.session-token-env",
                () -> "SANDBOX_SDK_TEST_MISSING_SESSION_TOKEN");
        registry.add("right-hand.sandbox.tencent.sdk-endpoint", () -> "http://127.0.0.1:1");
        registry.add("right-hand.sandbox.tencent.api-key-env", () -> "SANDBOX_SDK_TEST_UNUSED_AGS_API_KEY");
    }

    @Autowired
    private SandboxService sandboxService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void sdkModeReportsMissingTencentCloudCredentialsInsteadOfApiKey() {
        long owner = 7_770_001L;
        Throwable thrown = catchThrowable(() -> sandboxService.createSession(owner, null, null, null));

        assertThat(thrown).isInstanceOf(SandboxDomainException.class);
        SandboxDomainException failure = (SandboxDomainException) thrown;
        assertThat(failure.code()).isEqualTo("SANDBOX_NOT_CONFIGURED");
        assertThat(failure.getMessage()).contains("SANDBOX_SDK_TEST_MISSING_SECRET_ID");
        assertThat(failure.getMessage()).doesNotContain("SANDBOX_SDK_TEST_UNUSED_AGS_API_KEY");
        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from rh_sandbox_session where owner_user_id = ?", Long.class, owner))
                .isZero();
    }
}
