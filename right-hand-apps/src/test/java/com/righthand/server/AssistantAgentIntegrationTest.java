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
import com.righthand.assistant.service.AgentRunView;
import com.righthand.assistant.service.AssistantAgentService;
import com.righthand.assistant.service.AssistantRunRecoveryService;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.provider.core.text.TextProviderClient;
import com.righthand.provider.core.text.TextProviderException;
import com.righthand.provider.core.text.TextProviderMessage;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import com.righthand.support.error.ConflictException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

@SpringBootTest(properties = {
    "right-hand.assistant.agent.retry-backoff-ms=0",
    "right-hand.assistant.agent.max-attempts=3"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(AssistantAgentIntegrationTest.TestTextProviderConfiguration.class)
class AssistantAgentIntegrationTest {
    private static final String TEXT_PROTOCOL = "test-agent-text";
    private static final String BLOCKING_PROTOCOL = "test-agent-blocking";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ModelProviderRepository providerRepository;

    @Autowired
    private AiModelRepository modelRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ScriptedTextProviderClient scriptedTextProviderClient;

    @Autowired
    private BlockingAgentTextProviderClient blockingAgentTextProviderClient;

    @Autowired
    private AssistantAgentService assistantAgentService;

    @Autowired
    private AssistantRunRecoveryService recoveryService;

    @Test
    void finalResponseSucceedsSettlesAndPersistsPlan() throws Exception {
        TestActor actor = createActor("agent-final", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "25.0000");
        long sessionId = createSession(actor.caller(), "Agent final session");
        String clientRequestId = "agent-final-" + UUID.randomUUID();
        scriptedTextProviderClient.script(
                model.modelCode(), finalReply("Hello from agent", "Answer directly"));

        MvcResult created = startAgent(actor.caller(), sessionId,
                agentBody(model.modelCode(), "Say hello", clientRequestId));
        String createdBody = created.getResponse().getContentAsString();
        long runId = readLong(createdBody, "$.id");
        assertThat(URI.create(created.getResponse().getHeader("Location")).getPath())
                .isEqualTo(API_PATH + "/assistant/sessions/" + sessionId + "/agent-runs/" + runId);
        assertThat(readString(createdBody, "$.kind")).isEqualTo("AGENT");
        assertThat(readString(createdBody, "$.status")).isEqualTo("SUCCEEDED");
        assertThat(readString(createdBody, "$.billingStatus")).isEqualTo("SETTLED");
        assertThat(readDecimal(createdBody, "$.unitCost")).isEqualByComparingTo("25.0000");
        assertThat(readDecimal(createdBody, "$.actualCost")).isEqualByComparingTo("25.0000");
        assertThat(readLong(createdBody, "$.userMessage.seq")).isEqualTo(1L);
        assertThat(readString(createdBody, "$.userMessage.role")).isEqualTo("USER");
        assertThat(readLong(createdBody, "$.assistantMessage.seq")).isEqualTo(2L);
        assertThat(readString(createdBody, "$.assistantMessage.role")).isEqualTo("ASSISTANT");
        assertThat(readString(createdBody, "$.assistantMessage.content")).isEqualTo("Hello from agent");
        assertThat(readLong(createdBody, "$.iterationCount")).isEqualTo(1L);
        assertThat(readLong(createdBody, "$.maxSteps")).isEqualTo(5L);
        assertThat(readString(createdBody, "$.plan.type")).isEqualTo("final");
        assertThat(readString(createdBody, "$.plan.content")).isEqualTo("Hello from agent");
        assertThat(readString(createdBody, "$.plan.plan[0]")).isEqualTo("Answer directly");
        assertThat((List<?>) JsonPath.read(createdBody, "$.toolCalls")).isEmpty();
        assertThat((Object) JsonPath.read(createdBody, "$.pendingApproval")).isNull();

        List<RecordedCall> calls = scriptedTextProviderClient.callsFor(model.modelCode());
        assertThat(calls).hasSize(1);
        RecordedCall call = calls.getFirst();
        assertThat(call.transactionActive()).isFalse();
        assertThat(call.request().modelCode()).isEqualTo(model.modelCode());
        assertThat(call.request().baseUrl()).isEqualTo("http://provider.invalid");
        assertThat(call.request().messages()).hasSize(2);
        assertThat(call.request().messages().getFirst().role()).isEqualTo("system");
        assertThat(call.request().messages().getFirst().content())
                .contains("remember")
                .contains("generate_image")
                .contains("\"type\":\"final\"")
                .doesNotContain(
                        "sandbox_run_code",
                        "sandbox_run_command",
                        "sandbox_write_file",
                        "sandbox_read_file");
        assertThat(call.request().messages().getLast())
                .isEqualTo(new TextProviderMessage("user", "Say hello"));

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/agent-runs/{runId}", sessionId, runId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) runId))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.plan.type").value("final"))
                .andExpect(jsonPath("$.assistantMessage.content").value("Hello from agent"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/agent-runs?page=0&size=20", sessionId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) runId));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/messages", sessionId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].role").value("USER"))
                .andExpect(jsonPath("$.items[1].role").value("ASSISTANT"));
        assertAccount(actor, "75.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].changeType").value("SETTLE"))
                .andExpect(jsonPath("$.items[0].bizType").value("ASSISTANT_RUN"))
                .andExpect(jsonPath("$.items[0].bizId").value((int) runId))
                .andExpect(jsonPath("$.items[1].changeType").value("FREEZE"));
        assertThat(jdbcTemplate.queryForObject(
                "select kind from rh_assistant_run where id = ?", String.class, runId)).isEqualTo("AGENT");
        assertThat(jdbcTemplate.queryForObject(
                "select max_steps from rh_assistant_run where id = ?", Integer.class, runId)).isEqualTo(5);
        assertThat(jdbcTemplate.queryForObject(
                "select iteration_count from rh_assistant_run where id = ?", Integer.class, runId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "select plan_json from rh_assistant_run where id = ?", String.class, runId)).contains("\"type\":\"final\"");
    }

    @Test
    void rememberToolWritesMemoryAndInjectsItIntoLaterPrompts() throws Exception {
        TestActor actor = createActor("agent-remember", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "10.0000");
        long sessionId = createSession(actor.caller(), "Agent remember session");
        scriptedTextProviderClient.script(
                model.modelCode(),
                toolReply("remember", "{\"content\":\"User prefers blue\"}", "Remember preference"),
                finalReply("Noted, I will remember that.", "Confirm"));

        MvcResult created = startAgent(actor.caller(), sessionId,
                agentBody(model.modelCode(), "Remember my preference", "remember-" + UUID.randomUUID()));
        String createdBody = created.getResponse().getContentAsString();
        long runId = readLong(createdBody, "$.id");
        long memoryId = readLong(createdBody, "$.toolCalls[0].result.memoryId");
        assertThat(readString(createdBody, "$.status")).isEqualTo("SUCCEEDED");
        assertThat(readLong(createdBody, "$.iterationCount")).isEqualTo(2L);
        assertThat((List<?>) JsonPath.read(createdBody, "$.toolCalls")).hasSize(1);
        assertThat(readString(createdBody, "$.toolCalls[0].toolName")).isEqualTo("remember");
        assertThat(readString(createdBody, "$.toolCalls[0].status")).isEqualTo("SUCCEEDED");
        assertThat((Boolean) JsonPath.read(createdBody, "$.toolCalls[0].requiresApproval")).isFalse();
        assertThat(readLong(createdBody, "$.toolCalls[0].iteration")).isEqualTo(1L);
        assertThat(readString(createdBody, "$.toolCalls[0].arguments.content")).isEqualTo("User prefers blue");
        assertThat(readString(createdBody, "$.toolCalls[0].result.content")).isEqualTo("User prefers blue");
        assertThat(readString(createdBody, "$.assistantMessage.content")).isEqualTo("Noted, I will remember that.");
        assertThat(readString(createdBody, "$.plan.type")).isEqualTo("final");
        assertThat(readString(createdBody, "$.plan.plan[0]")).isEqualTo("Confirm");

        List<RecordedCall> calls = scriptedTextProviderClient.callsFor(model.modelCode());
        assertThat(calls).hasSize(2);
        assertThat(calls.get(0).request().messages().getFirst().content()).doesNotContain("User prefers blue");
        assertThat(calls.get(1).request().messages())
                .anySatisfy(message -> assertThat(message.content())
                        .contains("Tool feedback:")
                        .contains("status=SUCCEEDED")
                        .contains("memoryId"));

        mockMvc.perform(get(API_PATH + "/assistant/memories?page=0&size=20").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) memoryId))
                .andExpect(jsonPath("$.items[0].ownerUserId").value((int) actor.userId()))
                .andExpect(jsonPath("$.items[0].content").value("User prefers blue"))
                .andExpect(jsonPath("$.items[0].sourceRunId").value((int) runId));
        assertThat(count("select count(*) from rh_assistant_memory where owner_user_id = ?", actor.userId()))
                .isEqualTo(1);

        scriptedTextProviderClient.script(
                model.modelCode(), finalReply("Second answer", "Answer again"));
        MvcResult second = startAgent(actor.caller(), sessionId,
                agentBody(model.modelCode(), "What do I prefer?", "remember-second-" + UUID.randomUUID()));
        assertThat(readString(second.getResponse().getContentAsString(), "$.status")).isEqualTo("SUCCEEDED");
        List<RecordedCall> allCalls = scriptedTextProviderClient.callsFor(model.modelCode());
        assertThat(allCalls).hasSize(3);
        assertThat(allCalls.get(2).request().messages().getFirst().role()).isEqualTo("system");
        assertThat(allCalls.get(2).request().messages().getFirst().content())
                .contains("Stored memories for the user")
                .contains("User prefers blue");
        assertAccount(actor, "80.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                .andExpect(jsonPath("$.total").value(4));
    }

    @Test
    void generateImageToolWaitsApprovalThenExecutesAndFinalizes() throws Exception {
        TestActor actor = createActor("agent-image", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition agentModel = createModel("TEXT", TEXT_PROTOCOL, "10.0000");
        ModelDefinition imageModel = createModel("IMAGE", "test-image", "3.0000");
        long sessionId = createSession(actor.caller(), "Agent image session");
        String imageArguments = "{\"modelCode\":\"" + imageModel.modelCode()
                + "\",\"prompt\":\"A lighthouse\",\"size\":\"1024x1024\"}";
        scriptedTextProviderClient.script(
                agentModel.modelCode(),
                toolReply("generate_image", imageArguments, "Generate image"),
                finalReply("Your image task was submitted.", "Report"));

        MvcResult created = startAgent(actor.caller(), sessionId,
                agentBody(agentModel.modelCode(), "Draw a lighthouse", "approve-" + UUID.randomUUID()));
        String createdBody = created.getResponse().getContentAsString();
        long runId = readLong(createdBody, "$.id");
        long callId = readLong(createdBody, "$.toolCalls[0].id");
        assertThat(readString(createdBody, "$.status")).isEqualTo("WAITING_APPROVAL");
        assertThat(readString(createdBody, "$.billingStatus")).isEqualTo("FROZEN");
        assertThat((Object) JsonPath.read(createdBody, "$.assistantMessage")).isNull();
        assertThat(readLong(createdBody, "$.iterationCount")).isEqualTo(1L);
        assertThat(readString(createdBody, "$.toolCalls[0].status")).isEqualTo("PENDING_APPROVAL");
        assertThat((Boolean) JsonPath.read(createdBody, "$.toolCalls[0].requiresApproval")).isTrue();
        assertThat(readString(createdBody, "$.toolCalls[0].toolName")).isEqualTo("generate_image");
        assertThat(readString(createdBody, "$.toolCalls[0].arguments.prompt")).isEqualTo("A lighthouse");
        assertThat(readLong(createdBody, "$.pendingApproval.id")).isEqualTo(callId);
        assertThat(readString(createdBody, "$.pendingApproval.status")).isEqualTo("PENDING_APPROVAL");
        assertThat(scriptedTextProviderClient.callsFor(agentModel.modelCode())).hasSize(1);
        assertAccount(actor, "90.0000", "10.0000");
        assertThat(count("select count(*) from rh_image_generation_task where owner_user_id = ?", actor.userId()))
                .isZero();

        mockMvc.perform(get(API_PATH + "/assistant/approvals?page=0&size=20").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) callId))
                .andExpect(jsonPath("$.items[0].runId").value((int) runId))
                .andExpect(jsonPath("$.items[0].toolName").value("generate_image"))
                .andExpect(jsonPath("$.items[0].status").value("PENDING_APPROVAL"));
        TestActor other = createActor("agent-approve-other", "assistant:read", "assistant:write");
        mockMvc.perform(get(API_PATH + "/assistant/approvals?page=0&size=20").with(other.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        TestActor mgt = createMgt("assistant:read", "assistant:write");
        mockMvc.perform(get(API_PATH + "/assistant/approvals?page=0&size=20").with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        MvcResult approved = mockMvc.perform(
                        post(API_PATH + "/assistant/approvals/{toolCallId}/approve", callId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                .andExpect(jsonPath("$.assistantMessage.content").value("Your image task was submitted."))
                .andExpect(jsonPath("$.iterationCount").value(2))
                .andExpect(jsonPath("$.plan.type").value("final"))
                .andExpect(jsonPath("$.toolCalls[0].status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.toolCalls[0].decidedByUserId").value((int) actor.userId()))
                .andExpect(jsonPath("$.toolCalls[0].decidedAt").isNotEmpty())
                .andReturn();
        String approvedBody = approved.getResponse().getContentAsString();
        assertThat((Object) JsonPath.read(approvedBody, "$.pendingApproval")).isNull();
        long taskId = readLong(approvedBody, "$.toolCalls[0].result.taskId");
        assertThat(readString(approvedBody, "$.toolCalls[0].result.status")).isEqualTo("PENDING");
        assertThat(readString(approvedBody, "$.toolCalls[0].result.modelCode"))
                .isEqualTo(imageModel.modelCode());
        assertThat(readString(approvedBody, "$.toolCalls[0].result.size")).isEqualTo("1024x1024");
        String resultText = JsonPath.read(approvedBody, "$.toolCalls[0].result").toString()
                .toLowerCase(Locale.ROOT);
        assertThat(resultText)
                .doesNotContain("url")
                .doesNotContain("http")
                .doesNotContain("apikey")
                .doesNotContain("provider");
        assertThat(jdbcTemplate.queryForObject(
                "select owner_user_id from rh_image_generation_task where id = ?", Long.class, taskId))
                .isEqualTo(actor.userId());
        assertThat(jdbcTemplate.queryForObject(
                "select prompt from rh_image_generation_task where id = ?", String.class, taskId))
                .isEqualTo("A lighthouse");
        assertThat(jdbcTemplate.queryForObject(
                "select idempotency_key from rh_image_generation_task where id = ?", String.class, taskId))
                .isEqualTo("assistant-tool-call-" + callId);
        assertThat(jdbcTemplate.queryForObject(
                "select billing_status from rh_image_generation_task where id = ?", String.class, taskId))
                .isEqualTo("FROZEN");
        assertThat(scriptedTextProviderClient.callsFor(agentModel.modelCode())).hasSize(2);
        assertAccount(actor, "87.0000", "3.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items[0].changeType").value("SETTLE"))
                .andExpect(jsonPath("$.items[0].bizType").value("ASSISTANT_RUN"))
                .andExpect(jsonPath("$.items[1].changeType").value("FREEZE"))
                .andExpect(jsonPath("$.items[1].bizType").value("IMAGE_GENERATION"))
                .andExpect(jsonPath("$.items[2].bizType").value("ASSISTANT_RUN"));

        mockMvc.perform(post(API_PATH + "/assistant/approvals/{toolCallId}/approve", callId).with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_APPROVAL_ALREADY_DECIDED"));
        assertThat(scriptedTextProviderClient.callsFor(agentModel.modelCode())).hasSize(2);
        assertThat(count("select count(*) from rh_image_generation_task where owner_user_id = ?", actor.userId()))
                .isEqualTo(1);
        assertAccount(actor, "87.0000", "3.0000");
        mockMvc.perform(get(API_PATH + "/assistant/approvals?page=0&size=20").with(actor.caller()))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void rejectedToolIsNotExecutedAndFeedbackContinuesToFinal() throws Exception {
        TestActor actor = createActor("agent-reject", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition agentModel = createModel("TEXT", TEXT_PROTOCOL, "10.0000");
        ModelDefinition imageModel = createModel("IMAGE", "test-image", "3.0000");
        long sessionId = createSession(actor.caller(), "Agent reject session");
        String imageArguments = "{\"modelCode\":\"" + imageModel.modelCode()
                + "\",\"prompt\":\"A lighthouse\",\"size\":\"1024x1024\"}";
        scriptedTextProviderClient.script(
                agentModel.modelCode(),
                toolReply("generate_image", imageArguments, "Generate image"),
                finalReply("Understood, no image was generated.", "Acknowledge"));
        MvcResult created = startAgent(actor.caller(), sessionId,
                agentBody(agentModel.modelCode(), "Draw a lighthouse", "reject-" + UUID.randomUUID()));
        String createdBody = created.getResponse().getContentAsString();
        long callId = readLong(createdBody, "$.toolCalls[0].id");
        assertThat(readString(createdBody, "$.status")).isEqualTo("WAITING_APPROVAL");

        MvcResult rejected = mockMvc.perform(
                        post(API_PATH + "/assistant/approvals/{toolCallId}/reject", callId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                .andExpect(jsonPath("$.iterationCount").value(2))
                .andExpect(jsonPath("$.assistantMessage.content")
                        .value("Understood, no image was generated."))
                .andExpect(jsonPath("$.toolCalls[0].status").value("REJECTED"))
                .andExpect(jsonPath("$.toolCalls[0].decidedByUserId").value((int) actor.userId()))
                .andExpect(jsonPath("$.toolCalls[0].decidedAt").isNotEmpty())
                .andReturn();
        String rejectedBody = rejected.getResponse().getContentAsString();
        assertThat((Object) JsonPath.read(rejectedBody, "$.toolCalls[0].result")).isNull();
        assertThat((Object) JsonPath.read(rejectedBody, "$.pendingApproval")).isNull();
        assertThat(scriptedTextProviderClient.callsFor(agentModel.modelCode())).hasSize(2);
        List<TextProviderMessage> feedbackMessages = scriptedTextProviderClient
                .callsFor(agentModel.modelCode()).get(1).request().messages();
        assertThat(feedbackMessages).anySatisfy(message -> assertThat(message.content())
                .contains("status=REJECTED")
                .contains("rejected"));
        assertThat(count("select count(*) from rh_image_generation_task where owner_user_id = ?", actor.userId()))
                .isZero();
        assertAccount(actor, "90.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                .andExpect(jsonPath("$.total").value(2));
        mockMvc.perform(post(API_PATH + "/assistant/approvals/{toolCallId}/approve", callId).with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_APPROVAL_ALREADY_DECIDED"));
        mockMvc.perform(post(API_PATH + "/assistant/approvals/{toolCallId}/reject", callId).with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_APPROVAL_ALREADY_DECIDED"));
    }

    @Test
    void maxStepsExhaustionFailsRefundsAndKeepsToolHistory() throws Exception {
        TestActor actor = createActor("agent-max-steps", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "50.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "20.0000");
        long sessionId = createSession(actor.caller(), "Agent max steps session");
        scriptedTextProviderClient.script(
                model.modelCode(),
                toolReply("remember", "{\"content\":\"first memory\"}", "Remember one"),
                toolReply("remember", "{\"content\":\"second memory\"}", "Remember two"));
        MvcResult created = startAgent(actor.caller(), sessionId,
                agentBody(model.modelCode(), "Keep looping", "maxsteps-" + UUID.randomUUID(), 2));
        String createdBody = created.getResponse().getContentAsString();
        long runId = readLong(createdBody, "$.id");
        assertThat(readString(createdBody, "$.status")).isEqualTo("FAILED");
        assertThat(readString(createdBody, "$.billingStatus")).isEqualTo("REFUNDED");
        assertThat(readString(createdBody, "$.errorCode")).isEqualTo("ASSISTANT_AGENT_MAX_STEPS_EXCEEDED");
        assertThat(readString(createdBody, "$.errorMessage"))
                .isEqualTo("Assistant agent run exceeded the maximum number of steps.");
        assertThat((Object) JsonPath.read(createdBody, "$.assistantMessage")).isNull();
        assertThat(readLong(createdBody, "$.iterationCount")).isEqualTo(2L);
        assertThat(readLong(createdBody, "$.maxSteps")).isEqualTo(2L);
        assertThat((List<?>) JsonPath.read(createdBody, "$.toolCalls")).hasSize(2);
        assertThat(readString(createdBody, "$.toolCalls[1].status")).isEqualTo("SUCCEEDED");
        assertThat(readString(createdBody, "$.toolCalls[1].toolName")).isEqualTo("remember");
        assertThat(readString(createdBody, "$.plan.type")).isEqualTo("tool");
        assertThat(readString(createdBody, "$.plan.tool")).isEqualTo("remember");
        assertThat(scriptedTextProviderClient.callsFor(model.modelCode())).hasSize(2);
        assertAccount(actor, "50.0000", "0.0000");
        assertThat(count("select count(*) from rh_assistant_message where session_id = ?", sessionId)).isEqualTo(1);
        assertThat(count("select count(*) from rh_assistant_memory where owner_user_id = ?", actor.userId()))
                .isEqualTo(2);
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].changeType").value("REFUND"))
                .andExpect(jsonPath("$.items[0].bizId").value((int) runId))
                .andExpect(jsonPath("$.items[1].changeType").value("FREEZE"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/agent-runs/{runId}", sessionId, runId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/agent-runs", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(agentBody(model.modelCode(), "Invalid max", "maxsteps-invalid-" + UUID.randomUUID(), 0)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("maxSteps"));
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/agent-runs", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(agentBody(model.modelCode(), "Invalid max", "maxsteps-invalid2-" + UUID.randomUUID(), 11)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertThat(count("select count(*) from rh_assistant_run where session_id = ?", sessionId)).isEqualTo(1);
        assertThat(count("select count(*) from rh_assistant_message where session_id = ?", sessionId)).isEqualTo(1);
        assertThat(scriptedTextProviderClient.callsFor(model.modelCode())).hasSize(2);
    }

    @Test
    void retryableProviderFailuresRetryWhileNonRetryableFailuresStopImmediately() throws Exception {
        TestActor actor = createActor("agent-retry", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "5.0000");
        long sessionId = createSession(actor.caller(), "Agent retry session");
        scriptedTextProviderClient.script(
                model.modelCode(),
                retryableFailure("Temporary provider failure."),
                retryableFailure("Temporary provider failure."),
                finalReply("Recovered", "Recover"));
        MvcResult created = startAgent(actor.caller(), sessionId,
                agentBody(model.modelCode(), "Try twice", "retry-" + UUID.randomUUID()));
        String createdBody = created.getResponse().getContentAsString();
        assertThat(readString(createdBody, "$.status")).isEqualTo("SUCCEEDED");
        assertThat(readString(createdBody, "$.assistantMessage.content")).isEqualTo("Recovered");
        assertThat(scriptedTextProviderClient.callsFor(model.modelCode())).hasSize(3);
        assertAccount(actor, "95.0000", "0.0000");

        long secondSessionId = createSession(actor.caller(), "Agent retry exhausted session");
        scriptedTextProviderClient.script(
                model.modelCode(),
                retryableFailure("Temporary provider failure."),
                retryableFailure("Temporary provider failure."),
                retryableFailure("Temporary provider failure."));
        MvcResult exhausted = startAgent(actor.caller(), secondSessionId,
                agentBody(model.modelCode(), "Always failing", "retry-exhausted-" + UUID.randomUUID()));
        String exhaustedBody = exhausted.getResponse().getContentAsString();
        assertThat(readString(exhaustedBody, "$.status")).isEqualTo("FAILED");
        assertThat(readString(exhaustedBody, "$.billingStatus")).isEqualTo("REFUNDED");
        assertThat(readString(exhaustedBody, "$.errorCode")).isEqualTo("PROVIDER_REQUEST_FAILED");
        assertThat(readString(exhaustedBody, "$.errorMessage")).isEqualTo("Temporary provider failure.");
        assertThat((Object) JsonPath.read(exhaustedBody, "$.assistantMessage")).isNull();
        assertThat(scriptedTextProviderClient.callsFor(model.modelCode())).hasSize(6);
        assertThat(count("select count(*) from rh_assistant_message where session_id = ? and role = 'ASSISTANT'",
                secondSessionId)).isZero();
        assertAccount(actor, "95.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                .andExpect(jsonPath("$.total").value(4));

        ModelDefinition permanentModel = createModel("TEXT", TEXT_PROTOCOL, "5.0000");
        long thirdSessionId = createSession(actor.caller(), "Agent non retryable session");
        scriptedTextProviderClient.script(
                permanentModel.modelCode(),
                new TextProviderException("PROVIDER_REQUEST_FAILED", "Permanent provider failure.", false),
                finalReply("Must not be used", "Unused"));
        MvcResult permanent = startAgent(actor.caller(), thirdSessionId,
                agentBody(permanentModel.modelCode(), "Do not retry", "permanent-" + UUID.randomUUID()));
        String permanentBody = permanent.getResponse().getContentAsString();
        assertThat(readString(permanentBody, "$.status")).isEqualTo("FAILED");
        assertThat(readString(permanentBody, "$.errorCode")).isEqualTo("PROVIDER_REQUEST_FAILED");
        assertThat(readString(permanentBody, "$.errorMessage")).isEqualTo("Permanent provider failure.");
        assertThat(scriptedTextProviderClient.callsFor(permanentModel.modelCode())).hasSize(1);
        assertAccount(actor, "95.0000", "0.0000");
    }

    @Test
    void invalidPlanIsRetriedWithinLimitAndFailsWhenExhausted() throws Exception {
        TestActor actor = createActor("agent-invalid-plan", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "5.0000");
        long sessionId = createSession(actor.caller(), "Agent invalid plan session");
        scriptedTextProviderClient.script(
                model.modelCode(),
                "not json at all",
                finalReply("Valid after retry", "Answer"));
        MvcResult created = startAgent(actor.caller(), sessionId,
                agentBody(model.modelCode(), "Retry parse", "parse-retry-" + UUID.randomUUID()));
        String createdBody = created.getResponse().getContentAsString();
        assertThat(readString(createdBody, "$.status")).isEqualTo("SUCCEEDED");
        assertThat(readLong(createdBody, "$.iterationCount")).isEqualTo(1L);
        assertThat(readString(createdBody, "$.assistantMessage.content")).isEqualTo("Valid after retry");
        assertThat(scriptedTextProviderClient.callsFor(model.modelCode())).hasSize(2);

        ModelDefinition exhaustedModel = createModel("TEXT", TEXT_PROTOCOL, "5.0000");
        long secondSessionId = createSession(actor.caller(), "Agent invalid plan exhausted session");
        scriptedTextProviderClient.script(
                exhaustedModel.modelCode(), "bad one", "bad two", "bad three", finalReply("Unused", "Unused"));
        MvcResult exhausted = startAgent(actor.caller(), secondSessionId,
                agentBody(exhaustedModel.modelCode(), "Never valid", "parse-exhausted-" + UUID.randomUUID()));
        String exhaustedBody = exhausted.getResponse().getContentAsString();
        assertThat(readString(exhaustedBody, "$.status")).isEqualTo("FAILED");
        assertThat(readString(exhaustedBody, "$.billingStatus")).isEqualTo("REFUNDED");
        assertThat(readString(exhaustedBody, "$.errorCode")).isEqualTo("ASSISTANT_AGENT_INVALID_PLAN");
        assertThat(readString(exhaustedBody, "$.errorMessage"))
                .isEqualTo("The planning model did not return a valid JSON plan.");
        assertThat((Object) JsonPath.read(exhaustedBody, "$.assistantMessage")).isNull();
        assertThat(scriptedTextProviderClient.callsFor(exhaustedModel.modelCode())).hasSize(3);
        assertAccount(actor, "95.0000", "0.0000");
    }

    @Test
    void idempotentReplayReturnsOriginalAgentRunWithoutExtraChargeOrProviderCall() throws Exception {
        TestActor actor = createActor("agent-replay", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "10.0000");
        long sessionId = createSession(actor.caller(), "Agent replay session");
        String body = agentBody(model.modelCode(), "Repeatable request", "agent-replay-" + UUID.randomUUID());
        scriptedTextProviderClient.script(model.modelCode(), finalReply("Hello once", "Answer"));
        MvcResult first = startAgent(actor.caller(), sessionId, body);
        String firstBody = first.getResponse().getContentAsString();
        long runId = readLong(firstBody, "$.id");
        long assistantMessageId = readLong(firstBody, "$.assistantMessage.id");
        String location = first.getResponse().getHeader("Location");
        MvcResult replay = startAgent(actor.caller(), sessionId, body);
        String replayBody = replay.getResponse().getContentAsString();
        assertThat(replay.getResponse().getHeader("Location")).isEqualTo(location);
        assertThat(readLong(replayBody, "$.id")).isEqualTo(runId);
        assertThat(readLong(replayBody, "$.assistantMessage.id")).isEqualTo(assistantMessageId);
        assertThat(readString(replayBody, "$.status")).isEqualTo("SUCCEEDED");
        assertThat(replayBody).isEqualTo(firstBody);
        assertThat(scriptedTextProviderClient.callsFor(model.modelCode())).hasSize(1);
        assertThat(count("select count(*) from rh_assistant_message where session_id = ?", sessionId)).isEqualTo(2);
        assertThat(count("select count(*) from rh_assistant_run where session_id = ?", sessionId)).isEqualTo(1);
        assertAccount(actor, "90.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));
    }

    @Test
    void clientRequestIdConflictsRejectDifferentRequestsAndExistingMessagesOrRuns() throws Exception {
        TestActor actor = createActor("agent-conflict", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition firstModel = createModel("TEXT", TEXT_PROTOCOL, "10.0000");
        ModelDefinition secondModel = createModel("TEXT", TEXT_PROTOCOL, "20.0000");
        long firstSessionId = createSession(actor.caller(), "Agent conflict session");
        long secondSessionId = createSession(actor.caller(), "Agent conflict other session");
        String key = "agent-conflict-" + UUID.randomUUID();
        scriptedTextProviderClient.script(firstModel.modelCode(), finalReply("Original answer", "Answer"));
        MvcResult created = startAgent(actor.caller(), firstSessionId,
                agentBody(firstModel.modelCode(), "Original content", key));
        long runId = readLong(created.getResponse().getContentAsString(), "$.id");

        assertAgentConflict(firstSessionId, actor.caller(),
                agentBody(firstModel.modelCode(), "Different content", key));
        assertAgentConflict(firstSessionId, actor.caller(),
                agentBody(secondModel.modelCode(), "Original content", key));
        assertAgentConflict(secondSessionId, actor.caller(),
                agentBody(firstModel.modelCode(), "Original content", key));
        assertAgentConflict(firstSessionId, actor.caller(),
                agentBody(firstModel.modelCode(), "Original content", key, 4));

        String ordinaryKey = "agent-ordinary-" + UUID.randomUUID();
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/messages", firstSessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Ordinary message\",\"clientRequestId\":\"" + ordinaryKey + "\"}"))
                .andExpect(status().isCreated());
        assertAgentConflict(firstSessionId, actor.caller(),
                agentBody(firstModel.modelCode(), "Ordinary message", ordinaryKey));

        ModelDefinition completionModel = createModel("TEXT", TEXT_PROTOCOL, "1.0000");
        scriptedTextProviderClient.script(completionModel.modelCode(), finalReply("Completion reply", "Answer"));
        String completionKey = "agent-completion-" + UUID.randomUUID();
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/completions", firstSessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(completionBody(completionModel.modelCode(), "Completion content", completionKey)))
                .andExpect(status().isCreated());
        assertAgentConflict(firstSessionId, actor.caller(),
                agentBody(completionModel.modelCode(), "Completion content", completionKey));

        assertThat(scriptedTextProviderClient.callsFor(firstModel.modelCode())).hasSize(1);
        assertThat(scriptedTextProviderClient.callsFor(secondModel.modelCode())).isEmpty();
        assertThat(scriptedTextProviderClient.callsFor(completionModel.modelCode())).hasSize(1);
        assertThat(count("select count(*) from rh_assistant_message where session_id = ?", firstSessionId)).isEqualTo(5);
        assertThat(count("select count(*) from rh_assistant_run where session_id = ?", firstSessionId)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject(
                "select kind from rh_assistant_run where id = ?", String.class, runId)).isEqualTo("AGENT");
        assertAccount(actor, "89.0000", "0.0000");
    }

    @Test
    void unknownOrInvalidToolCallsAreRecordedFailedAndFedBackToThePlanner() throws Exception {
        TestActor actor = createActor("agent-tool-errors", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "5.0000");
        long sessionId = createSession(actor.caller(), "Agent tool errors session");
        scriptedTextProviderClient.script(
                model.modelCode(),
                toolReply("erase_everything", "{}", "Try unknown tool"),
                toolReply("remember", "{\"content\":123}", "Try invalid remember"),
                toolReply("generate_image", "{\"modelCode\":\"x\",\"prompt\":\"p\"}", "Missing size"),
                finalReply("Done with feedback", "Finish"));
        MvcResult created = startAgent(actor.caller(), sessionId,
                agentBody(model.modelCode(), "Try tools", "tool-errors-" + UUID.randomUUID()));
        String createdBody = created.getResponse().getContentAsString();
        assertThat(readString(createdBody, "$.status")).isEqualTo("SUCCEEDED");
        assertThat(readLong(createdBody, "$.iterationCount")).isEqualTo(4L);
        assertThat((List<?>) JsonPath.read(createdBody, "$.toolCalls")).hasSize(3);
        assertThat(readString(createdBody, "$.toolCalls[0].toolName")).isEqualTo("erase_everything");
        assertThat(readString(createdBody, "$.toolCalls[0].status")).isEqualTo("FAILED");
        assertThat(readString(createdBody, "$.toolCalls[0].errorCode")).isEqualTo("ASSISTANT_AGENT_UNKNOWN_TOOL");
        assertThat(readString(createdBody, "$.toolCalls[0].errorMessage")).contains("Unknown tool");
        assertThat((Boolean) JsonPath.read(createdBody, "$.toolCalls[0].requiresApproval")).isFalse();
        assertThat((Object) JsonPath.read(createdBody, "$.toolCalls[0].result")).isNull();
        assertThat(readString(createdBody, "$.toolCalls[1].status")).isEqualTo("FAILED");
        assertThat(readString(createdBody, "$.toolCalls[1].errorCode"))
                .isEqualTo("ASSISTANT_AGENT_INVALID_TOOL_ARGUMENTS");
        assertThat(readString(createdBody, "$.toolCalls[1].errorMessage")).contains("content");
        assertThat(readString(createdBody, "$.toolCalls[2].status")).isEqualTo("FAILED");
        assertThat(readString(createdBody, "$.toolCalls[2].errorCode"))
                .isEqualTo("ASSISTANT_AGENT_INVALID_TOOL_ARGUMENTS");
        assertThat(readString(createdBody, "$.toolCalls[2].errorMessage")).contains("size");
        assertThat((Boolean) JsonPath.read(createdBody, "$.toolCalls[2].requiresApproval")).isTrue();
        assertThat((Object) JsonPath.read(createdBody, "$.pendingApproval")).isNull();
        assertThat(readString(createdBody, "$.assistantMessage.content")).isEqualTo("Done with feedback");
        assertThat(scriptedTextProviderClient.callsFor(model.modelCode())).hasSize(4);
        List<TextProviderMessage> lastPrompt = scriptedTextProviderClient
                .callsFor(model.modelCode()).get(3).request().messages();
        assertThat(lastPrompt).anySatisfy(message ->
                assertThat(message.content()).contains("ASSISTANT_AGENT_UNKNOWN_TOOL"));
        assertThat(lastPrompt).anySatisfy(message ->
                assertThat(message.content()).contains("ASSISTANT_AGENT_INVALID_TOOL_ARGUMENTS"));
        assertThat(count("select count(*) from rh_assistant_memory where owner_user_id = ?", actor.userId()))
                .isZero();
        assertThat(count("select count(*) from rh_image_generation_task where owner_user_id = ?", actor.userId()))
                .isZero();
        mockMvc.perform(get(API_PATH + "/assistant/approvals?page=0&size=20").with(actor.caller()))
                .andExpect(jsonPath("$.total").value(0));
        assertAccount(actor, "95.0000", "0.0000");
    }

    @Test
    void waitingApprovalRunCanBeCancelledAndRecoveryIgnoresIt() throws Exception {
        TestActor actor = createActor("agent-waiting-cancel", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition agentModel = createModel("TEXT", TEXT_PROTOCOL, "25.0000");
        ModelDefinition imageModel = createModel("IMAGE", "test-image", "3.0000");
        long sessionId = createSession(actor.caller(), "Agent waiting cancel session");
        String imageArguments = "{\"modelCode\":\"" + imageModel.modelCode()
                + "\",\"prompt\":\"A lighthouse\",\"size\":\"1024x1024\"}";
        scriptedTextProviderClient.script(
                agentModel.modelCode(),
                toolReply("generate_image", imageArguments, "Generate image"));
        MvcResult created = startAgent(actor.caller(), sessionId,
                agentBody(agentModel.modelCode(), "Wait for me", "waiting-" + UUID.randomUUID()));
        String createdBody = created.getResponse().getContentAsString();
        long runId = readLong(createdBody, "$.id");
        long callId = readLong(createdBody, "$.toolCalls[0].id");
        assertThat(readString(createdBody, "$.status")).isEqualTo("WAITING_APPROVAL");
        assertThat(scriptedTextProviderClient.callsFor(agentModel.modelCode())).hasSize(1);
        assertAccount(actor, "75.0000", "25.0000");

        OffsetDateTime stale = OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(3600);
        assertThat(jdbcTemplate.update(
                "update rh_assistant_run set updated_at = ? where id = ?", stale, runId)).isEqualTo(1);
        assertThat(recoveryService.recoverRun(runId)).isFalse();
        recoveryService.recoverStuckRuns();
        assertThat(jdbcTemplate.queryForObject(
                "select concat(status, '/', billing_status) from rh_assistant_run where id = ?",
                String.class, runId)).isEqualTo("WAITING_APPROVAL/FROZEN");
        assertAccount(actor, "75.0000", "25.0000");
        assertThat(scriptedTextProviderClient.callsFor(agentModel.modelCode())).hasSize(1);

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/cancel", sessionId, runId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.errorCode").value("ASSISTANT_RUN_CANCELLED"));
        assertAccount(actor, "100.0000", "0.0000");
        assertThat(jdbcTemplate.queryForObject(
                "select status from rh_assistant_tool_call where id = ?", String.class, callId))
                .isEqualTo("CANCELLED");
        mockMvc.perform(get(API_PATH + "/assistant/approvals?page=0&size=20").with(actor.caller()))
                .andExpect(jsonPath("$.total").value(0));
        MvcResult runView = mockMvc.perform(
                        get(API_PATH + "/assistant/sessions/{sessionId}/agent-runs/{runId}", sessionId, runId)
                                .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.toolCalls[0].status").value("CANCELLED"))
                .andReturn();
        assertThat((Object) JsonPath.read(
                runView.getResponse().getContentAsString(), "$.pendingApproval")).isNull();
        mockMvc.perform(post(API_PATH + "/assistant/approvals/{toolCallId}/approve", callId).with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_APPROVAL_ALREADY_DECIDED"));
        mockMvc.perform(post(API_PATH + "/assistant/approvals/{toolCallId}/reject", callId).with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_APPROVAL_ALREADY_DECIDED"));
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/cancel", sessionId, runId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertThat(scriptedTextProviderClient.callsFor(agentModel.modelCode())).hasSize(1);
        assertThat(count("select count(*) from rh_image_generation_task where owner_user_id = ?", actor.userId()))
                .isZero();
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].changeType").value("REFUND"))
                .andExpect(jsonPath("$.items[1].changeType").value("FREEZE"));
    }

    @Test
    void cancellingRunningAgentRunRefundsAndLateResultDoesNotSettleOrWriteMessage() throws Exception {
        TestActor actor = createActor("agent-running-cancel", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", BLOCKING_PROTOCOL, "25.0000");
        long sessionId = createSession(actor.caller(), "Agent running cancel session");
        LocalPrincipal principal = principal(actor);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            blockingAgentTextProviderClient.arm();
            Future<AgentRunView> future = executor.submit(() -> assistantAgentService.start(
                    sessionId, model.modelCode(), "Long running question", "blocking-" + UUID.randomUUID(),
                    null, principal));
            assertThat(blockingAgentTextProviderClient.awaitEntered()).isTrue();
            Long runId = jdbcTemplate.queryForObject(
                    "select coalesce(max(id), 0) from rh_assistant_run where session_id = ?",
                    Long.class, sessionId);
            assertThat(runId).isNotNull();
            assertAccount(actor, "75.0000", "25.0000");
            mockMvc.perform(post(
                            API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/cancel", sessionId, runId)
                            .with(actor.caller()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"));
            assertAccount(actor, "100.0000", "0.0000");
            blockingAgentTextProviderClient.release();
            AgentRunView late = future.get(10, TimeUnit.SECONDS);
            assertThat(late.id()).isEqualTo(runId);
            assertThat(late.status()).isEqualTo("CANCELLED");
            assertThat(late.billingStatus()).isEqualTo("REFUNDED");
            assertThat(late.assistantMessage()).isNull();
            assertAccount(actor, "100.0000", "0.0000");
            assertThat(count("select count(*) from rh_assistant_message where session_id = ?", sessionId))
                    .isEqualTo(1);
            assertThat(count(
                    "select count(*) from rh_assistant_message where session_id = ? and role = 'ASSISTANT'",
                    sessionId)).isZero();
            mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                    .andExpect(jsonPath("$.total").value(2))
                    .andExpect(jsonPath("$.items[0].changeType").value("REFUND"))
                    .andExpect(jsonPath("$.items[1].changeType").value("FREEZE"));
            assertThat(blockingAgentTextProviderClient.callCount()).isEqualTo(1);
        } finally {
            blockingAgentTextProviderClient.release();
            executor.shutdownNow();
        }
    }

    @Test
    void approvalPermissionsAndConcurrentDecisionsExecuteToolOnce() throws Exception {
        TestActor owner = createActor("agent-approval-owner", "assistant:read", "assistant:write", "billing:read");
        fundAccount(owner, "100.0000");
        ModelDefinition agentModel = createModel("TEXT", TEXT_PROTOCOL, "5.0000");
        ModelDefinition imageModel = createModel("IMAGE", "test-image", "3.0000");
        long sessionId = createSession(owner.caller(), "Agent approval permission session");
        String imageArguments = "{\"modelCode\":\"" + imageModel.modelCode()
                + "\",\"prompt\":\"A lighthouse\",\"size\":\"1024x1024\"}";
        scriptedTextProviderClient.script(
                agentModel.modelCode(),
                toolReply("generate_image", imageArguments, "Generate image"),
                finalReply("Approved and submitted.", "Report"));
        MvcResult created = startAgent(owner.caller(), sessionId,
                agentBody(agentModel.modelCode(), "Draw it", "approval-race-" + UUID.randomUUID()));
        long callId = readLong(created.getResponse().getContentAsString(), "$.toolCalls[0].id");
        TestActor intruder = createActor("agent-approval-intruder", "assistant:read", "assistant:write");
        TestActor reader = createActor("agent-approval-reader", "assistant:read");

        mockMvc.perform(post(API_PATH + "/assistant/approvals/{toolCallId}/approve", callId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(API_PATH + "/assistant/approvals/{toolCallId}/approve", callId).with(reader.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(post(API_PATH + "/assistant/approvals/{toolCallId}/approve", callId)
                        .with(intruder.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSISTANT_APPROVAL_ACCESS_DENIED"));
        mockMvc.perform(post(API_PATH + "/assistant/approvals/{toolCallId}/reject", callId)
                        .with(intruder.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSISTANT_APPROVAL_ACCESS_DENIED"));
        long missingCallId = jdbcTemplate.queryForObject(
                "select coalesce(max(id), 0) from rh_assistant_tool_call", Long.class) + 100000L;
        mockMvc.perform(post(API_PATH + "/assistant/approvals/{toolCallId}/approve", missingCallId)
                        .with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_TOOL_CALL_NOT_FOUND"));

        LocalPrincipal ownerPrincipal = principal(owner);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<AgentRunView>> futures = new ArrayList<>();
        try {
            for (int index = 0; index < 2; index++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return assistantAgentService.approve(callId, ownerPrincipal);
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            int successes = 0;
            int conflicts = 0;
            for (Future<AgentRunView> future : futures) {
                try {
                    AgentRunView run = future.get(15, TimeUnit.SECONDS);
                    assertThat(run.status()).isEqualTo("SUCCEEDED");
                    successes++;
                } catch (ExecutionException exception) {
                    assertThat(exception.getCause()).isInstanceOf(ConflictException.class);
                    assertThat(((ConflictException) exception.getCause()).code())
                            .isEqualTo("ASSISTANT_APPROVAL_ALREADY_DECIDED");
                    conflicts++;
                }
            }
            assertThat(successes).isEqualTo(1);
            assertThat(conflicts).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
        assertThat(scriptedTextProviderClient.callsFor(agentModel.modelCode())).hasSize(2);
        assertThat(count("select count(*) from rh_image_generation_task where owner_user_id = ?", owner.userId()))
                .isEqualTo(1);
        assertAccount(owner, "92.0000", "3.0000");
        mockMvc.perform(get(API_PATH + "/assistant/approvals?page=0&size=20").with(owner.caller()))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void approvingAToolCanPauseAgainAtAnotherApprovalBeforeFinalizing() throws Exception {
        TestActor actor = createActor("agent-multi-approval", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition agentModel = createModel("TEXT", TEXT_PROTOCOL, "5.0000");
        ModelDefinition imageModel = createModel("IMAGE", "test-image", "3.0000");
        long sessionId = createSession(actor.caller(), "Agent multi approval session");
        String imageArguments = "{\"modelCode\":\"" + imageModel.modelCode()
                + "\",\"prompt\":\"A lighthouse\",\"size\":\"1024x1024\"}";
        scriptedTextProviderClient.script(
                agentModel.modelCode(),
                toolReply("generate_image", imageArguments, "First image"),
                toolReply("generate_image", imageArguments, "Second image"),
                finalReply("Both images submitted.", "Done"));
        MvcResult created = startAgent(actor.caller(), sessionId,
                agentBody(agentModel.modelCode(), "Make two images", "multi-approval-" + UUID.randomUUID()));
        String createdBody = created.getResponse().getContentAsString();
        long firstCallId = readLong(createdBody, "$.toolCalls[0].id");
        MvcResult firstApproved = mockMvc.perform(
                        post(API_PATH + "/assistant/approvals/{toolCallId}/approve", firstCallId)
                                .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITING_APPROVAL"))
                .andExpect(jsonPath("$.iterationCount").value(2))
                .andExpect(jsonPath("$.toolCalls.length()").value(2))
                .andExpect(jsonPath("$.toolCalls[0].status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.toolCalls[1].status").value("PENDING_APPROVAL"))
                .andReturn();
        String firstApprovedBody = firstApproved.getResponse().getContentAsString();
        assertThat((Object) JsonPath.read(firstApprovedBody, "$.assistantMessage")).isNull();
        long secondCallId = readLong(firstApprovedBody, "$.toolCalls[1].id");
        assertThat(readLong(firstApprovedBody, "$.pendingApproval.id")).isEqualTo(secondCallId);
        assertThat(scriptedTextProviderClient.callsFor(agentModel.modelCode())).hasSize(2);
        assertAccount(actor, "92.0000", "8.0000");
        mockMvc.perform(post(API_PATH + "/assistant/approvals/{toolCallId}/approve", secondCallId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                .andExpect(jsonPath("$.assistantMessage.content").value("Both images submitted."))
                .andExpect(jsonPath("$.toolCalls[1].status").value("SUCCEEDED"));
        assertThat(scriptedTextProviderClient.callsFor(agentModel.modelCode())).hasSize(3);
        assertThat(count("select count(*) from rh_image_generation_task where owner_user_id = ?", actor.userId()))
                .isEqualTo(2);
        assertAccount(actor, "89.0000", "6.0000");
        mockMvc.perform(get(API_PATH + "/assistant/approvals?page=0&size=20").with(actor.caller()))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void managerCanApproveAnOwnersPendingToolCall() throws Exception {
        TestActor owner = createActor("agent-mgt-approve", "assistant:read", "assistant:write", "billing:read");
        fundAccount(owner, "100.0000");
        TestActor mgt = createMgt("assistant:read", "assistant:write");
        ModelDefinition agentModel = createModel("TEXT", TEXT_PROTOCOL, "5.0000");
        ModelDefinition imageModel = createModel("IMAGE", "test-image", "3.0000");
        long sessionId = createSession(owner.caller(), "Agent mgt approve session");
        String imageArguments = "{\"modelCode\":\"" + imageModel.modelCode()
                + "\",\"prompt\":\"A lighthouse\",\"size\":\"1024x1024\"}";
        scriptedTextProviderClient.script(
                agentModel.modelCode(),
                toolReply("generate_image", imageArguments, "Generate image"),
                finalReply("Mgt approved.", "Report"));
        MvcResult created = startAgent(owner.caller(), sessionId,
                agentBody(agentModel.modelCode(), "Draw it", "mgt-approve-" + UUID.randomUUID()));
        String createdBody = created.getResponse().getContentAsString();
        long runId = readLong(createdBody, "$.id");
        long callId = readLong(createdBody, "$.toolCalls[0].id");
        mockMvc.perform(post(API_PATH + "/assistant/approvals/{toolCallId}/approve", callId)
                        .with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) runId))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.ownerUserId").value((int) owner.userId()))
                .andExpect(jsonPath("$.toolCalls[0].decidedByUserId").value((int) mgt.userId()))
                .andExpect(jsonPath("$.toolCalls[0].ownerUserId").value((int) owner.userId()));
        assertThat(count("select count(*) from rh_image_generation_task where owner_user_id = ?", owner.userId()))
                .isEqualTo(1);
        assertThat(count("select count(*) from rh_image_generation_task where owner_user_id = ?", mgt.userId()))
                .isZero();
        assertAccount(owner, "92.0000", "3.0000");
    }

    @Test
    void systemPromptInjectsOnlyRecentMemoriesWithinCountAndCharacterLimits() throws Exception {
        TestActor actor = createActor("agent-memory-cap", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "10.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "1.0000");
        long sessionId = createSession(actor.caller(), "Agent memory cap session");
        for (int index = 1; index <= 12; index++) {
            mockMvc.perform(post(API_PATH + "/assistant/memories").with(actor.caller())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"content\":\"memory-token-"
                                    + String.format(Locale.ROOT, "%02d", index) + "\"}"))
                    .andExpect(status().isCreated());
        }
        scriptedTextProviderClient.script(model.modelCode(), finalReply("Done", "Answer"));
        startAgent(actor.caller(), sessionId,
                agentBody(model.modelCode(), "Read memories", "memory-cap-" + UUID.randomUUID()));
        String systemPrompt = scriptedTextProviderClient.callsFor(model.modelCode()).getFirst()
                .request().messages().getFirst().content();
        assertThat(systemPrompt)
                .contains("memory-token-12")
                .contains("memory-token-03")
                .doesNotContain("memory-token-02")
                .doesNotContain("memory-token-01");
        assertThat(systemPrompt.split("memory-token-", -1).length - 1).isEqualTo(10);

        TestActor charActor = createActor("agent-memory-chars", "assistant:read", "assistant:write", "billing:read");
        fundAccount(charActor, "10.0000");
        ModelDefinition charModel = createModel("TEXT", TEXT_PROTOCOL, "1.0000");
        long charSessionId = createSession(charActor.caller(), "Agent memory chars session");
        for (int index = 1; index <= 3; index++) {
            String content = "long-token-" + index + "-" + "a".repeat(1900);
            mockMvc.perform(post(API_PATH + "/assistant/memories").with(charActor.caller())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(java.util.Map.of("content", content))))
                    .andExpect(status().isCreated());
        }
        scriptedTextProviderClient.script(charModel.modelCode(), finalReply("Done", "Answer"));
        startAgent(charActor.caller(), charSessionId,
                agentBody(charModel.modelCode(), "Read long memories", "memory-chars-" + UUID.randomUUID()));
        String charSystemPrompt = scriptedTextProviderClient.callsFor(charModel.modelCode()).getFirst()
                .request().messages().getFirst().content();
        assertThat(charSystemPrompt)
                .contains("long-token-3-")
                .contains("long-token-2-")
                .doesNotContain("long-token-1-");
    }

    @Test
    void agentPermissionsOwnershipListingAndValidationAreEnforced() throws Exception {
        TestActor owner = createActor("agent-access-owner", "assistant:read", "assistant:write", "billing:read");
        TestActor other = createActor("agent-access-other", "assistant:read", "assistant:write");
        TestActor reader = createActor("agent-access-reader", "assistant:read");
        TestActor writer = createActor("agent-access-writer", "assistant:write");
        TestActor mgt = createMgt("assistant:read", "assistant:write");
        fundAccount(owner, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "5.0000");
        long sessionId = createSession(owner.caller(), "Agent access session");
        scriptedTextProviderClient.script(model.modelCode(), finalReply("Hello owner", "Answer"));
        MvcResult created = startAgent(owner.caller(), sessionId,
                agentBody(model.modelCode(), "Owner question", "owner-agent-" + UUID.randomUUID()));
        long runId = readLong(created.getResponse().getContentAsString(), "$.id");
        String otherBody = agentBody(model.modelCode(), "Intruder question", "intruder-agent-" + UUID.randomUUID());

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/agent-runs", sessionId)
                        .contentType(MediaType.APPLICATION_JSON).content(otherBody))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/agent-runs/{runId}", sessionId, runId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/agent-runs", sessionId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/agent-runs", sessionId)
                        .with(reader.caller()).contentType(MediaType.APPLICATION_JSON).content(otherBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/agent-runs/{runId}", sessionId, runId)
                        .with(writer.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/agent-runs", sessionId)
                        .with(other.caller()).contentType(MediaType.APPLICATION_JSON).content(otherBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_ACCESS_DENIED"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/agent-runs/{runId}", sessionId, runId)
                        .with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_ACCESS_DENIED"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/agent-runs", sessionId)
                        .with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_ACCESS_DENIED"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/agent-runs", sessionId)
                        .with(writer.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/agent-runs/{runId}", sessionId, runId)
                        .with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/agent-runs", sessionId)
                        .with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/agent-runs?page=0&size=1", sessionId)
                        .with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.total").value(1));

        long missingSessionId = jdbcTemplate.queryForObject(
                "select coalesce(max(id), 0) from rh_assistant_session", Long.class) + 100000L;
        long missingRunId = jdbcTemplate.queryForObject(
                "select coalesce(max(id), 0) from rh_assistant_run", Long.class) + 100000L;
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/agent-runs", missingSessionId)
                        .with(owner.caller()).contentType(MediaType.APPLICATION_JSON)
                        .content(agentBody(model.modelCode(), "Missing", "missing-session-" + UUID.randomUUID())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/agent-runs/{runId}", sessionId, missingRunId)
                        .with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_RUN_NOT_FOUND"));
        long otherSessionId = createSession(owner.caller(), "Agent access other session");
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/agent-runs/{runId}", otherSessionId, runId)
                        .with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_RUN_NOT_FOUND"));

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/agent-runs?page=-1&size=20", sessionId)
                        .with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/agent-runs?page=0&size=0", sessionId)
                        .with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/agent-runs?page=0&size=101", sessionId)
                        .with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/agent-runs", sessionId)
                        .with(owner.caller()).contentType(MediaType.APPLICATION_JSON)
                        .content(agentBody("   ", "Blank model", "blank-model-" + UUID.randomUUID())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("modelCode"));
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/agent-runs", sessionId)
                        .with(owner.caller()).contentType(MediaType.APPLICATION_JSON)
                        .content(agentBody(model.modelCode(), "   ", "blank-content-" + UUID.randomUUID())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("content"));

        ModelDefinition completionModel = createModel("TEXT", TEXT_PROTOCOL, "1.0000");
        scriptedTextProviderClient.script(completionModel.modelCode(), finalReply("Completion", "Answer"));
        MvcResult completion = mockMvc.perform(
                        post(API_PATH + "/assistant/sessions/{sessionId}/completions", sessionId)
                                .with(owner.caller())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(completionBody(
                                        completionModel.modelCode(), "Completion content", "comp-" + UUID.randomUUID())))
                .andExpect(status().isCreated())
                .andReturn();
        long completionRunId = readLong(completion.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/agent-runs/{runId}",
                        sessionId, completionRunId).with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_RUN_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/agent-runs", sessionId)
                        .with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        assertThat(scriptedTextProviderClient.callsFor(model.modelCode())).hasSize(1);
        assertThat(scriptedTextProviderClient.callsFor(completionModel.modelCode())).hasSize(1);
        assertAccount(owner, "94.0000", "0.0000");
        assertThat(count("select count(*) from rh_assistant_run where session_id = ?", sessionId)).isEqualTo(2);
        assertThat(count("select count(*) from rh_assistant_message where session_id = ?", sessionId)).isEqualTo(4);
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

    private void assertAgentConflict(long sessionId, RequestPostProcessor caller, String body) throws Exception {
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/agent-runs", sessionId)
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_AGENT_IDEMPOTENCY_CONFLICT"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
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

    private TestActor createMgt(String... permissions) throws Exception {
        RequestPostProcessor caller = auth("mgt-subject", permissions);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        long userId = readLong(me.getResponse().getContentAsString(), "$.id");
        return new TestActor("mgt-subject", userId, caller);
    }

    private LocalPrincipal principal(TestActor actor) {
        return new LocalPrincipal(
                actor.userId(),
                TestAuth.ISSUER,
                actor.subject(),
                actor.subject(),
                null,
                Set.of("USER"),
                Set.of("assistant:read", "assistant:write"));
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

    private void assertAccount(TestActor actor, String available, String frozen) throws Exception {
        MvcResult result = mockMvc.perform(get(API_PATH + "/billing/account").with(actor.caller()))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        assertThat(readDecimal(body, "$.availableBalance")).isEqualByComparingTo(available);
        assertThat(readDecimal(body, "$.frozenBalance")).isEqualByComparingTo(frozen);
    }

    private int count(String sql, Object... args) {
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, args);
        assertThat(count).isNotNull();
        return count;
    }

    private ModelDefinition createModel(String capability, String protocol, String unitCost) {
        Instant now = Instant.now();
        String suffix = UUID.randomUUID().toString().replace("-", "");
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix,
                "Agent test provider",
                protocol,
                "http://provider.invalid",
                null,
                true,
                now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "model-" + suffix,
                "Agent test model",
                capability,
                new BigDecimal(unitCost),
                true,
                now));
        return new ModelDefinition(model.getModelCode());
    }

    private static TextProviderException retryableFailure(String message) {
        return new TextProviderException("PROVIDER_REQUEST_FAILED", message, true);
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

    private String agentBody(String modelCode, String content, String clientRequestId) throws Exception {
        return agentBody(modelCode, content, clientRequestId, null);
    }

    private String agentBody(String modelCode, String content, String clientRequestId, Integer maxSteps)
            throws Exception {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("modelCode", modelCode);
        body.put("content", content);
        body.put("clientRequestId", clientRequestId);
        if (maxSteps != null) {
            body.put("maxSteps", maxSteps);
        }
        return objectMapper.writeValueAsString(body);
    }

    private static String completionBody(String modelCode, String content, String clientRequestId) {
        return "{\"modelCode\":\"" + modelCode + "\",\"content\":\"" + content
                + "\",\"clientRequestId\":\"" + clientRequestId + "\"}";
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private static String readString(String body, String path) {
        return JsonPath.read(body, path).toString();
    }

    private static BigDecimal readDecimal(String body, String path) {
        Object value = JsonPath.read(body, path);
        return new BigDecimal(value.toString());
    }

    private record TestActor(String subject, long userId, RequestPostProcessor caller) {
    }

    private record ModelDefinition(String modelCode) {
    }

    record RecordedCall(TextProviderRequest request, boolean transactionActive) {
    }

    @TestConfiguration
    static class TestTextProviderConfiguration {
        @Bean
        ScriptedTextProviderClient scriptedTextProviderClient() {
            return new ScriptedTextProviderClient();
        }

        @Bean
        BlockingAgentTextProviderClient blockingAgentTextProviderClient() {
            return new BlockingAgentTextProviderClient();
        }
    }

    static final class ScriptedTextProviderClient implements TextProviderClient {
        private final ConcurrentHashMap<String, Queue<Object>> scripts = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<String, List<RecordedCall>> calls = new ConcurrentHashMap<>();

        void script(String modelCode, Object... responses) {
            scripts.put(modelCode, new ConcurrentLinkedQueue<>(Arrays.asList(responses)));
        }

        List<RecordedCall> callsFor(String modelCode) {
            return List.copyOf(calls.getOrDefault(modelCode, List.of()));
        }

        @Override
        public String protocol() {
            return TEXT_PROTOCOL;
        }

        @Override
        public TextProviderResult complete(TextProviderRequest request) {
            calls.computeIfAbsent(request.modelCode(), key -> new CopyOnWriteArrayList<>())
                    .add(new RecordedCall(
                            request, TransactionSynchronizationManager.isActualTransactionActive()));
            Queue<Object> queue = scripts.get(request.modelCode());
            if (queue == null) {
                throw new IllegalStateException("No scripted responses for model " + request.modelCode());
            }
            Object next = queue.poll();
            if (next == null) {
                throw new IllegalStateException("Scripted responses exhausted for model " + request.modelCode());
            }
            if (next instanceof TextProviderException exception) {
                throw exception;
            }
            return new TextProviderResult(next.toString());
        }
    }

    static final class BlockingAgentTextProviderClient implements TextProviderClient {
        private final AtomicInteger callCount = new AtomicInteger();
        private volatile CountDownLatch entered = new CountDownLatch(1);
        private volatile CountDownLatch release = new CountDownLatch(1);

        void arm() {
            entered = new CountDownLatch(1);
            release = new CountDownLatch(1);
        }

        boolean awaitEntered() throws InterruptedException {
            return entered.await(5, TimeUnit.SECONDS);
        }

        void release() {
            release.countDown();
        }

        int callCount() {
            return callCount.get();
        }

        @Override
        public String protocol() {
            return BLOCKING_PROTOCOL;
        }

        @Override
        public TextProviderResult complete(TextProviderRequest request) {
            callCount.incrementAndGet();
            CountDownLatch currentEntered = entered;
            CountDownLatch currentRelease = release;
            currentEntered.countDown();
            try {
                if (!currentRelease.await(15, TimeUnit.SECONDS)) {
                    throw new TextProviderException(
                            "TEST_AGENT_BLOCK_TIMEOUT", "Blocking agent provider was not released.");
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new TextProviderException(
                        "TEST_AGENT_INTERRUPTED", "Blocking agent provider was interrupted.", exception);
            }
            return new TextProviderResult(
                    "{\"plan\":[\"Answer\"],\"type\":\"final\",\"content\":\"Late final\"}");
        }
    }
}
