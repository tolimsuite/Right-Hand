package com.righthand.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.righthand.sandbox.domain.SandboxDomainException;
import com.righthand.sandbox.domain.SandboxExecutionStatus;
import com.righthand.sandbox.domain.SandboxSessionState;
import com.righthand.sandbox.infrastructure.tencent.TencentSandboxClient;
import com.righthand.sandbox.infrastructure.tencent.TencentSandboxInfo;
import com.righthand.sandbox.service.SandboxCleanupResult;
import com.righthand.sandbox.service.SandboxExecutionView;
import com.righthand.sandbox.service.SandboxService;
import com.righthand.sandbox.service.SandboxSessionView;
import com.righthand.support.error.DomainException;
import com.righthand.support.error.NotFoundException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;

@SpringBootTest
@ActiveProfiles("test")
class SandboxSdkIntegrationTest {
    private static final MockTencentAgsApiServer MOCK = MockTencentAgsApiServer.start();
    private static final String SECRET_ID = "sdk-test-secret-id-value";
    private static final String SECRET_KEY = "sdk-test-secret-key-value";
    private static final String SESSION_TOKEN = "sdk-test-session-token-value";
    private static final String UNSET_API_KEY_ENV = "SDK_TEST_UNUSED_TENCENT_AGS_API_KEY";

    @DynamicPropertySource
    static void sandboxProperties(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.datasource.url",
                () -> "jdbc:h2:mem:right_hand_sandbox_sdk;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        registry.add("right-hand.sandbox.enabled", () -> "true");
        registry.add("right-hand.sandbox.cleanup-enabled", () -> "false");
        registry.add("right-hand.sandbox.tencent.region", () -> "ap-guangzhou");
        registry.add("right-hand.sandbox.tencent.max-timeout-seconds", () -> "3600");
        registry.add("right-hand.sandbox.tencent.default-timeout-seconds", () -> "300");
        registry.add("right-hand.sandbox.tencent.request-timeout-ms", () -> "2000");
        registry.add("right-hand.sandbox.tencent.execution-timeout-ms", () -> "2000");
        registry.add("right-hand.sandbox.tencent.sdk-endpoint", MOCK::baseUrl);
        registry.add("right-hand.sandbox.tencent.envd-url-template", MOCK::envdTemplate);
        registry.add("right-hand.sandbox.tencent.api-key-env", () -> UNSET_API_KEY_ENV);
        registry.add("TENCENTCLOUD_SECRET_ID", () -> SECRET_ID);
        registry.add("TENCENTCLOUD_SECRET_KEY", () -> SECRET_KEY);
        registry.add("TENCENTCLOUD_SESSION_TOKEN", () -> SESSION_TOKEN);
    }

    @AfterAll
    static void stopMockServer() {
        MOCK.close();
    }

    @Autowired
    private SandboxService sandboxService;

    @Autowired
    private TencentSandboxClient sandboxClient;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void createsSessionThroughOfficialSdkAndUsesAcquiredTokenForEnvdExecution() {
        long owner = createOwner("sandbox-sdk-create");
        int mark = MOCK.requests().size();
        SandboxSessionView created = sandboxService.createSession(owner, null, "sdk-template", 120);

        assertThat(created.state()).isEqualTo(SandboxSessionState.ACTIVE);
        assertThat(created.template()).isEqualTo("sdk-template");
        assertThat(created.sandboxId()).startsWith("ags-");
        assertThat(created.expiresAt()).isNotNull();

        List<MockTencentAgsApiServer.RecordedRequest> sdkCalls = sdkActionsSince(mark);
        assertThat(sdkCalls)
                .extracting(request -> request.header("X-TC-Action"))
                .containsExactly("StartSandboxInstance", "AcquireSandboxInstanceToken");
        MockTencentAgsApiServer.RecordedRequest start = sdkCalls.get(0);
        assertThat(start.method()).isEqualTo("POST");
        assertThat(start.path()).isEqualTo("/");
        assertThat(start.header("X-TC-Region")).isEqualTo("ap-guangzhou");
        assertThat(start.header("X-TC-Token")).isEqualTo(SESSION_TOKEN);
        assertThat(start.header("Authorization")).startsWith("TC3-HMAC-SHA256 ");
        JsonNode startBody = start.json();
        assertThat(startBody.get("ToolName").stringValue()).isEqualTo("sdk-template");
        assertThat(startBody.get("Timeout").stringValue()).isEqualTo("120s");
        MockTencentAgsApiServer.RecordedRequest acquire = sdkCalls.get(1);
        assertThat(acquire.json().get("InstanceId").stringValue()).isEqualTo(created.sandboxId());

        int executeMark = MOCK.requests().size();
        SandboxExecutionView executed = sandboxService.executeCode(created.id(), owner, false, "1 + 1", null);
        assertThat(executed.status()).isEqualTo(SandboxExecutionStatus.SUCCEEDED);
        assertThat(executed.stdout()).isEqualTo("sdk-hello\n");
        assertThat(executed.executionCount()).isEqualTo(1);
        List<MockTencentAgsApiServer.RecordedRequest> executeRequests = newRequests(executeMark);
        assertThat(executeRequests).hasSize(1);
        MockTencentAgsApiServer.RecordedRequest execute = executeRequests.getFirst();
        assertThat(execute.path()).isEqualTo("/envd/" + created.sandboxId() + "/49999/execute");
        assertThat(execute.header("X-Access-Token")).isEqualTo(MOCK.envdAccessToken(created.sandboxId()));
        assertThat(execute.header("E2B-Traffic-Access-Token"))
                .isEqualTo(MOCK.trafficAccessToken(created.sandboxId()));
        assertThat(execute.header("X-TC-Action")).isNull();
    }

