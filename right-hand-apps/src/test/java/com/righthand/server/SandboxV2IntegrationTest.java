package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static com.righthand.server.TestAuth.mgtAuth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.sandbox.infrastructure.tencent.TencentSandboxClient;
import com.righthand.sandbox.infrastructure.tencent.TencentSandboxInfo;
import com.righthand.sandbox.service.SandboxCleanupResult;
import com.righthand.sandbox.service.SandboxService;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SandboxV2IntegrationTest {
    private static final MockTencentAgsServer MOCK = MockTencentAgsServer.start();
    private static final String[] OWNER_PERMISSIONS = {"sandbox:read", "sandbox:write", "sandbox:execute"};
    private static final String[] ALL_PERMISSIONS = {
        "sandbox:read", "sandbox:write", "sandbox:execute", "sandbox:manage"
    };

    @DynamicPropertySource
    static void sandboxProperties(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.datasource.url",
                () -> "jdbc:h2:mem:right_hand_sandbox;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        registry.add("right-hand.sandbox.enabled", () -> "true");
        registry.add("right-hand.sandbox.cleanup-enabled", () -> "false");
        registry.add("right-hand.sandbox.max-code-length", () -> "2000");
        registry.add("right-hand.sandbox.max-command-length", () -> "2000");
        registry.add("right-hand.sandbox.max-output-chars", () -> "1000");
        registry.add("right-hand.sandbox.max-file-bytes", () -> "64");
        registry.add("right-hand.sandbox.tencent.max-timeout-seconds", () -> "3600");
        registry.add("right-hand.sandbox.tencent.default-timeout-seconds", () -> "300");
        registry.add("right-hand.sandbox.tencent.request-timeout-ms", () -> "2000");
        registry.add("right-hand.sandbox.tencent.execution-timeout-ms", () -> "1500");
        registry.add("right-hand.sandbox.tencent.command-timeout-seconds", () -> "1");
        registry.add("right-hand.sandbox.tencent.api-base-url", MOCK::baseUrl);
        registry.add("right-hand.sandbox.tencent.envd-url-template", MOCK::envdTemplate);
        registry.add("right-hand.sandbox.tencent.api-key-env", () -> MockTencentAgsServer.API_KEY_ENV);
        registry.add("right-hand.sandbox.tencent.auth-mode", () -> "API_KEY");
        registry.add(MockTencentAgsServer.API_KEY_ENV, () -> MockTencentAgsServer.API_KEY);
    }

    @AfterAll
    static void stopMockServer() {
        MOCK.close();
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SandboxService sandboxService;

    @Autowired
    private TencentSandboxClient sandboxClient;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void sandboxPermissionsAreSeededForUserAndMgtRoles() throws Exception {
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from rh_identity_permission where id in (121, 122, 123, 124)", Long.class))
                .isEqualTo(4L);
        assertThat(jdbcTemplate.queryForObject(
                "select code from rh_identity_permission where id = 121", String.class))
                .isEqualTo("sandbox:read");
        assertThat(permissionIdsForRole(1L)).contains(121L, 122L, 123L).doesNotContain(124L);
        assertThat(permissionIdsForRole(2L)).contains(121L, 122L, 123L, 124L);

        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me")
                        .with(auth("sandbox-permission-user-" + UUID.randomUUID())))
                .andExpect(status().isOk())
                .andReturn();
        List<String> permissions = JsonPath.read(me.getResponse().getContentAsString(), "$.permissions");
        assertThat(permissions).contains("sandbox:read", "sandbox:write", "sandbox:execute");
    }

    @Test
    void sessionLifecyclePersistsStateAndCallsTencentProvider() throws Exception {
        TestActor owner = createActor("sandbox-lifecycle", OWNER_PERMISSIONS);
        int mark = MOCK.requests().size();
        MvcResult created = mockMvc.perform(post(API_PATH + "/sandbox/sessions")
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"timeoutSeconds\":120}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.state").value("ACTIVE"))
                .andExpect(jsonPath("$.provider").value("TENCENT_AGS"))
                .andExpect(jsonPath("$.template").value("code-interpreter-v1"))
                .andExpect(jsonPath("$.ownerUserId").value(owner.userId()))
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        assertNoSecret(createdBody);
        long sessionId = readLong(createdBody, "$.id");
        String sandboxId = JsonPath.read(createdBody, "$.sandboxId");
        assertThat(created.getResponse().getHeader("Location"))
                .endsWith(API_PATH + "/sandbox/sessions/" + sessionId);
        assertThat(sandboxId).startsWith("sbx-");

        List<MockTencentAgsServer.RecordedRequest> createRequests = newRequests(mark);
        assertThat(createRequests).hasSize(1);
        MockTencentAgsServer.RecordedRequest createRequest = createRequests.getFirst();
        assertThat(createRequest.method()).isEqualTo("POST");
        assertThat(createRequest.path()).isEqualTo("/v2/sandboxes");
        assertThat(createRequest.header("X-API-KEY")).isEqualTo(MockTencentAgsServer.API_KEY);
        assertThat(createRequest.header("Content-Type")).isEqualTo("application/json");
        JsonNode createJson = createRequest.json();
        assertThat(createJson.get("templateID").stringValue()).isEqualTo("code-interpreter-v1");
        assertThat(createJson.get("timeout").intValue()).isEqualTo(120);

        Map<String, Object> stored = jdbcTemplate.queryForMap(
                "select * from rh_sandbox_session where id = ?", sessionId);
        assertThat(stored.get("state")).isEqualTo("ACTIVE");
        assertThat(stored.get("sandbox_id")).isEqualTo(sandboxId);
        assertThat(stored.get("owner_user_id")).isEqualTo(owner.userId());
        String initialEnvdToken = (String) stored.get("envd_access_token");
        assertThat(initialEnvdToken).startsWith("envd-secret-");
        assertThat((String) stored.get("traffic_access_token")).startsWith("traffic-secret-");
        assertThat((String) stored.get("domain")).isEqualTo("ap-guangzhou.tencentags.com");
        Timestamp createdAt = jdbcTemplate.queryForObject(
                "select created_at from rh_sandbox_session where id = ?", Timestamp.class, sessionId);
        Timestamp expiresAt = jdbcTemplate.queryForObject(
                "select expires_at from rh_sandbox_session where id = ?", Timestamp.class, sessionId);
        assertThat(Duration.between(createdAt.toInstant(), expiresAt.toInstant()).getSeconds())
                .isBetween(118L, 122L);

        TencentSandboxInfo fetched = sandboxClient.getSandbox(sandboxId);
        assertThat(fetched.sandboxId()).isEqualTo(sandboxId);
        assertThat(fetched.state()).isEqualTo("running");
        assertThat(fetched.templateId()).isEqualTo("code-interpreter-v1");

        mockMvc.perform(post(API_PATH + "/sandbox/sessions/{id}/pause", sessionId).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("PAUSED"));
        assertThat(jdbcTemplate.queryForObject(
                "select state from rh_sandbox_session where id = ?", String.class, sessionId))
                .isEqualTo("PAUSED");
        assertThat(newRequests(mark)).anySatisfy(request -> {
            assertThat(request.method()).isEqualTo("POST");
            assertThat(request.path()).isEqualTo("/sandboxes/" + sandboxId + "/pause");
            assertThat(request.header("X-API-KEY")).isEqualTo(MockTencentAgsServer.API_KEY);
        });

        int resumeMark = MOCK.requests().size();
        MvcResult resumed = mockMvc.perform(post(API_PATH + "/sandbox/sessions/{id}/resume", sessionId)
                        .with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ACTIVE"))
                .andReturn();
        assertNoSecret(resumed.getResponse().getContentAsString());
        List<MockTencentAgsServer.RecordedRequest> resumeRequests = newRequests(resumeMark);
        assertThat(resumeRequests).hasSize(1);
        assertThat(resumeRequests.getFirst().path())
                .isEqualTo("/v2/sandboxes/" + sandboxId + "/connect");
        assertThat(resumeRequests.getFirst().json().get("timeout").intValue()).isEqualTo(300);
        String rotatedEnvdToken = jdbcTemplate.queryForObject(
                "select envd_access_token from rh_sandbox_session where id = ?", String.class, sessionId);
        String rotatedTrafficToken = jdbcTemplate.queryForObject(
                "select traffic_access_token from rh_sandbox_session where id = ?", String.class, sessionId);
        assertThat(rotatedEnvdToken).isNotEqualTo(initialEnvdToken).startsWith("envd-rotated-");

        int postResumeExecuteMark = MOCK.requests().size();
        mockMvc.perform(post(API_PATH + "/sandbox/sessions/{id}/execute", sessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"1+1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));
        List<MockTencentAgsServer.RecordedRequest> postResumeExecute = newRequests(postResumeExecuteMark);
        assertThat(postResumeExecute).hasSize(1);
        assertThat(postResumeExecute.getFirst().header("X-Access-Token")).isEqualTo(rotatedEnvdToken);
        assertThat(postResumeExecute.getFirst().header("E2B-Traffic-Access-Token"))
                .isEqualTo(rotatedTrafficToken);

        int timeoutMark = MOCK.requests().size();
        MvcResult timeoutResult = mockMvc.perform(post(API_PATH + "/sandbox/sessions/{id}/timeout", sessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"timeoutSeconds\":90}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ACTIVE"))
                .andReturn();
        assertThat(readLong(timeoutResult.getResponse().getContentAsString(), "$.id")).isEqualTo(sessionId);
        List<MockTencentAgsServer.RecordedRequest> timeoutRequests = newRequests(timeoutMark);
        assertThat(timeoutRequests).hasSize(1);
        assertThat(timeoutRequests.getFirst().path()).isEqualTo("/sandboxes/" + sandboxId + "/timeout");
        assertThat(timeoutRequests.getFirst().json().get("timeout").intValue()).isEqualTo(90);

        MvcResult detail = mockMvc.perform(get(API_PATH + "/sandbox/sessions/{id}", sessionId)
                        .with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ACTIVE"))
                .andReturn();
        assertNoSecret(detail.getResponse().getContentAsString());

        int deleteMark = MOCK.requests().size();
        mockMvc.perform(delete(API_PATH + "/sandbox/sessions/{id}", sessionId).with(owner.caller()))
                .andExpect(status().isNoContent());
        assertThat(jdbcTemplate.queryForObject(
                "select state from rh_sandbox_session where id = ?", String.class, sessionId))
                .isEqualTo("STOPPED");
        assertThat(newRequests(deleteMark)).anySatisfy(request -> {
            assertThat(request.method()).isEqualTo("DELETE");
            assertThat(request.path()).isEqualTo("/sandboxes/" + sandboxId);
        });
        mockMvc.perform(get(API_PATH + "/sandbox/sessions/{id}", sessionId).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("STOPPED"));
        mockMvc.perform(post(API_PATH + "/sandbox/sessions/{id}/pause", sessionId).with(owner.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SANDBOX_SESSION_STATE_CONFLICT"));
    }

    @Test
    void listSessionsFiltersByOwnerStatusAndRuntimeRun() throws Exception {
        TestActor owner = createActor("sandbox-list", OWNER_PERMISSIONS);
        TestActor other = createActor("sandbox-list-other", OWNER_PERMISSIONS);
        long runtimeRunId = ThreadLocalRandom.current().nextLong(1L, 1_000_000_000L);
        long firstId = createSession(owner, null, null, runtimeRunId);
        long secondId = createSession(owner, null, 60, null);
        long otherId = createSession(other, null, null, null);
        mockMvc.perform(post(API_PATH + "/sandbox/sessions/{id}/pause", firstId).with(owner.caller()))
                .andExpect(status().isOk());

        MvcResult filtered = mockMvc.perform(get(API_PATH + "/sandbox/sessions")
                        .with(owner.caller())
                        .param("status", "paused")
                        .param("page", "0")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) firstId))
                .andReturn();
        assertNoSecret(filtered.getResponse().getContentAsString());
        mockMvc.perform(get(API_PATH + "/sandbox/sessions")
                        .with(owner.caller())
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));

        List<Number> ownerSessionIds = JsonPath.read(
                mockMvc.perform(get(API_PATH + "/sandbox/sessions").with(owner.caller()).param("size", "100"))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.items[*].id");
        assertThat(ownerSessionIds.stream().map(Number::longValue).toList())
                .contains(firstId, secondId)
                .doesNotContain(otherId);

        List<Number> otherSessionIds = JsonPath.read(
                mockMvc.perform(get(API_PATH + "/sandbox/sessions").with(other.caller()).param("size", "100"))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.items[*].id");
        assertThat(otherSessionIds.stream().map(Number::longValue).toList()).contains(otherId).doesNotContain(firstId);

        assertThat(sandboxService.findByRuntimeRunId(runtimeRunId))
                .extracting(view -> view.id())
                .contains(firstId);

        TestActor mgt = mgtActor();
        mockMvc.perform(get(API_PATH + "/sandbox/sessions/{id}", firstId).with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) firstId));
        mockMvc.perform(get(API_PATH + "/mgt/sandbox/sessions")
                        .with(mgt.caller())
                        .param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").isNumber());
        List<Number> mgtSessionIds = JsonPath.read(
                mockMvc.perform(get(API_PATH + "/mgt/sandbox/sessions")
                                .with(mgt.caller())
                                .param("size", "100"))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.items[*].id");
        assertThat(mgtSessionIds.stream().map(Number::longValue).toList()).contains(firstId, otherId);
        mockMvc.perform(get(API_PATH + "/mgt/sandbox/sessions").with(owner.caller()))
                .andExpect(status().isForbidden());
    }

    @Test
    void executeCodeParsesNdjsonAndStoresExecutionHistory() throws Exception {
        TestActor owner = createActor("sandbox-execute", OWNER_PERMISSIONS);
        long sessionId = createSession(owner, null, null, null);
        String sandboxId = jdbcTemplate.queryForObject(
                "select sandbox_id from rh_sandbox_session where id = ?", String.class, sessionId);
        String token = jdbcTemplate.queryForObject(
                "select envd_access_token from rh_sandbox_session where id = ?", String.class, sessionId);
        int mark = MOCK.requests().size();
        MvcResult executed = mockMvc.perform(post(API_PATH + "/sandbox/sessions/{id}/execute", sessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"print('hello')\",\"language\":\"python\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("CODE"))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.language").value("python"))
                .andExpect(jsonPath("$.stdout").value("hello\nworld\n"))
                .andExpect(jsonPath("$.stderr").value("warn\n"))
                .andExpect(jsonPath("$.results[0].type").value("result"))
                .andExpect(jsonPath("$.results[0].text").value("42"))
                .andExpect(jsonPath("$.results[0].is_main_result").value(true))
                .andExpect(jsonPath("$.results[0].data['text/plain']").value("42"))
                .andExpect(jsonPath("$.executionCount").value(3))
                .andReturn();
        String executedBody = executed.getResponse().getContentAsString();
        assertThat((Object) JsonPath.read(executedBody, "$.exitCode")).isNull();
        assertThat((Object) JsonPath.read(executedBody, "$.error")).isNull();
        assertThat(readLong(executedBody, "$.sessionId")).isEqualTo(sessionId);
        long executionId = readLong(executedBody, "$.id");

        List<MockTencentAgsServer.RecordedRequest> executeRequests = newRequests(mark);
        assertThat(executeRequests).hasSize(1);
        MockTencentAgsServer.RecordedRequest executeRequest = executeRequests.getFirst();
        assertThat(executeRequest.method()).isEqualTo("POST");
        assertThat(executeRequest.path())
                .isEqualTo("/envd/" + sandboxId + "/49999/execute");
        assertThat(executeRequest.header("E2b-Sandbox-Id")).isEqualTo(sandboxId);
        assertThat(executeRequest.header("E2b-Sandbox-Port")).isEqualTo("49999");
        assertThat(executeRequest.header("X-Access-Token")).isEqualTo(token);
        assertThat(executeRequest.header("E2B-Traffic-Access-Token")).startsWith("traffic-secret-");
        assertThat(executeRequest.header("Content-Type")).isEqualTo("application/json");
        assertThat(executeRequest.json().get("code").stringValue()).isEqualTo("print('hello')");
        assertThat(executeRequest.json().get("language").stringValue()).isEqualTo("python");

        Map<String, Object> stored = jdbcTemplate.queryForMap(
                "select * from rh_sandbox_execution where id = ?", executionId);
        assertThat(stored.get("status")).isEqualTo("SUCCEEDED");
        assertThat(stored.get("mode")).isEqualTo("CODE");
        assertThat(stored.get("input_text")).isEqualTo("print('hello')");
        assertThat(stored.get("stdout")).isEqualTo("hello\nworld\n");
        assertThat((String) stored.get("result_json")).contains("is_main_result");
        assertThat(stored.get("error_json")).isNull();

        MvcResult history = mockMvc.perform(get(API_PATH + "/sandbox/sessions/{id}/executions", sessionId)
                        .with(owner.caller())
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) executionId))
                .andExpect(jsonPath("$.items[0].status").value("SUCCEEDED"))
                .andReturn();
        assertThat(history.getResponse().getContentAsString()).doesNotContain(token);
    }

    @Test
    void executeCodeRecordsInterpreterErrorsAndTruncatesOutput() throws Exception {
        TestActor owner = createActor("sandbox-execute-error", OWNER_PERMISSIONS);
        long sessionId = createSession(owner, null, null, null);
        MvcResult errored = mockMvc.perform(post(API_PATH + "/sandbox/sessions/{id}/execute", sessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"TRIGGER_INTERPRETER_ERROR\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.error.name").value("ZeroDivisionError"))
                .andExpect(jsonPath("$.error.value").value("division by zero"))
                .andExpect(jsonPath("$.error.traceback").exists())
                .andExpect(jsonPath("$.stdout").value("before\n"))
                .andExpect(jsonPath("$.executionCount").value(4))
                .andReturn();
        long executionId = readLong(errored.getResponse().getContentAsString(), "$.id");
        String errorJson = jdbcTemplate.queryForObject(
                "select error_json from rh_sandbox_execution where id = ?", String.class, executionId);
        assertThat(errorJson).contains("ZeroDivisionError");

        MvcResult truncated = mockMvc.perform(post(API_PATH + "/sandbox/sessions/{id}/execute", sessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"TRIGGER_OUTPUT_TRUNCATION\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.stdoutTruncated").value(true))
                .andExpect(jsonPath("$.stderrTruncated").value(true))
                .andReturn();
        String truncatedBody = truncated.getResponse().getContentAsString();
        String stdout = JsonPath.read(truncatedBody, "$.stdout");
        String stderr = JsonPath.read(truncatedBody, "$.stderr");
        assertThat(stdout).hasSize(1000).isEqualTo("x".repeat(1000));
        assertThat(stderr).hasSize(1000).isEqualTo("z".repeat(1000));

        mockMvc.perform(get(API_PATH + "/sandbox/sessions/{id}/executions", sessionId)
                        .with(owner.caller())
                        .param("page", "0")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].stdoutTruncated").value(true));
    }

    @Test
    void executeCommandUsesSafePythonWrapperAndReportsExitCode() throws Exception {
        TestActor owner = createActor("sandbox-command", OWNER_PERMISSIONS);
        long sessionId = createSession(owner, null, null, null);
        String command = "echo hello-command && printf 'a\"b'";
        int mark = MOCK.requests().size();
        MvcResult result = mockMvc.perform(post(API_PATH + "/sandbox/sessions/{id}/commands", sessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("command", command))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("COMMAND"))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.exitCode").value(0))
                .andExpect(jsonPath("$.timedOut").value(false))
                .andExpect(jsonPath("$.stdout").value("hello-command\n"))
                .andExpect(jsonPath("$.stderr").value(""))
                .andReturn();
        assertThat((Object) JsonPath.read(result.getResponse().getContentAsString(), "$.language")).isNull();

        List<MockTencentAgsServer.RecordedRequest> requests = newRequests(mark);
        assertThat(requests).hasSize(1);
        JsonNode requestBody = requests.getFirst().json();
        String script = requestBody.get("code").stringValue();
        assertThat(requestBody.get("language").stringValue()).isEqualTo("python");
        assertThat(script).contains("subprocess.run");
        assertThat(script).contains("\"/bin/bash\"");
        assertThat(script).contains(
                "json.loads(" + objectMapper.writeValueAsString(objectMapper.writeValueAsString(command)) + ")");
        assertThat(script).contains("timeout=_timeout");
        assertThat(script).contains("ensure_ascii=False");

        MvcResult nonzero = mockMvc.perform(post(API_PATH + "/sandbox/sessions/{id}/commands", sessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"command\":\"fail-exit-3\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.exitCode").value(3))
                .andExpect(jsonPath("$.stdout").value("partial\n"))
                .andExpect(jsonPath("$.stderr").value("command failed\n"))
                .andExpect(jsonPath("$.error.name").value("NonZeroExit"))
                .andReturn();
        assertThat(nonzero.getResponse().getContentAsString()).contains("Command exited with code 3");

        mockMvc.perform(post(API_PATH + "/sandbox/sessions/{id}/commands", sessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"command\":\"timeout-command\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.timedOut").value(true))
                .andExpect(jsonPath("$.error.name").value("CommandTimeout"))
                .andExpect(jsonPath("$.stderr").value("timed out\n"));

        MvcResult big = mockMvc.perform(post(API_PATH + "/sandbox/sessions/{id}/commands", sessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"command\":\"big-output-command\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stdoutTruncated").value(true))
                .andReturn();
        assertThat((String) JsonPath.read(big.getResponse().getContentAsString(), "$.stdout")).hasSize(1000);

        mockMvc.perform(get(API_PATH + "/sandbox/sessions/{id}/executions", sessionId).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4));
    }

    @Test
    void fileReadWriteUseEnvdFilesApiAndEnforceSizeLimit() throws Exception {
        TestActor owner = createActor("sandbox-files", OWNER_PERMISSIONS);
        long sessionId = createSession(owner, null, null, null);
        String sandboxId = jdbcTemplate.queryForObject(
                "select sandbox_id from rh_sandbox_session where id = ?", String.class, sessionId);
        String token = jdbcTemplate.queryForObject(
                "select envd_access_token from rh_sandbox_session where id = ?", String.class, sessionId);
        String content = "héllo wörld\n";
        int mark = MOCK.requests().size();
        MvcResult written = mockMvc.perform(post(API_PATH + "/sandbox/sessions/{id}/files", sessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("path", "/tmp/note.txt", "content", content))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.path").value("/tmp/note.txt"))
                .andExpect(jsonPath("$.bytesWritten").value(content.getBytes(StandardCharsets.UTF_8).length))
                .andReturn();
        assertThat(written.getResponse().getContentAsString()).doesNotContain(token);

        List<MockTencentAgsServer.RecordedRequest> fileWrites = newRequests(mark);
        assertThat(fileWrites).hasSize(1);
        MockTencentAgsServer.RecordedRequest writeRequest = fileWrites.getFirst();
        assertThat(writeRequest.method()).isEqualTo("POST");
        assertThat(writeRequest.path()).isEqualTo("/envd/" + sandboxId + "/49983/files");
        assertThat(queryParameter(writeRequest.rawQuery(), "path")).isEqualTo("/tmp/note.txt");
        assertThat(writeRequest.header("E2b-Sandbox-Id")).isEqualTo(sandboxId);
        assertThat(writeRequest.header("E2b-Sandbox-Port")).isEqualTo("49983");
        assertThat(writeRequest.header("X-Access-Token")).isEqualTo(token);
        assertThat(writeRequest.header("Content-Type")).isEqualTo("application/octet-stream");
        assertThat(new String(writeRequest.body(), StandardCharsets.UTF_8)).isEqualTo(content);

        int readMark = MOCK.requests().size();
        mockMvc.perform(get(API_PATH + "/sandbox/sessions/{id}/files", sessionId)
                        .with(owner.caller())
                        .param("path", "/tmp/note.txt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.path").value("/tmp/note.txt"))
                .andExpect(jsonPath("$.content").value(content));
        List<MockTencentAgsServer.RecordedRequest> fileReads = newRequests(readMark);
        assertThat(fileReads).hasSize(1);
        assertThat(fileReads.getFirst().method()).isEqualTo("GET");
        assertThat(fileReads.getFirst().path()).isEqualTo("/envd/" + sandboxId + "/49983/files");
        assertThat(queryParameter(fileReads.getFirst().rawQuery(), "path")).isEqualTo("/tmp/note.txt");
        assertThat(fileReads.getFirst().header("E2b-Sandbox-Port")).isEqualTo("49983");
        assertThat(fileReads.getFirst().header("X-Access-Token")).isEqualTo(token);

        int rejectedMark = MOCK.requests().size();
        mockMvc.perform(post(API_PATH + "/sandbox/sessions/{id}/files", sessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("path", "/tmp/big.txt", "content", "x".repeat(65)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SANDBOX_FILE_TOO_LARGE"));
        assertThat(newRequests(rejectedMark)).isEmpty();
        mockMvc.perform(post(API_PATH + "/sandbox/sessions/{id}/files", sessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"path\":\"\",\"content\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void accessControlAndValidationAreEnforced() throws Exception {
        TestActor owner = createActor("sandbox-access-owner", OWNER_PERMISSIONS);
        TestActor other = createActor("sandbox-access-other", OWNER_PERMISSIONS);
        TestActor reader = createActor("sandbox-access-reader", "sandbox:read");
        long sessionId = createSession(owner, null, null, null);

        mockMvc.perform(get(API_PATH + "/sandbox/sessions")).andExpect(status().isUnauthorized());
        mockMvc.perform(get(API_PATH + "/sandbox/sessions").with(auth("sandbox-no-permission-" + UUID.randomUUID())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(API_PATH + "/sandbox/sessions").with(reader.caller())).andExpect(status().isOk());
        mockMvc.perform(post(API_PATH + "/sandbox/sessions")
                        .with(reader.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get(API_PATH + "/sandbox/sessions/{id}", sessionId).with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SANDBOX_SESSION_ACCESS_DENIED"));
        mockMvc.perform(post(API_PATH + "/sandbox/sessions/{id}/execute", sessionId)
                        .with(other.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"1+1\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SANDBOX_SESSION_ACCESS_DENIED"));
        mockMvc.perform(get(API_PATH + "/sandbox/sessions/{id}", 99_999_999L).with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SANDBOX_SESSION_NOT_FOUND"));

        mockMvc.perform(post(API_PATH + "/sandbox/sessions")
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"timeoutSeconds\":3601}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SANDBOX_TIMEOUT"));
        mockMvc.perform(post(API_PATH + "/sandbox/sessions")
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"timeoutSeconds\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("timeoutSeconds"));
        mockMvc.perform(post(API_PATH + "/sandbox/sessions/{id}/execute", sessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("code", "x".repeat(2001)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SANDBOX_CODE"));
        mockMvc.perform(post(API_PATH + "/sandbox/sessions/{id}/commands", sessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("command", "x".repeat(2001)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SANDBOX_COMMAND"));
        mockMvc.perform(get(API_PATH + "/sandbox/sessions").with(owner.caller()).param("status", "BOGUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SANDBOX_SESSION_STATE"));
        mockMvc.perform(get(API_PATH + "/sandbox/sessions").with(owner.caller()).param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));
        mockMvc.perform(get(API_PATH + "/sandbox/sessions").with(owner.caller()).param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
    }

    @Test
    void remoteErrorsMapToStableDomainCodesWithoutLeakingSecrets() throws Exception {
        TestActor owner = createActor("sandbox-remote-error", OWNER_PERMISSIONS);
        MvcResult rejected = mockMvc.perform(post(API_PATH + "/sandbox/sessions")
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"template\":\"rejected-template\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SANDBOX_UPSTREAM_REJECTED"))
                .andReturn();
        String rejectedBody = rejected.getResponse().getContentAsString();
        assertThat(rejectedBody).contains("template is not available");
        assertThat(rejectedBody).doesNotContain(MockTencentAgsServer.API_KEY);
        assertThat(rejectedBody).doesNotContain("RAW-RESPONSE-LEAK-MARKER");

        Map<String, Object> failedSession = jdbcTemplate.queryForMap(
                "select id, state, error_code, sandbox_id from rh_sandbox_session "
                        + "where owner_user_id = ? order by id desc limit 1",
                owner.userId());
        assertThat(failedSession.get("state")).isEqualTo("FAILED");
        assertThat(failedSession.get("error_code")).isEqualTo("SANDBOX_UPSTREAM_REJECTED");
        assertThat(failedSession.get("sandbox_id")).isNull();

        mockMvc.perform(post(API_PATH + "/sandbox/sessions")
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"template\":\"missing-template\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SANDBOX_REMOTE_NOT_FOUND"));
        mockMvc.perform(post(API_PATH + "/sandbox/sessions")
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"template\":\"unavailable-template\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SANDBOX_UPSTREAM_UNAVAILABLE"));

        int redirectMark = MOCK.requests().size();
        mockMvc.perform(post(API_PATH + "/sandbox/sessions")
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"template\":\"redirect-template\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SANDBOX_UPSTREAM_ERROR"));
        assertThat(newRequests(redirectMark)).noneMatch(request -> request.path().equals("/redirect-target"));

        long sessionId = createSession(owner, null, null, null);
        mockMvc.perform(post(API_PATH + "/sandbox/sessions/{id}/execute", sessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"TRIGGER_REMOTE_UNAVAILABLE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SANDBOX_UPSTREAM_UNAVAILABLE"));
        Map<String, Object> failedExecution = jdbcTemplate.queryForMap(
                "select status, error_json, timed_out from rh_sandbox_execution "
                        + "where session_id = ? order by id desc limit 1",
                sessionId);
        assertThat(failedExecution.get("status")).isEqualTo("FAILED");
        assertThat((String) failedExecution.get("error_json")).contains("SANDBOX_UPSTREAM_UNAVAILABLE");

        mockMvc.perform(post(API_PATH + "/sandbox/sessions/{id}/execute", sessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"TRIGGER_EXECUTION_TIMEOUT\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SANDBOX_EXECUTION_TIMEOUT"));
        Map<String, Object> timedOutExecution = jdbcTemplate.queryForMap(
                "select status, error_json, timed_out from rh_sandbox_execution "
                        + "where session_id = ? order by id desc limit 1",
                sessionId);
        assertThat(timedOutExecution.get("status")).isEqualTo("FAILED");
        assertThat(timedOutExecution.get("timed_out")).isEqualTo(true);
        assertThat((String) timedOutExecution.get("error_json")).contains("SANDBOX_EXECUTION_TIMEOUT");
    }

    @Test
    void expiredSessionsAreStoppedByCleanupAndRemoteKill() throws Exception {
        TestActor owner = createActor("sandbox-cleanup", OWNER_PERMISSIONS);
        long expiredId = createSession(owner, null, null, null);
        long activeId = createSession(owner, null, null, null);
        String expiredSandboxId = jdbcTemplate.queryForObject(
                "select sandbox_id from rh_sandbox_session where id = ?", String.class, expiredId);
        jdbcTemplate.update(
                "update rh_sandbox_session set expires_at = ? where id = ?",
                Timestamp.from(Instant.now().minusSeconds(60)),
                expiredId);
        int mark = MOCK.requests().size();
        SandboxCleanupResult result = sandboxService.cleanupExpiredSessions();
        assertThat(result.cleanedSessions()).isGreaterThanOrEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "select state from rh_sandbox_session where id = ?", String.class, expiredId))
                .isEqualTo("STOPPED");
        assertThat(jdbcTemplate.queryForObject(
                "select state from rh_sandbox_session where id = ?", String.class, activeId))
                .isEqualTo("ACTIVE");
        assertThat(newRequests(mark)).anySatisfy(request -> {
            assertThat(request.method()).isEqualTo("DELETE");
            assertThat(request.path()).isEqualTo("/sandboxes/" + expiredSandboxId);
        });
    }

    private List<Long> permissionIdsForRole(long roleId) {
        return jdbcTemplate.queryForList(
                "select permission_id from rh_identity_role_permission where role_id = ?",
                Long.class,
                roleId);
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        String subject = prefix + "-" + UUID.randomUUID();
        RequestPostProcessor caller = auth(subject, permissions);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        Number userId = JsonPath.read(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(subject, userId.longValue(), caller);
    }

    private TestActor mgtActor() throws Exception {
        RequestPostProcessor caller = mgtAuth("mgt-subject", ALL_PERMISSIONS);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        Number userId = JsonPath.read(me.getResponse().getContentAsString(), "$.id");
        return new TestActor("mgt-subject", userId.longValue(), caller);
    }

    private long createSession(
            TestActor actor, String template, Integer timeoutSeconds, Long runtimeRunId) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        if (template != null) {
            payload.put("template", template);
        }
        if (timeoutSeconds != null) {
            payload.put("timeoutSeconds", timeoutSeconds);
        }
        if (runtimeRunId != null) {
            payload.put("runtimeRunId", runtimeRunId);
        }
        MvcResult result = mockMvc.perform(post(API_PATH + "/sandbox/sessions")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andReturn();
        return readLong(result.getResponse().getContentAsString(), "$.id");
    }

    private List<MockTencentAgsServer.RecordedRequest> newRequests(int mark) {
        return List.copyOf(MOCK.requests().subList(mark, MOCK.requests().size()));
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private static String queryParameter(String rawQuery, String name) {
        if (rawQuery == null) {
            return null;
        }
        for (String part : rawQuery.split("&")) {
            int separator = part.indexOf('=');
            if (separator < 0) {
                continue;
            }
            String key = URLDecoder.decode(part.substring(0, separator), StandardCharsets.UTF_8);
            if (name.equals(key)) {
                return URLDecoder.decode(part.substring(separator + 1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    private static void assertNoSecret(String body) {
        assertThat(body).doesNotContain("envd-secret-", "envd-rotated-", "traffic-secret-", "traffic-rotated-");
        assertThat(body).doesNotContain("envdAccessToken");
        assertThat(body).doesNotContain("trafficAccessToken");
    }

    private record TestActor(String subject, long userId, RequestPostProcessor caller) {
    }
}
