package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.provider.core.text.TextProviderClient;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import com.righthand.server.MockTencentAgsServer.RecordedRequest;
import com.righthand.assistant.service.AssistantRunRecoveryService;
import com.righthand.sandbox.service.SandboxService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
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
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

@SpringBootTest(properties = {
    "right-hand.sandbox.enabled=true",
    "right-hand.sandbox.cleanup-enabled=false",
    "right-hand.assistant.agent.retry-backoff-ms=0",
    "right-hand.assistant.agent.max-attempts=3"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(AssistantSandboxIntegrationTest.TestTextProviderConfiguration.class)
class AssistantSandboxIntegrationTest {
    private static final MockTencentAgsServer MOCK = MockTencentAgsServer.start();
    private static final String TEXT_PROTOCOL = "test-assistant-sandbox-text";

    @DynamicPropertySource
    static void sandboxProperties(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.datasource.url",
                () -> "jdbc:h2:mem:right_hand_assistant_sandbox;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        registry.add("right-hand.sandbox.tencent.api-base-url", MOCK::baseUrl);
        registry.add("right-hand.sandbox.tencent.envd-url-template", MOCK::envdTemplate);
        registry.add("right-hand.sandbox.tencent.api-key-env", () -> MockTencentAgsServer.API_KEY_ENV);
        registry.add("right-hand.sandbox.tencent.auth-mode", () -> "API_KEY");
        registry.add(MockTencentAgsServer.API_KEY_ENV, () -> MockTencentAgsServer.API_KEY);
        registry.add("right-hand.sandbox.tencent.request-timeout-ms", () -> "2000");
        registry.add("right-hand.sandbox.tencent.execution-timeout-ms", () -> "2000");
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
    private ObjectMapper objectMapper;
    @Autowired
    private ModelProviderRepository providerRepository;
    @Autowired
    private AiModelRepository modelRepository;
    @Autowired
    private ScriptedTextProviderClient scriptedTextProviderClient;
    @Autowired
    private SandboxService sandboxService;
    @Autowired
    private AssistantRunRecoveryService recoveryService;

    @Test
    void sandboxRunCodeToolLinksSessionExecutesAndStopsAfterSuccess() throws Exception {
        TestActor actor = createActor("assistant-sandbox-code", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "10.0000");
        long sessionId = createSession(actor.caller(), "Assistant sandbox code session");
        scriptedTextProviderClient.script(
                model.modelCode(),
                toolReply("sandbox_run_code", "{\"code\":\"print('hello')\",\"language\":\"python\"}", "Run code"),
                finalReply("The sandbox printed hello.", "Answer"));
        int mark = MOCK.requests().size();

        MvcResult created = startAgent(actor.caller(), sessionId,
                agentBody(model.modelCode(), "Run the hello program.", "assistant-sandbox-" + UUID.randomUUID()));
        String body = created.getResponse().getContentAsString();
        long runId = readLong(body, "$.id");

        assertThat(readString(body, "$.status")).isEqualTo("SUCCEEDED");
        assertThat(readString(body, "$.assistantMessage.content")).isEqualTo("The sandbox printed hello.");
        assertThat((List<?>) JsonPath.read(body, "$.toolCalls")).hasSize(1);
        assertThat(readString(body, "$.toolCalls[0].toolName")).isEqualTo("sandbox_run_code");
        assertThat(readString(body, "$.toolCalls[0].status")).isEqualTo("SUCCEEDED");
        assertThat((Boolean) JsonPath.read(body, "$.toolCalls[0].requiresApproval")).isFalse();
        assertThat(readString(body, "$.toolCalls[0].result.status")).isEqualTo("SUCCEEDED");
        assertThat(readString(body, "$.toolCalls[0].result.stdout")).isEqualTo("hello\nworld\n");
        assertThat(readString(body, "$.toolCalls[0].result.stderr")).isEqualTo("warn\n");
        assertThat(readLong(body, "$.toolCalls[0].result.executionCount")).isEqualTo(3L);
        assertThat(readString(body, "$.toolCalls[0].result.results[0].text")).isEqualTo("42");
        assertThat((Boolean) JsonPath.read(body, "$.toolCalls[0].result.timedOut")).isFalse();
        JsonNode resultNode = objectMapper.readTree(body).get("toolCalls").get(0).get("result");
        assertThat(resultNode.get("exitCode").isNull()).isTrue();
        assertThat(resultNode.has("input")).isFalse();
        assertNoSecret(body);

        List<TextProviderRequest> calls = scriptedTextProviderClient.requests(model.modelCode());
        assertThat(calls).hasSize(2);
        String systemPrompt = calls.getFirst().messages().getFirst().content();
        assertThat(systemPrompt)
                .contains("sandbox_run_code", "sandbox_run_command", "sandbox_write_file", "sandbox_read_file")
                .contains("arguments:");
        assertThat(calls.get(1).messages().getLast().content())
                .contains("tool=sandbox_run_code", "status=SUCCEEDED", "executionCount", "hello");

        long sandboxSessionId = jdbcTemplate.queryForObject(
                "select id from rh_sandbox_session where assistant_run_id = ?", Long.class, runId);
        Map<String, Object> sandboxSession = jdbcTemplate.queryForMap(
                "select assistant_run_id, runtime_run_id, state, owner_user_id, sandbox_id from rh_sandbox_session where id = ?",
                sandboxSessionId);
        assertThat(((Number) sandboxSession.get("assistant_run_id")).longValue()).isEqualTo(runId);
        assertThat(sandboxSession.get("runtime_run_id")).isNull();
        assertThat(sandboxSession.get("state")).isEqualTo("STOPPED");
        assertThat(((Number) sandboxSession.get("owner_user_id")).longValue()).isEqualTo(actor.userId());
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from rh_sandbox_session where assistant_run_id = ?", Integer.class, runId))
                .isEqualTo(1);

        List<RecordedRequest> requests = newRequests(mark);
        assertThat(requests).filteredOn(request -> request.path().contains("/execute")).hasSize(1);
        RecordedRequest execute = requests.stream()
                .filter(request -> request.path().contains("/execute"))
                .findFirst()
                .orElseThrow();
        assertThat(execute.json().get("code").stringValue()).isEqualTo("print('hello')");
        assertThat(execute.json().get("language").stringValue()).isEqualTo("python");
        assertThat(requests).filteredOn(request -> request.method().equals("DELETE")
                        && request.path().equals("/sandboxes/" + sandboxSession.get("sandbox_id")))
                .hasSize(1);

        MvcResult listed = mockMvc.perform(get(API_PATH + "/assistant/runs/{runId}/sandbox-sessions", runId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value((int) sandboxSessionId))
                .andExpect(jsonPath("$[0].assistantRunId").value((int) runId))
                .andExpect(jsonPath("$[0].state").value("STOPPED"))
                .andReturn();
        String listedBody = listed.getResponse().getContentAsString();
        assertThat(objectMapper.readTree(listedBody).get(0).get("runtimeRunId").isNull()).isTrue();
        assertNoSecret(listedBody);

        TestActor outsider = createActor("assistant-sandbox-outsider", "assistant:read");
        mockMvc.perform(get(API_PATH + "/assistant/runs/{runId}/sandbox-sessions", runId)
                        .with(outsider.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_ACCESS_DENIED"));
        mockMvc.perform(get(API_PATH + "/assistant/runs/{runId}/sandbox-sessions", runId)
                        .with(auth("assistant-sandbox-reader-" + UUID.randomUUID())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(API_PATH + "/assistant/runs/{runId}/sandbox-sessions", runId + 100000L)
                        .with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_RUN_NOT_FOUND"));
    }

    @Test
    void sandboxFileAndCommandToolsShareOneSessionAndStopAfterSuccess() throws Exception {
        TestActor actor = createActor("assistant-sandbox-tools", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "10.0000");
        long sessionId = createSession(actor.caller(), "Assistant sandbox tools session");
        scriptedTextProviderClient.script(
                model.modelCode(),
                toolReply("sandbox_write_file",
                        "{\"path\":\"/tmp/note.txt\",\"content\":\"sandbox note\"}", "Write file"),
                toolReply("sandbox_read_file", "{\"path\":\"/tmp/note.txt\"}", "Read file"),
                toolReply("sandbox_run_command", "{\"command\":\"echo hello-command\"}", "Run command"),
                finalReply("Tools completed.", "Answer"));

        MvcResult created = startAgent(actor.caller(), sessionId,
                agentBody(model.modelCode(), "Use the sandbox tools.", "assistant-sandbox-tools-" + UUID.randomUUID()));
        String body = created.getResponse().getContentAsString();
        long runId = readLong(body, "$.id");

        assertThat(readString(body, "$.status")).isEqualTo("SUCCEEDED");
        assertThat((List<?>) JsonPath.read(body, "$.toolCalls")).hasSize(3);
        assertThat(readString(body, "$.toolCalls[0].result.path")).isEqualTo("/tmp/note.txt");
        assertThat(readLong(body, "$.toolCalls[0].result.bytesWritten")).isEqualTo("sandbox note".length());
        assertThat(readString(body, "$.toolCalls[1].result.path")).isEqualTo("/tmp/note.txt");
        assertThat(readString(body, "$.toolCalls[1].result.content")).isEqualTo("sandbox note");
        assertThat(readString(body, "$.toolCalls[2].result.status")).isEqualTo("SUCCEEDED");
        assertThat(readString(body, "$.toolCalls[2].result.stdout")).isEqualTo("hello-command\n");
        assertThat(readLong(body, "$.toolCalls[2].result.exitCode")).isEqualTo(0L);
        assertThat((Boolean) JsonPath.read(body, "$.toolCalls[2].result.timedOut")).isFalse();
        long resultSessionId = readLong(body, "$.toolCalls[2].result.sessionId");
        assertThat(jdbcTemplate.queryForObject(
                "select id from rh_sandbox_session where assistant_run_id = ?", Long.class, runId))
                .isEqualTo(resultSessionId);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from rh_sandbox_session where assistant_run_id = ?", Integer.class, runId))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "select state from rh_sandbox_session where assistant_run_id = ?", String.class, runId))
                .isEqualTo("STOPPED");
    }

    @Test
    void invalidSandboxToolArgumentsAreReportedWithoutCreatingSession() throws Exception {
        TestActor actor = createActor("assistant-sandbox-invalid", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "10.0000");
        long sessionId = createSession(actor.caller(), "Assistant sandbox invalid session");
        scriptedTextProviderClient.script(
                model.modelCode(),
                toolReply("sandbox_run_code", "{}", "Invalid code step"),
                finalReply("Recovered after invalid arguments.", "Answer"));
        int mark = MOCK.requests().size();

        MvcResult created = startAgent(actor.caller(), sessionId,
                agentBody(model.modelCode(), "Try invalid arguments.", "assistant-sandbox-invalid-" + UUID.randomUUID()));
        String body = created.getResponse().getContentAsString();
        long runId = readLong(body, "$.id");

        assertThat(readString(body, "$.status")).isEqualTo("SUCCEEDED");
        assertThat(readString(body, "$.toolCalls[0].status")).isEqualTo("FAILED");
        assertThat(readString(body, "$.toolCalls[0].errorCode"))
                .isEqualTo("ASSISTANT_AGENT_INVALID_TOOL_ARGUMENTS");
        assertThat(readString(body, "$.toolCalls[0].errorMessage")).contains("code");
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from rh_sandbox_session where assistant_run_id = ?", Integer.class, runId))
                .isZero();
        assertThat(newRequests(mark)).noneMatch(request -> request.path().contains("/execute"));
        assertThat(scriptedTextProviderClient.requests(model.modelCode())).hasSize(2);
    }

    @Test
    void failedAgentRunStopsItsSandboxSession() throws Exception {
        TestActor actor = createActor("assistant-sandbox-failed", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "10.0000");
        long sessionId = createSession(actor.caller(), "Assistant sandbox failed session");
        scriptedTextProviderClient.script(
                model.modelCode(),
                toolReply("sandbox_run_code", "{\"code\":\"print('fail')\"}", "Run code"),
                "not json",
                "not json",
                "not json");

        MvcResult created = startAgent(actor.caller(), sessionId,
                agentBody(model.modelCode(), "Fail after using the sandbox.", "assistant-sandbox-failed-" + UUID.randomUUID()));
        String body = created.getResponse().getContentAsString();
        long runId = readLong(body, "$.id");

        assertThat(readString(body, "$.status")).isEqualTo("FAILED");
        assertThat(readString(body, "$.errorCode")).isEqualTo("ASSISTANT_AGENT_INVALID_PLAN");
        assertThat(jdbcTemplate.queryForObject(
                "select state from rh_sandbox_session where assistant_run_id = ?", String.class, runId))
                .isEqualTo("STOPPED");
        assertThat(scriptedTextProviderClient.requests(model.modelCode())).hasSize(4);
    }

    @Test
    void cancelledAgentRunStopsItsSandboxSession() throws Exception {
        TestActor actor = createActor("assistant-sandbox-cancel", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "25.0000");
        ModelDefinition imageModel = createModel("IMAGE", "test-image", "3.0000");
        long sessionId = createSession(actor.caller(), "Assistant sandbox cancel session");
        String imageArguments = "{\"modelCode\":\"" + imageModel.modelCode()
                + "\",\"prompt\":\"A lighthouse\",\"size\":\"1024x1024\"}";
        scriptedTextProviderClient.script(
                model.modelCode(),
                toolReply("sandbox_run_code", "{\"code\":\"print('wait')\"}", "Run code"),
                toolReply("generate_image", imageArguments, "Generate image"));

        MvcResult created = startAgent(actor.caller(), sessionId,
                agentBody(model.modelCode(), "Wait for approval after using the sandbox.",
                        "assistant-sandbox-cancel-" + UUID.randomUUID()));
        String body = created.getResponse().getContentAsString();
        long runId = readLong(body, "$.id");

        assertThat(readString(body, "$.status")).isEqualTo("WAITING_APPROVAL");
        assertThat((List<?>) JsonPath.read(body, "$.toolCalls")).hasSize(2);
        assertThat(readString(body, "$.toolCalls[1].status")).isEqualTo("PENDING_APPROVAL");
        assertThat(jdbcTemplate.queryForObject(
                "select state from rh_sandbox_session where assistant_run_id = ?", String.class, runId))
                .isEqualTo("ACTIVE");

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/cancel", sessionId, runId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertThat(jdbcTemplate.queryForObject(
                "select state from rh_sandbox_session where assistant_run_id = ?", String.class, runId))
                .isEqualTo("STOPPED");
    }

    @Test
    void sandboxExecutionErrorIsReturnedToTheModel() throws Exception {
        TestActor actor = createActor("assistant-sandbox-exec-error", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "10.0000");
        long sessionId = createSession(actor.caller(), "Assistant sandbox execution error session");
        scriptedTextProviderClient.script(
                model.modelCode(),
                toolReply("sandbox_run_code", "{\"code\":\"TRIGGER_INTERPRETER_ERROR\"}", "Run failing code"),
                finalReply("Handled the execution error.", "Answer"));

        MvcResult created = startAgent(actor.caller(), sessionId,
                agentBody(model.modelCode(), "Trigger a code error.",
                        "assistant-sandbox-exec-error-" + UUID.randomUUID()));
        String body = created.getResponse().getContentAsString();
        long runId = readLong(body, "$.id");

        assertThat(readString(body, "$.status")).isEqualTo("SUCCEEDED");
        assertThat(readString(body, "$.toolCalls[0].status")).isEqualTo("SUCCEEDED");
        assertThat(readString(body, "$.toolCalls[0].result.status")).isEqualTo("FAILED");
        assertThat(readString(body, "$.toolCalls[0].result.stdout")).isEqualTo("before\n");
        assertThat(readString(body, "$.toolCalls[0].result.error.name")).isEqualTo("ZeroDivisionError");
        assertThat(jdbcTemplate.queryForObject(
                "select state from rh_sandbox_session where assistant_run_id = ?", String.class, runId))
                .isEqualTo("STOPPED");
        List<TextProviderRequest> calls = scriptedTextProviderClient.requests(model.modelCode());
        assertThat(calls.get(1).messages().getLast().content()).contains("ZeroDivisionError");
    }

    @Test
    void sandboxToolDomainErrorIsRecordedAsFailedToolCall() throws Exception {
        TestActor actor = createActor(
                "assistant-sandbox-domain-error", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "10.0000");
        long sessionId = createSession(actor.caller(), "Assistant sandbox domain error session");
        scriptedTextProviderClient.script(
                model.modelCode(),
                toolReply("sandbox_read_file", "{\"path\":\"/tmp/missing.txt\"}", "Read missing file"),
                finalReply("Handled the missing file.", "Answer"));

        MvcResult created = startAgent(actor.caller(), sessionId,
                agentBody(model.modelCode(), "Read a missing file.",
                        "assistant-sandbox-domain-error-" + UUID.randomUUID()));
        String body = created.getResponse().getContentAsString();
        long runId = readLong(body, "$.id");

        assertThat(readString(body, "$.status")).isEqualTo("SUCCEEDED");
        assertThat(readString(body, "$.toolCalls[0].status")).isEqualTo("FAILED");
        assertThat(readString(body, "$.toolCalls[0].errorCode")).isEqualTo("SANDBOX_REMOTE_NOT_FOUND");
        assertThat(readString(body, "$.toolCalls[0].errorMessage")).isNotBlank();
        assertThat(jdbcTemplate.queryForObject(
                "select state from rh_sandbox_session where assistant_run_id = ?", String.class, runId))
                .isEqualTo("STOPPED");
    }


    @Test
    void stoppedAgentRunStopsItsSandboxSession() throws Exception {
        TestActor actor = createActor("assistant-sandbox-stop", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "25.0000");
        ModelDefinition imageModel = createModel("IMAGE", "test-image", "3.0000");
        long sessionId = createSession(actor.caller(), "Assistant sandbox stop session");
        String imageArguments = "{\"modelCode\":\"" + imageModel.modelCode()
                + "\",\"prompt\":\"A lighthouse\",\"size\":\"1024x1024\"}";
        scriptedTextProviderClient.script(
                model.modelCode(),
                toolReply("sandbox_run_code", "{\"code\":\"print('stop')\"}", "Run code"),
                toolReply("generate_image", imageArguments, "Generate image"));

        MvcResult created = startAgent(actor.caller(), sessionId,
                agentBody(model.modelCode(), "Stop after using the sandbox.",
                        "assistant-sandbox-stop-" + UUID.randomUUID()));
        String body = created.getResponse().getContentAsString();
        long runId = readLong(body, "$.id");
        assertThat(readString(body, "$.status")).isEqualTo("WAITING_APPROVAL");
        assertThat(jdbcTemplate.queryForObject(
                "select state from rh_sandbox_session where assistant_run_id = ?", String.class, runId))
                .isEqualTo("ACTIVE");

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/stop", sessionId, runId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertThat(jdbcTemplate.queryForObject(
                "select state from rh_sandbox_session where assistant_run_id = ?", String.class, runId))
                .isEqualTo("STOPPED");
    }

    @Test
    void timeoutRecoveredRunStopsItsSandboxSession() throws Exception {
        TestActor actor = createActor("assistant-sandbox-recovery", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "0.0000");
        long sessionId = createSession(actor.caller(), "Assistant sandbox recovery session");
        scriptedTextProviderClient.script(
                model.modelCode(),
                toolReply("sandbox_run_code", "{\"code\":\"print('recovered')\"}", "Run code"),
                finalReply("Done.", "Answer"));
        MvcResult created = startAgent(actor.caller(), sessionId,
                agentBody(model.modelCode(), "Recover after using the sandbox.",
                        "assistant-sandbox-recovery-" + UUID.randomUUID()));
        String body = created.getResponse().getContentAsString();
        long runId = readLong(body, "$.id");
        assertThat(readString(body, "$.status")).isEqualTo("SUCCEEDED");

        jdbcTemplate.update(
                "update rh_assistant_run set status = 'RUNNING', updated_at = ? where id = ?",
                OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(3600), runId);
        long activeSessionId = sandboxService.createAssistantSession(actor.userId(), runId, null, null).id();
        assertThat(recoveryService.recoverRun(runId)).isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "select status from rh_assistant_run where id = ?", String.class, runId))
                .isEqualTo("FAILED");
        assertThat(jdbcTemplate.queryForObject(
                "select state from rh_sandbox_session where id = ?", String.class, activeSessionId))
                .isEqualTo("STOPPED");
    }
    private MvcResult startAgent(RequestPostProcessor caller, long sessionId, String body) throws Exception {
        return mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/agent-runs", sessionId)
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn();
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        String subject = prefix + "-" + UUID.randomUUID();
        RequestPostProcessor caller = auth(subject, permissions);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        long userId = readLong(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(subject, userId, caller);
    }

    private long createSession(RequestPostProcessor caller, String title) throws Exception {
        MvcResult result = mockMvc.perform(post(API_PATH + "/assistant/sessions")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return readLong(result.getResponse().getContentAsString(), "$.id");
    }

    private void fundAccount(TestActor actor, String amount) throws Exception {
        mockMvc.perform(get(API_PATH + "/billing/account").with(actor.caller()))
                .andExpect(status().isOk());
        int updated = jdbcTemplate.update(
                "update rh_billing_account set available_balance = ?, frozen_balance = 0 where user_id = ?",
                new BigDecimal(amount),
                actor.userId());
        assertThat(updated).isEqualTo(1);
    }

    private ModelDefinition createModel(String capability, String protocol, String unitCost) {
        Instant now = Instant.now();
        String suffix = UUID.randomUUID().toString().replace("-", "");
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix, "Assistant sandbox test provider", protocol,
                "http://provider.invalid", null, true, now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(), "model-" + suffix, "Assistant sandbox test model",
                capability, new BigDecimal(unitCost), true, now));
        return new ModelDefinition(model.getModelCode());
    }

    private String finalReply(String content, String... steps) {
        ObjectNode node = objectMapper.createObjectNode();
        ArrayNode plan = node.putArray("plan");
        for (String step : steps) {
            plan.add(step);
        }
        node.put("type", "final");
        node.put("content", content);
        return objectMapper.writeValueAsString(node);
    }

    private String toolReply(String tool, String argumentsJson, String... steps) {
        ObjectNode node = objectMapper.createObjectNode();
        ArrayNode plan = node.putArray("plan");
        for (String step : steps) {
            plan.add(step);
        }
        node.put("type", "tool");
        node.put("tool", tool);
        node.set("arguments", objectMapper.readTree(argumentsJson));
        return objectMapper.writeValueAsString(node);
    }

    private String agentBody(String modelCode, String content, String clientRequestId) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("modelCode", modelCode);
        body.put("content", content);
        body.put("clientRequestId", clientRequestId);
        return objectMapper.writeValueAsString(body);
    }

    private List<RecordedRequest> newRequests(int mark) {
        return List.copyOf(MOCK.requests().subList(mark, MOCK.requests().size()));
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private static String readString(String body, String path) {
        return JsonPath.read(body, path).toString();
    }

    private static void assertNoSecret(String body) {
        assertThat(body).doesNotContain(
                "envd-secret-", "envd-rotated-", "traffic-secret-", "traffic-rotated-",
                "envdAccessToken", "trafficAccessToken");
    }

    private record TestActor(String subject, long userId, RequestPostProcessor caller) {
    }

    private record ModelDefinition(String modelCode) {
    }

    @TestConfiguration
    static class TestTextProviderConfiguration {
        @Bean
        ScriptedTextProviderClient scriptedTextProviderClient() {
            return new ScriptedTextProviderClient();
        }
    }

    static final class ScriptedTextProviderClient implements TextProviderClient {
        private final ConcurrentHashMap<String, Queue<String>> scripts = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<String, List<TextProviderRequest>> requests = new ConcurrentHashMap<>();

        void script(String modelCode, String... responses) {
            scripts.put(modelCode, new ConcurrentLinkedQueue<>(List.of(responses)));
        }

        List<TextProviderRequest> requests(String modelCode) {
            return List.copyOf(requests.getOrDefault(modelCode, List.of()));
        }

        @Override
        public String protocol() {
            return TEXT_PROTOCOL;
        }

        @Override
        public TextProviderResult complete(TextProviderRequest request) {
            requests.computeIfAbsent(request.modelCode(), key -> new CopyOnWriteArrayList<>())
                    .add(request);
            Queue<String> queue = scripts.get(request.modelCode());
            if (queue == null) {
                throw new IllegalStateException("No scripted responses for model " + request.modelCode());
            }
            String next = queue.poll();
            if (next == null) {
                throw new IllegalStateException("Scripted responses exhausted for model " + request.modelCode());
            }
            return new TextProviderResult(next);
        }
    }
}