    @Test
    void describesPausesResumesUpdatesTimeoutAndStopsThroughSdk() {
        long owner = createOwner("sandbox-sdk-lifecycle");
        SandboxSessionView created = sandboxService.createSession(owner, null, "sdk-lifecycle", 120);
        String sandboxId = created.sandboxId();

        int describeMark = MOCK.requests().size();
        TencentSandboxInfo described = sandboxClient.getSandbox(sandboxId);
        assertThat(described.sandboxId()).isEqualTo(sandboxId);
        assertThat(described.templateId()).isEqualTo("sdk-lifecycle");
        assertThat(described.state()).isEqualTo("RUNNING");
        assertThat(described.expiresAt()).isNotNull();
        List<MockTencentAgsApiServer.RecordedRequest> describeCalls = sdkActionsSince(describeMark);
        assertThat(describeCalls)
                .extracting(request -> request.header("X-TC-Action"))
                .containsExactly("DescribeSandboxInstances");
        assertThat(describeCalls.getFirst().json().get("InstanceIds").get(0).stringValue())
                .isEqualTo(sandboxId);

        int pauseMark = MOCK.requests().size();
        SandboxSessionView paused = sandboxService.pauseSession(created.id(), owner, false);
        assertThat(paused.state()).isEqualTo(SandboxSessionState.PAUSED);
        List<MockTencentAgsApiServer.RecordedRequest> pauseCalls = sdkActionsSince(pauseMark);
        assertThat(pauseCalls)
                .extracting(request -> request.header("X-TC-Action"))
                .containsExactly("PauseSandboxInstance");
        assertThat(pauseCalls.getFirst().json().get("InstanceId").stringValue()).isEqualTo(sandboxId);

        String tokenBeforeResume = MOCK.envdAccessToken(sandboxId);
        int resumeMark = MOCK.requests().size();
        SandboxSessionView resumed = sandboxService.resumeSession(created.id(), owner, false);
        assertThat(resumed.state()).isEqualTo(SandboxSessionState.ACTIVE);
        List<MockTencentAgsApiServer.RecordedRequest> resumeCalls = sdkActionsSince(resumeMark);
        assertThat(resumeCalls)
                .extracting(request -> request.header("X-TC-Action"))
                .containsExactly("ResumeSandboxInstance", "AcquireSandboxInstanceToken");
        assertThat(resumeCalls.get(0).json().get("Timeout").stringValue()).isEqualTo("300s");
        assertThat(resumeCalls.get(1).json().get("InstanceId").stringValue()).isEqualTo(sandboxId);
        assertThat(MOCK.envdAccessToken(sandboxId)).isNotEqualTo(tokenBeforeResume);
        int postResumeExecuteMark = MOCK.requests().size();
        sandboxService.executeCode(resumed.id(), owner, false, "1 + 1", null);
        assertThat(newRequests(postResumeExecuteMark).getFirst().header("X-Access-Token"))
                .isEqualTo(MOCK.envdAccessToken(sandboxId));

        int timeoutMark = MOCK.requests().size();
        SandboxSessionView updated = sandboxService.updateTimeout(created.id(), owner, false, 90);
        assertThat(updated.state()).isEqualTo(SandboxSessionState.ACTIVE);
        List<MockTencentAgsApiServer.RecordedRequest> timeoutCalls = sdkActionsSince(timeoutMark);
        assertThat(timeoutCalls)
                .extracting(request -> request.header("X-TC-Action"))
                .containsExactly("UpdateSandboxInstance");
        assertThat(timeoutCalls.getFirst().json().get("Timeout").stringValue()).isEqualTo("90s");
        assertThat(timeoutCalls.getFirst().json().get("InstanceId").stringValue()).isEqualTo(sandboxId);

        int stopMark = MOCK.requests().size();
        SandboxSessionView stopped = sandboxService.terminateSession(created.id(), owner, false);
        assertThat(stopped.state()).isEqualTo(SandboxSessionState.STOPPED);
        List<MockTencentAgsApiServer.RecordedRequest> stopCalls = sdkActionsSince(stopMark);
        assertThat(stopCalls)
                .extracting(request -> request.header("X-TC-Action"))
                .containsExactly("StopSandboxInstance");
        assertThat(stopCalls.getFirst().json().get("InstanceId").stringValue()).isEqualTo(sandboxId);
        assertThat(sandboxClient.killSandbox("missing-instance")).isFalse();
    }

