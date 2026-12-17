package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.provider.core.text.TextProviderClient;
import com.righthand.provider.core.text.TextProviderException;
import com.righthand.provider.core.text.TextProviderMessage;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import com.righthand.server.MockTencentAgsServer.RecordedRequest;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {
    "right-hand.sandbox.enabled=true",
    "right-hand.sandbox.cleanup-enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(RuntimeSandboxIntegrationTest.TestTextProviderConfiguration.class)
class RuntimeSandboxIntegrationTest {
    private static final MockTencentAgsServer MOCK = MockTencentAgsServer.start();
    private static final String TEST_PROTOCOL = "test-runtime-sandbox-text";
    private static final String MGT = "mgt-subject";

    @DynamicPropertySource
    static void sandboxProperties(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.datasource.url",
                () -> "jdbc:h2:mem:right_hand_runtime_sandbox;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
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
    private ObjectMapper objectMapper;
    @Autowired
    private ModelProviderRepository providerRepository;
    @Autowired
    private AiModelRepository modelRepository;
    @Autowired
    private ScriptedTextProvider textProvider;

    @Test
    void sandboxLoopExecutesCodeAndFinishesWithFinalAnswer() throws Exception {
        String modelCode = createModel();
        Fixture fixture = createPublishedAgent(modelCode, 5, 5, 1);
        textProvider.script(modelCode,
                toolCall("sandbox_run_code", "{\"code\":\"print('hello')\",\"language\":\"python\"}"),
                "```json\n{\"type\":\"final\",\"content\":\"The sandbox printed hello.\"}\n```");
        int mark = MOCK.requests().size();

        MvcResult invoked = invokeAgent(fixture.code(), modelCode, "Run the hello program.", Map.of("topic", "sandbox"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.outputText").value("The sandbox printed hello."))
                .andReturn();
        long runId = readLong(invoked, "$.id");
        String invokedBody = invoked.getResponse().getContentAsString();
        assertNoSecret(invokedBody);

        MvcResult sessions = mockMvc.perform(get(API_PATH + "/runtime/runs/{runId}/sandbox-sessions", runId).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].runtimeRunId").value((int) runId))
                .andExpect(jsonPath("$[0].state").value("STOPPED"))
                .andExpect(jsonPath("$[0].template").value("code-interpreter-v1"))
                .andReturn();
        String sessionsBody = sessions.getResponse().getContentAsString();
        assertNoSecret(sessionsBody);
        long sessionId = readLong(sessionsBody, "$[0].id");
        String sandboxId = JsonPath.read(sessionsBody, "$[0].sandboxId");

        List<RecordedRequest> requests = newRequests(mark);
        assertThat(requests).filteredOn(request -> request.path().equals("/v2/sandboxes")).hasSize(1);
        assertThat(requests).filteredOn(request -> request.method().equals("DELETE")
                && request.path().equals("/sandboxes/" + sandboxId)).hasSize(1);
        assertThat(requests).filteredOn(request -> request.path().contains("/execute")).hasSize(1);
        RecordedRequest execute = requests.stream()
                .filter(request -> request.path().contains("/execute")).findFirst().orElseThrow();
        assertThat(execute.json().get("code").stringValue()).isEqualTo("print('hello')");
        assertThat(execute.json().get("language").stringValue()).isEqualTo("python");

        String eventsBody = events(runId);
        assertThat(readEventTypes(eventsBody)).containsExactly(
                "run.started", "sandbox.created", "tool.called", "tool.result", "run.succeeded");
        JsonNode created = eventPayload(eventsBody, "sandbox.created");
        assertThat(created.get("sessionId").longValue()).isEqualTo(sessionId);
        assertThat(created.get("template").stringValue()).isEqualTo("code-interpreter-v1");
        JsonNode called = eventPayload(eventsBody, "tool.called");
        assertThat(called.get("tool").stringValue()).isEqualTo("sandbox_run_code");
        JsonNode result = eventPayload(eventsBody, "tool.result");
        assertThat(result.get("tool").stringValue()).isEqualTo("sandbox_run_code");
        assertThat(result.get("status").stringValue()).isEqualTo("SUCCEEDED");
        assertThat(result.has("stdout")).isFalse();
        assertNoSecret(eventsBody);

        List<TextProviderRequest> calls = textProvider.requests(modelCode);
        assertThat(calls).hasSize(2);
        TextProviderMessage systemMessage = calls.getFirst().messages().getFirst();
        assertThat(systemMessage.role()).isEqualTo("system");
        assertThat(systemMessage.content()).contains(
                "sandbox_run_code", "sandbox_run_command", "sandbox_write_file", "sandbox_read_file",
                "exactly one JSON object");
        TextProviderMessage initialUser = calls.getFirst().messages().get(1);
        assertThat(initialUser.role()).isEqualTo("user");
        assertThat(initialUser.content()).contains("Run the hello program.", "topic: sandbox");
        List<TextProviderMessage> continued = calls.get(1).messages();
        assertThat(continued).extracting(TextProviderMessage::role)
                .containsExactly("system", "user", "assistant", "user");
        assertThat(continued.get(2).content()).contains("sandbox_run_code");
        String feedbackBody = continued.getLast().content();
        assertThat(feedbackBody).doesNotContain(
                "envd-secret-", "traffic-secret-", "envdAccessToken", "trafficAccessToken");
        JsonNode feedback = objectMapper.readTree(feedbackBody);
        assertThat(feedback.get("tool").stringValue()).isEqualTo("sandbox_run_code");
        assertThat(feedback.get("status").stringValue()).isEqualTo("SUCCEEDED");
        assertThat(feedback.get("stdout").stringValue()).isEqualTo("hello\nworld\n");
        assertThat(feedback.get("stderr").stringValue()).isEqualTo("warn\n");
        assertThat(feedback.get("executionCount").intValue()).isEqualTo(3);
        assertThat(feedback.get("results").get(0).get("text").stringValue()).isEqualTo("42");
        assertThat(feedback.has("input")).isFalse();

        RequestPostProcessor outsider = auth(
                "runtime-sandbox-outsider-" + uniqueSuffix(), "runtime:read");
        mockMvc.perform(get(API_PATH + "/runtime/runs/{runId}/sandbox-sessions", runId).with(outsider))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RUNTIME_RUN_ACCESS_DENIED"));
        RequestPostProcessor readerWithoutRuntime = auth(
                "runtime-sandbox-noperm-" + uniqueSuffix(), "sandbox:read");
        mockMvc.perform(get(API_PATH + "/runtime/runs/{runId}/sandbox-sessions", runId)
                        .with(readerWithoutRuntime))
                .andExpect(status().isForbidden());
    }

    @Test
    void sandboxToolsWriteReadAndRunCommand() throws Exception {
        String modelCode = createModel();
        Fixture fixture = createPublishedAgent(modelCode, 5, 5, 1);
        textProvider.script(modelCode,
                toolCall("sandbox_write_file", "{\"path\":\"/tmp/note.txt\",\"content\":\"sandbox note\"}"),
                toolCall("sandbox_read_file", "{\"path\":\"/tmp/note.txt\"}"),
                toolCall("sandbox_run_command", "{\"command\":\"echo hello-command\"}"),
                finalAnswer("Tools completed."));

        MvcResult invoked = invokeAgent(fixture.code(), modelCode, "Use the sandbox tools.", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.outputText").value("Tools completed."))
                .andReturn();
        long runId = readLong(invoked, "$.id");

        List<TextProviderRequest> calls = textProvider.requests(modelCode);
        assertThat(calls).hasSize(4);
        JsonNode writeFeedback = objectMapper.readTree(calls.get(1).messages().getLast().content());
        assertThat(writeFeedback.get("path").stringValue()).isEqualTo("/tmp/note.txt");
        assertThat(writeFeedback.get("bytesWritten").intValue()).isEqualTo("sandbox note".length());
        JsonNode readFeedback = objectMapper.readTree(calls.get(2).messages().getLast().content());
        assertThat(readFeedback.get("path").stringValue()).isEqualTo("/tmp/note.txt");
        assertThat(readFeedback.get("content").stringValue()).isEqualTo("sandbox note");
        JsonNode commandFeedback = objectMapper.readTree(calls.get(3).messages().getLast().content());
        assertThat(commandFeedback.get("stdout").stringValue()).isEqualTo("hello-command\n");
        assertThat(commandFeedback.get("exitCode").intValue()).isEqualTo(0);
        assertThat(commandFeedback.get("timedOut").booleanValue()).isFalse();
        assertThat(commandFeedback.get("status").stringValue()).isEqualTo("SUCCEEDED");

        String eventsBody = events(runId);
        assertThat(countEvents(eventsBody, "tool.called")).isEqualTo(3);
        assertThat(countEvents(eventsBody, "tool.result")).isEqualTo(3);
        assertThat(countEvents(eventsBody, "run.succeeded")).isEqualTo(1);
        mockMvc.perform(get(API_PATH + "/runtime/runs/{runId}/sandbox-sessions", runId).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].state").value("STOPPED"));
    }

    @Test
    void rejectedToolCallsAreFedBackAndLoopContinues() throws Exception {
        String modelCode = createModel();
        Fixture fixture = createPublishedAgent(modelCode, 5, 5, 1);
        textProvider.script(modelCode,
                toolCall("sandbox_run_code", "{}"),
                toolCall("sandbox_missing_tool", "{}"),
                finalAnswer("Recovered after rejected tool calls."));
        int mark = MOCK.requests().size();

        MvcResult invoked = invokeAgent(fixture.code(), modelCode, "Recover from tool errors.", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.outputText").value("Recovered after rejected tool calls."))
                .andReturn();
        long runId = readLong(invoked, "$.id");

        List<TextProviderRequest> calls = textProvider.requests(modelCode);
        assertThat(calls).hasSize(3);
        JsonNode invalidArguments = objectMapper.readTree(calls.get(1).messages().getLast().content());
        assertThat(invalidArguments.get("tool").stringValue()).isEqualTo("sandbox_run_code");
        assertThat(invalidArguments.get("status").stringValue()).isEqualTo("FAILED");
        assertThat(invalidArguments.get("errorCode").stringValue()).isEqualTo("INVALID_TOOL_ARGUMENTS");
        JsonNode unknownTool = objectMapper.readTree(calls.get(2).messages().getLast().content());
        assertThat(unknownTool.get("status").stringValue()).isEqualTo("FAILED");
        assertThat(unknownTool.get("errorCode").stringValue()).isEqualTo("UNKNOWN_TOOL");

        String eventsBody = events(runId);
        assertThat(countEvents(eventsBody, "tool.called")).isEqualTo(2);
        assertThat(countEvents(eventsBody, "tool.result")).isEqualTo(2);
        assertThat(newRequests(mark)).noneMatch(request -> request.path().contains("/execute"));
        mockMvc.perform(get(API_PATH + "/runtime/runs/{runId}/sandbox-sessions", runId).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].state").value("STOPPED"));
    }

    @Test
    void sandboxToolDomainErrorsAreFedBackAndLoopContinues() throws Exception {
        String modelCode = createModel();
        Fixture fixture = createPublishedAgent(modelCode, 5, 5, 1);
        textProvider.script(modelCode,
                toolCall("sandbox_read_file", "{\"path\":\"/tmp/missing.txt\"}"),
                finalAnswer("Handled the missing file."));

        MvcResult invoked = invokeAgent(fixture.code(), modelCode, "Read the missing file.", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.outputText").value("Handled the missing file."))
                .andReturn();
        List<TextProviderRequest> calls = textProvider.requests(modelCode);
        assertThat(calls).hasSize(2);
        JsonNode feedback = objectMapper.readTree(calls.get(1).messages().getLast().content());
        assertThat(feedback.get("status").stringValue()).isEqualTo("FAILED");
        assertThat(feedback.get("errorCode").stringValue()).isEqualTo("SANDBOX_REMOTE_NOT_FOUND");
        assertThat(feedback.get("errorMessage").stringValue()).isNotBlank();
        String eventsBody = events(readLong(invoked, "$.id"));
        assertThat(countEvents(eventsBody, "tool.result")).isEqualTo(1);
        assertThat(eventPayload(eventsBody, "tool.result").get("summary").stringValue())
                .isEqualTo("SANDBOX_REMOTE_NOT_FOUND");
    }

    @Test
    void invalidPlanExhaustsDefaultRepairAttemptAndFails() throws Exception {
        String modelCode = createModel();
        Fixture fixture = createPublishedAgent(modelCode, 5, 5, null);
        textProvider.script(modelCode, "not json", "{\"type\":\"tool\"}");

        MvcResult invoked = invokeAgent(fixture.code(), modelCode, "Return a valid plan.", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorCode").value("RUNTIME_AGENT_INVALID_PLAN"))
                .andReturn();
        long runId = readLong(invoked, "$.id");
        List<TextProviderRequest> calls = textProvider.requests(modelCode);
        assertThat(calls).hasSize(2);
        assertThat(calls.get(1).messages().getLast().content())
                .contains("Your previous response is invalid", "not valid JSON");
        String eventsBody = events(runId);
        assertThat(countEvents(eventsBody, "run.failed")).isEqualTo(1);
        assertThat(eventPayload(eventsBody, "run.failed").get("errorCode").stringValue())
                .isEqualTo("RUNTIME_AGENT_INVALID_PLAN");
        mockMvc.perform(get(API_PATH + "/runtime/runs/{runId}/sandbox-sessions", runId).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].state").value("STOPPED"));
    }

    @Test
    void invalidPlanIsRepairedAfterCorrectionPrompt() throws Exception {
        String modelCode = createModel();
        Fixture fixture = createPublishedAgent(modelCode, 5, 5, 1);
        textProvider.script(modelCode, "not json", finalAnswer("Repaired answer."));

        invokeAgent(fixture.code(), modelCode, "Return a valid plan.", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.outputText").value("Repaired answer."));
        assertThat(textProvider.requests(modelCode)).hasSize(2);
    }

    @Test
    void exceedingMaxTurnsFailsWithStableErrorCode() throws Exception {
        String modelCode = createModel();
        Fixture fixture = createPublishedAgent(modelCode, 2, 5, 1);
        textProvider.script(modelCode,
                toolCall("sandbox_run_code", "{\"code\":\"1\"}"),
                toolCall("sandbox_run_code", "{\"code\":\"2\"}"));
        int mark = MOCK.requests().size();

        MvcResult invoked = invokeAgent(fixture.code(), modelCode, "Loop forever.", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorCode").value("RUNTIME_AGENT_MAX_STEPS_EXCEEDED"))
                .andReturn();
        long runId = readLong(invoked, "$.id");
        assertThat(textProvider.requests(modelCode)).hasSize(2);
        assertThat(newRequests(mark)).filteredOn(request -> request.path().contains("/execute"))
                .hasSize(2);
        assertThat(eventPayload(events(runId), "run.failed").get("errorCode").stringValue())
                .isEqualTo("RUNTIME_AGENT_MAX_STEPS_EXCEEDED");
        mockMvc.perform(get(API_PATH + "/runtime/runs/{runId}/sandbox-sessions", runId).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].state").value("STOPPED"));
    }

    @Test
    void exceedingMaxToolCallsFailsWithStableErrorCode() throws Exception {
        String modelCode = createModel();
        Fixture fixture = createPublishedAgent(modelCode, 5, 1, 1);
        textProvider.script(modelCode,
                toolCall("sandbox_run_code", "{\"code\":\"1\"}"),
                toolCall("sandbox_run_code", "{\"code\":\"2\"}"));
        int mark = MOCK.requests().size();

        MvcResult invoked = invokeAgent(fixture.code(), modelCode, "Call two tools.", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorCode").value("RUNTIME_AGENT_MAX_TOOL_CALLS_EXCEEDED"))
                .andReturn();
        long runId = readLong(invoked, "$.id");
        assertThat(textProvider.requests(modelCode)).hasSize(2);
        assertThat(newRequests(mark)).filteredOn(request -> request.path().contains("/execute"))
                .hasSize(1);
        assertThat(eventPayload(events(runId), "run.failed").get("errorCode").stringValue())
                .isEqualTo("RUNTIME_AGENT_MAX_TOOL_CALLS_EXCEEDED");
    }

    @Test
    void respondAfterWaitingInputStartsSandboxLoop() throws Exception {
        String modelCode = createModel();
        Fixture fixture = createPublishedAgent(
                modelCode, 5, 5, 1, "{\"type\":\"object\",\"required\":[\"topic\"]}");
        textProvider.script(modelCode,
                toolCall("sandbox_run_code", "{\"code\":\"print(1)\"}"),
                finalAnswer("Answered after waiting input."));

        MvcResult waiting = invokeAgent(fixture.code(), modelCode, "Use the input.", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITING_INPUT"))
                .andExpect(jsonPath("$.missingInputs[0]").value("topic"))
                .andReturn();
        long runId = readLong(waiting, "$.id");
        assertThat(textProvider.requests(modelCode)).isEmpty();
        mockMvc.perform(get(API_PATH + "/runtime/runs/{runId}/sandbox-sessions", runId).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(post(API_PATH + "/runtime/runs/{runId}/input", runId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("values", Map.of("topic", "cats")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.outputText").value("Answered after waiting input."));

        List<TextProviderRequest> calls = textProvider.requests(modelCode);
        assertThat(calls).hasSize(2);
        assertThat(calls.getFirst().messages().get(1).content()).contains("topic: cats");
        assertThat(readEventTypes(events(runId))).containsExactly(
                "run.started", "input.required", "sandbox.created", "tool.called", "tool.result",
                "run.succeeded");
        mockMvc.perform(get(API_PATH + "/runtime/runs/{runId}/sandbox-sessions", runId).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].runtimeRunId").value((int) runId))
                .andExpect(jsonPath("$[0].state").value("STOPPED"));
    }

    @Test
    void emptyOrOverlongFinalContentFails() throws Exception {
        String emptyModel = createModel();
        Fixture emptyFixture = createPublishedAgent(emptyModel, 5, 5, 1);
        textProvider.script(emptyModel, finalAnswer("   "));
        invokeAgent(emptyFixture.code(), emptyModel, "Return an empty final.", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorCode").value("RUNTIME_AGENT_EMPTY_OUTPUT"));

        String longModel = createModel();
        Fixture longFixture = createPublishedAgent(longModel, 5, 5, 1);
        textProvider.script(longModel, finalAnswer("x".repeat(100_001)));
        invokeAgent(longFixture.code(), longModel, "Return an overlong final.", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorCode").value("RUNTIME_AGENT_OUTPUT_TOO_LONG"));
    }

    @Test
    void textProviderExceptionKeepsProviderErrorClassification() throws Exception {
        String modelCode = createModel();
        Fixture fixture = createPublishedAgent(modelCode, 5, 5, 1);

        MvcResult invoked = invokeAgent(fixture.code(), modelCode, "Call the provider.", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorCode").value("TEST_PROVIDER_SCRIPT_EXHAUSTED"))
                .andReturn();
        mockMvc.perform(get(API_PATH + "/runtime/runs/{runId}/sandbox-sessions", readLong(invoked, "$.id"))
                        .with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].state").value("STOPPED"));
    }

    private ResultActions invokeAgent(
            String agentCode, String modelCode, String prompt, Map<String, String> input)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("memberType", "AGENT");
        body.put("memberCode", agentCode);
        body.put("clientRequestId", "runtime-sandbox-" + uniqueSuffix());
        body.put("modelCode", modelCode);
        body.put("prompt", prompt);
        if (input != null) {
            body.put("input", input);
        }
        return mockMvc.perform(post(API_PATH + "/runtime/invoke")
                .with(mgt())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    private Fixture createPublishedAgent(
            String modelCode, Integer maxTurns, Integer maxToolCalls, Integer maxRepairAttempts)
            throws Exception {
        return createPublishedAgent(
                modelCode, maxTurns, maxToolCalls, maxRepairAttempts, "{\"type\":\"object\"}");
    }

    private Fixture createPublishedAgent(
            String modelCode,
            Integer maxTurns,
            Integer maxToolCalls,
            Integer maxRepairAttempts,
            String inputSchemaJson) throws Exception {
        String code = "sandbox_agent_" + uniqueSuffix();
        MvcResult created = mockMvc.perform(post(API_PATH + "/runtime-agents")
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "agentCode", code,
                                "name", "Sandbox runtime agent",
                                "visibility", "PRIVATE"))))
                .andExpect(status().isCreated())
                .andReturn();
        long agentId = readLong(created, "$.id");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("systemPrompt", "You are a sandbox runtime test agent.");
        payload.put("executorType", "ASSISTANT_LOOP");
        payload.put("protocolVersion", "assistant-loop/v1");
        payload.put("modelCapabilityCode", "text.chat");
        payload.put("defaultModelCode", modelCode);
        payload.put("selectableModelCodes", List.of(modelCode));
        payload.put("temperatureBasisPoints", 70);
        payload.put("maxTurns", maxTurns);
        payload.put("maxToolCalls", maxToolCalls);
        payload.put("checkpointPolicy", "TOOL_BOUNDARY");
        payload.put("inputSchemaJson", inputSchemaJson);
        payload.put("outputSchemaJson", "{\"type\":\"object\"}");
        payload.put("responsePolicyMode", "NATIVE_TOOL_STREAM");
        payload.put("maxRepairAttempts", maxRepairAttempts);
        payload.put("skillBindings", List.of());
        payload.put("toolBindings", List.of());
        payload.put("resources", List.of());
        MvcResult saved = mockMvc.perform(put(API_PATH + "/runtime-agents/{agentId}/draft", agentId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult published = mockMvc.perform(
                        post(API_PATH + "/runtime-agents/{agentId}/draft/publish", agentId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "version", "1.0.0",
                                "expectedDigest", readString(saved, "$.digest")))))
                .andExpect(status().isOk())
                .andReturn();
        long versionId = readLong(published, "$.id");
        mockMvc.perform(post(API_PATH + "/runtime-agents/{agentId}/versions/{versionId}/activate",
                        agentId, versionId).with(mgt()))
                .andExpect(status().isOk());
        return new Fixture(agentId, versionId, code);
    }

    private String createModel() {
        String suffix = uniqueSuffix();
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "sandbox-provider-" + suffix, "Sandbox runtime provider", TEST_PROTOCOL,
                "http://provider.invalid", null, true, Instant.now()));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(), "sandbox-model-" + suffix, "Sandbox runtime model", "TEXT",
                new BigDecimal("0.0000"), true, Instant.now()));
        return model.getModelCode();
    }

    private String events(long runId) throws Exception {
        return mockMvc.perform(get(API_PATH + "/runtime/runs/{runId}/events", runId).with(mgt()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private List<String> readEventTypes(String eventsBody) throws Exception {
        List<String> types = new ArrayList<>();
        for (JsonNode item : objectMapper.readTree(eventsBody).get("items")) {
            types.add(item.get("eventType").stringValue());
        }
        return types;
    }

    private long countEvents(String eventsBody, String eventType) throws Exception {
        return readEventTypes(eventsBody).stream().filter(eventType::equals).count();
    }

    private JsonNode eventPayload(String eventsBody, String eventType) throws Exception {
        for (JsonNode item : objectMapper.readTree(eventsBody).get("items")) {
            if (eventType.equals(item.get("eventType").stringValue())) {
                return objectMapper.readTree(item.get("payloadJson").stringValue());
            }
        }
        throw new AssertionError("Event was not found: " + eventType);
    }

    private List<RecordedRequest> newRequests(int mark) {
        return List.copyOf(MOCK.requests().subList(mark, MOCK.requests().size()));
    }

    private static String toolCall(String toolName, String argumentsJson) {
        return "{\"type\":\"tool\",\"tool\":\"" + toolName + "\",\"arguments\":"
                + argumentsJson + "}";
    }

    private static String finalAnswer(String content) throws Exception {
        return new ObjectMapper().writeValueAsString(Map.of("type", "final", "content", content));
    }

    private void assertNoSecret(String body) {
        assertThat(body).doesNotContain(
                "envd-secret-", "envd-rotated-", "traffic-secret-", "traffic-rotated-",
                "envdAccessToken", "trafficAccessToken");
    }

    private static RequestPostProcessor mgt() {
        return auth(
                MGT,
                "skill:read", "skill:manage", "skill:execute",
                "skill:run:read", "skill:moderate",
                "runtime:read", "runtime:manage", "runtime:execute");
    }

    private static String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static long readLong(MvcResult result, String path) throws Exception {
        Number value = JsonPath.read(result.getResponse().getContentAsString(), path);
        return value.longValue();
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private static String readString(MvcResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }

    private record Fixture(long id, long versionId, String code) {
    }

    @TestConfiguration
    static class TestTextProviderConfiguration {
        @Bean
        ScriptedTextProvider scriptedSandboxTextProvider() {
            return new ScriptedTextProvider();
        }
    }

    static final class ScriptedTextProvider implements TextProviderClient {
        private final Map<String, Deque<String>> replies = new ConcurrentHashMap<>();
        private final Map<String, List<TextProviderRequest>> requests = new ConcurrentHashMap<>();

        @Override
        public String protocol() {
            return TEST_PROTOCOL;
        }

        @Override
        public TextProviderResult complete(TextProviderRequest request) {
            requests.computeIfAbsent(
                            request.modelCode(),
                            code -> Collections.synchronizedList(new ArrayList<>()))
                    .add(request);
            Deque<String> script = replies.get(request.modelCode());
            String reply = script == null ? null : script.pollFirst();
            if (reply == null) {
                throw new TextProviderException(
                        "TEST_PROVIDER_SCRIPT_EXHAUSTED",
                        "No scripted reply for model " + request.modelCode());
            }
            return new TextProviderResult(reply);
        }

        void script(String modelCode, String... responses) {
            replies.put(modelCode, new ConcurrentLinkedDeque<>(List.of(responses)));
        }

        List<TextProviderRequest> requests(String modelCode) {
            return List.copyOf(requests.getOrDefault(modelCode, List.of()));
        }
    }
}