    @Test
    void sdkErrorsMapToStableDomainCodesWithoutLeakingCredentials() {
        long owner = createOwner("sandbox-sdk-errors");
        DomainException rejected = expectDomainFailure(
                () -> sandboxService.createSession(owner, null, "sdk-rejected-template", 120));
        assertThat(rejected).isInstanceOf(SandboxDomainException.class);
        assertThat(rejected.code()).isEqualTo("SANDBOX_UPSTREAM_REJECTED");
        assertThat(rejected.getMessage())
                .contains("InvalidParameterValue.ToolName");
        assertThat(rejected.getCause()).isNotNull();
        assertThat(rejected.getCause().getClass().getName())
                .isEqualTo("com.tencentcloudapi.common.exception.TencentCloudSDKException");

        DomainException missing = expectDomainFailure(
                () -> sandboxService.createSession(owner, null, "sdk-missing-template", 120));
        assertThat(missing).isInstanceOf(NotFoundException.class);
        assertThat(missing.code()).isEqualTo("SANDBOX_REMOTE_NOT_FOUND");

        DomainException authFailure = expectDomainFailure(
                () -> sandboxService.createSession(owner, null, "sdk-auth-template", 120));
        assertThat(authFailure.code()).isEqualTo("SANDBOX_UPSTREAM_AUTH_FAILED");

        DomainException unavailable = expectDomainFailure(
                () -> sandboxService.createSession(owner, null, "sdk-unavailable-template", 120));
        assertThat(unavailable.code()).isEqualTo("SANDBOX_UPSTREAM_UNAVAILABLE");

        DomainException describeMissing = expectDomainFailure(() -> sandboxClient.getSandbox("missing-instance"));
        assertThat(describeMissing).isInstanceOf(NotFoundException.class);
        assertThat(describeMissing.code()).isEqualTo("SANDBOX_REMOTE_NOT_FOUND");

        assertThat(rejected.getMessage())
                .doesNotContain(SECRET_ID, SECRET_KEY, SESSION_TOKEN);
        assertThat(unavailable.getMessage())
                .doesNotContain(SECRET_ID, SECRET_KEY, SESSION_TOKEN);
    }

    @Test
    void pollsDescribeWhileStartReturnsStarting() {
        long owner = createOwner("sandbox-sdk-starting");
        int mark = MOCK.requests().size();

        SandboxSessionView created = sandboxService.createSession(owner, null, "sdk-starting-template", 120);

        assertThat(created.state()).isEqualTo(SandboxSessionState.ACTIVE);
        assertThat(sdkActionsSince(mark))
                .extracting(request -> request.header("X-TC-Action"))
                .containsExactly(
                        "StartSandboxInstance",
                        "DescribeSandboxInstances",
                        "AcquireSandboxInstanceToken");
    }

    @Test
    void cleanupStopsExpiredSessionsThroughSdk() {
        long owner = createOwner("sandbox-sdk-cleanup");
        SandboxSessionView created = sandboxService.createSession(owner, null, "sdk-cleanup", 120);
        String sandboxId = created.sandboxId();
        jdbcTemplate.update(
                "update rh_sandbox_session set expires_at = ? where id = ?",
                Timestamp.from(Instant.now().minusSeconds(60)),
                created.id());
        int mark = MOCK.requests().size();

        SandboxCleanupResult result = sandboxService.cleanupExpiredSessions();

        assertThat(result.cleanedSessions()).isGreaterThanOrEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                        "select state from rh_sandbox_session where id = ?", String.class, created.id()))
                .isEqualTo("STOPPED");
        List<MockTencentAgsApiServer.RecordedRequest> stopCalls = sdkActionsSince(mark);
        assertThat(stopCalls)
                .extracting(request -> request.header("X-TC-Action"))
                .contains("StopSandboxInstance");
        assertThat(stopCalls)
                .anySatisfy(request -> assertThat(request.json().get("InstanceId").stringValue())
                        .isEqualTo(sandboxId));
    }

    private long createOwner(String subject) {
        jdbcTemplate.update(
                "insert into rh_identity_user (issuer, subject, status) values (?, ?, 'ACTIVE')",
                "https://brainid.test",
                subject);
        return jdbcTemplate.queryForObject(
                "select id from rh_identity_user where issuer = ? and subject = ?",
                Long.class,
                "https://brainid.test",
                subject);
    }

    private List<MockTencentAgsApiServer.RecordedRequest> newRequests(int mark) {
        List<MockTencentAgsApiServer.RecordedRequest> all = MOCK.requests();
        return List.copyOf(all.subList(mark, all.size()));
    }

    private List<MockTencentAgsApiServer.RecordedRequest> sdkActionsSince(int mark) {
        return newRequests(mark).stream()
                .filter(request -> request.header("X-TC-Action") != null)
                .toList();
    }

    private static DomainException expectDomainFailure(ThrowingCallable callable) {
        Throwable thrown = catchThrowable(callable);
        assertThat(thrown).isInstanceOf(DomainException.class);
        return (DomainException) thrown;
    }
}
