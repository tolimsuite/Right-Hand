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
import com.righthand.assistant.service.AssistantCompletionService;
import com.righthand.assistant.service.AssistantRunView;
import com.righthand.assistant.service.AssistantService;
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
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(AssistantCompletionIntegrationTest.TestTextProviderConfiguration.class)
class AssistantCompletionIntegrationTest {
    private static final String TEXT_PROTOCOL = "test-text";
    private static final String FAILING_TEXT_PROTOCOL = "test-text-fail";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ModelProviderRepository providerRepository;

    @Autowired
    private AiModelRepository modelRepository;

    @Autowired
    private AssistantService assistantService;

    @Autowired
    private AssistantCompletionService completionService;

    @Autowired
    private RecordingTextProviderClient recordingTextProviderClient;

    @Autowired
    private FailingTextProviderClient failingTextProviderClient;

    @Test
    void completionSucceedsAndSettlesFixedCostWithMessagesAndLedger() throws Exception {
        TestActor actor = createActor("completion-success", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "25.0000", true, true);
        long sessionId = createSession(actor.caller(), "Completion session");
        String clientRequestId = "complete-" + UUID.randomUUID();
        String body = completionBody(model.modelCode(), "Hello model", clientRequestId);

        MvcResult created = mockMvc.perform(
                        post(API_PATH + "/assistant/sessions/{sessionId}/completions", sessionId)
                                .with(actor.caller())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.sessionId").value((int) sessionId))
                .andExpect(jsonPath("$.ownerUserId").value((int) actor.userId()))
                .andExpect(jsonPath("$.modelCode").value(model.modelCode()))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                .andExpect(jsonPath("$.userMessage.seq").value(1))
                .andExpect(jsonPath("$.userMessage.role").value("USER"))
                .andExpect(jsonPath("$.userMessage.content").value("Hello model"))
                .andExpect(jsonPath("$.userMessage.ownerUserId").value((int) actor.userId()))
                .andExpect(jsonPath("$.userMessage.clientRequestId").value(clientRequestId))
                .andExpect(jsonPath("$.assistantMessage.seq").value(2))
                .andExpect(jsonPath("$.assistantMessage.role").value("ASSISTANT"))
                .andExpect(jsonPath("$.assistantMessage.content").value("Echo Hello model"))
                .andExpect(jsonPath("$.assistantMessage.ownerUserId").value((int) actor.userId()))
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long runId = readLong(createdBody, "$.id");
        long userMessageId = readLong(createdBody, "$.userMessage.id");
        long assistantMessageId = readLong(createdBody, "$.assistantMessage.id");
        assertThat(URI.create(created.getResponse().getHeader("Location")).getPath())
                .isEqualTo(API_PATH + "/assistant/sessions/" + sessionId + "/runs/" + runId);
        assertThat(readDecimal(createdBody, "$.unitCost")).isEqualByComparingTo("25.0000");
        assertThat(readDecimal(createdBody, "$.actualCost")).isEqualByComparingTo("25.0000");
        assertThat((Object) JsonPath.read(createdBody, "$.errorCode")).isNull();
        assertThat((Object) JsonPath.read(createdBody, "$.errorMessage")).isNull();

        List<RecordedCall> calls = recordingTextProviderClient.callsFor(model.modelCode());
        assertThat(calls).hasSize(1);
        RecordedCall call = calls.getFirst();
        assertThat(call.transactionActive()).isFalse();
        assertThat(call.runStateAtCall()).isEqualTo("RUNNING/FROZEN");
        assertThat(call.request().modelCode()).isEqualTo(model.modelCode());
        assertThat(call.request().baseUrl()).isEqualTo("http://provider.invalid");
        assertThat(call.request().providerCode()).startsWith("provider-");
        assertThat(call.request().messages())
                .containsExactly(new TextProviderMessage("user", "Hello model"));

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}", sessionId, runId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) runId))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                .andExpect(jsonPath("$.userMessage.id").value((int) userMessageId))
                .andExpect(jsonPath("$.assistantMessage.id").value((int) assistantMessageId));

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/messages", sessionId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].seq").value(1))
                .andExpect(jsonPath("$.items[0].role").value("USER"))
                .andExpect(jsonPath("$.items[1].seq").value(2))
                .andExpect(jsonPath("$.items[1].role").value("ASSISTANT"))
                .andExpect(jsonPath("$.items[1].content").value("Echo Hello model"));

        assertAccount(actor, "75.0000", "0.0000");
        MvcResult ledger = mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].changeType").value("SETTLE"))
                .andExpect(jsonPath("$.items[0].bizType").value("ASSISTANT_RUN"))
                .andExpect(jsonPath("$.items[0].bizId").value((int) runId))
                .andExpect(jsonPath("$.items[1].changeType").value("FREEZE"))
                .andExpect(jsonPath("$.items[1].bizType").value("ASSISTANT_RUN"))
                .andExpect(jsonPath("$.items[1].bizId").value((int) runId))
                .andReturn();
        String ledgerBody = ledger.getResponse().getContentAsString();
        assertThat(readDecimal(ledgerBody, "$.items[0].amount")).isEqualByComparingTo("25.0000");
        assertThat(readDecimal(ledgerBody, "$.items[0].availableBefore")).isEqualByComparingTo("75.0000");
        assertThat(readDecimal(ledgerBody, "$.items[0].availableAfter")).isEqualByComparingTo("75.0000");
        assertThat(readDecimal(ledgerBody, "$.items[0].frozenBefore")).isEqualByComparingTo("25.0000");
        assertThat(readDecimal(ledgerBody, "$.items[0].frozenAfter")).isEqualByComparingTo("0.0000");
        assertThat(readDecimal(ledgerBody, "$.items[1].amount")).isEqualByComparingTo("25.0000");
        assertThat(readDecimal(ledgerBody, "$.items[1].availableBefore")).isEqualByComparingTo("100.0000");
        assertThat(readDecimal(ledgerBody, "$.items[1].availableAfter")).isEqualByComparingTo("75.0000");
        assertThat(readDecimal(ledgerBody, "$.items[1].frozenBefore")).isEqualByComparingTo("0.0000");
        assertThat(readDecimal(ledgerBody, "$.items[1].frozenAfter")).isEqualByComparingTo("25.0000");
        assertThat(count("select count(*) from rh_assistant_message where session_id = ?", sessionId)).isEqualTo(2);
        assertThat(count("select count(*) from rh_assistant_run where session_id = ?", sessionId)).isEqualTo(1);
    }

    @Test
    void completionReplayReturnsOriginalRunWithoutDuplicateChargeOrMessage() throws Exception {
        TestActor actor = createActor("completion-replay", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "25.0000", true, true);
        long sessionId = createSession(actor.caller(), "Replay session");
        String body = completionBody(model.modelCode(), "Repeatable request", "replay-" + UUID.randomUUID());

        MvcResult first = complete(actor.caller(), sessionId, body);
        String firstBody = first.getResponse().getContentAsString();
        long runId = readLong(firstBody, "$.id");
        long userMessageId = readLong(firstBody, "$.userMessage.id");
        long assistantMessageId = readLong(firstBody, "$.assistantMessage.id");
        String location = first.getResponse().getHeader("Location");

        MvcResult replay = mockMvc.perform(
                        post(API_PATH + "/assistant/sessions/{sessionId}/completions", sessionId)
                                .with(actor.caller())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", location))
                .andExpect(jsonPath("$.id").value((int) runId))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.userMessage.id").value((int) userMessageId))
                .andExpect(jsonPath("$.assistantMessage.id").value((int) assistantMessageId))
                .andReturn();
        assertThat(replay.getResponse().getContentAsString()).isEqualTo(firstBody);
        assertThat(recordingTextProviderClient.callsFor(model.modelCode())).hasSize(1);
        assertAccount(actor, "75.0000", "0.0000");
        assertThat(count("select count(*) from rh_assistant_message where session_id = ?", sessionId)).isEqualTo(2);
        assertThat(count("select count(*) from rh_assistant_run where session_id = ?", sessionId)).isEqualTo(1);
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));
    }

    @Test
    void completionClientRequestIdReuseReturnsStableConflictCode() throws Exception {
        TestActor actor = createActor("completion-conflict", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition firstModel = createModel("TEXT", TEXT_PROTOCOL, "25.0000", true, true);
        ModelDefinition secondModel = createModel("TEXT", TEXT_PROTOCOL, "5.0000", true, true);
        long firstSessionId = createSession(actor.caller(), "Conflict session");
        long secondSessionId = createSession(actor.caller(), "Other conflict session");
        String clientRequestId = "conflict-" + UUID.randomUUID();
        complete(actor.caller(), firstSessionId, completionBody(firstModel.modelCode(), "Original content", clientRequestId));

        assertConflict(firstSessionId, actor.caller(),
                completionBody(firstModel.modelCode(), "Different content", clientRequestId));
        assertConflict(firstSessionId, actor.caller(),
                completionBody(secondModel.modelCode(), "Original content", clientRequestId));
        assertConflict(secondSessionId, actor.caller(),
                completionBody(firstModel.modelCode(), "Original content", clientRequestId));

        String ordinaryKey = "ordinary-" + UUID.randomUUID();
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/messages", firstSessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Regular message\",\"clientRequestId\":\"" + ordinaryKey + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.seq").value(3));
        assertConflict(firstSessionId, actor.caller(),
                completionBody(firstModel.modelCode(), "Regular message", ordinaryKey));

        assertThat(recordingTextProviderClient.callsFor(firstModel.modelCode())).hasSize(1);
        assertThat(recordingTextProviderClient.callsFor(secondModel.modelCode())).isEmpty();
        assertThat(count("select count(*) from rh_assistant_message where session_id = ?", firstSessionId)).isEqualTo(3);
        assertThat(count("select count(*) from rh_assistant_run where session_id = ?", firstSessionId)).isEqualTo(1);
        assertThat(count("select count(*) from rh_assistant_message where session_id = ?", secondSessionId)).isZero();
        assertThat(count("select count(*) from rh_assistant_run where session_id = ?", secondSessionId)).isZero();
        assertAccount(actor, "75.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                .andExpect(jsonPath("$.total").value(2));
    }

    @Test
    void providerFailureMarksRunFailedRefundsHoldAndSkipsAssistantMessage() throws Exception {
        TestActor actor = createActor("completion-failure", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "40.0000");
        ModelDefinition model = createModel("TEXT", FAILING_TEXT_PROTOCOL, "10.0000", true, true);
        long sessionId = createSession(actor.caller(), "Failure session");
        String body = completionBody(model.modelCode(), "Will fail", "fail-" + UUID.randomUUID());
        int callsBefore = failingTextProviderClient.callCount();

        MvcResult failed = complete(actor.caller(), sessionId, body);
        String failedBody = failed.getResponse().getContentAsString();
        long runId = readLong(failedBody, "$.id");
        assertThat(failedBody)
                .contains("\"status\":\"FAILED\"")
                .contains("\"billingStatus\":\"REFUNDED\"")
                .contains("\"errorCode\":\"TEST_TEXT_FAILED\"")
                .contains("\"errorMessage\":\"Test text provider failed.\"")
                .contains("\"assistantMessage\":null");
        assertThat((Object) JsonPath.read(failedBody, "$.assistantMessage")).isNull();
        assertThat(JsonPath.read(failedBody, "$.errorCode").toString()).isEqualTo("TEST_TEXT_FAILED");
        assertThat(JsonPath.read(failedBody, "$.errorMessage").toString()).isEqualTo("Test text provider failed.");
        assertThat(readLong(failedBody, "$.userMessage.seq")).isEqualTo(1L);
        assertThat(JsonPath.read(failedBody, "$.userMessage.content").toString()).isEqualTo("Will fail");
        assertThat(readDecimal(failedBody, "$.unitCost")).isEqualByComparingTo("10.0000");
        assertThat(readDecimal(failedBody, "$.actualCost")).isEqualByComparingTo("0.0000");
        assertThat(failingTextProviderClient.callCount()).isEqualTo(callsBefore + 1);

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}", sessionId, runId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.errorCode").value("TEST_TEXT_FAILED"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/messages", sessionId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].seq").value(1))
                .andExpect(jsonPath("$.items[0].role").value("USER"));
        assertThat(count("select count(*) from rh_assistant_message where session_id = ? and role = 'ASSISTANT'", sessionId))
                .isZero();
        assertThat(count("select count(*) from rh_assistant_message where session_id = ?", sessionId)).isEqualTo(1);
        assertThat(count("select count(*) from rh_assistant_run where session_id = ?", sessionId)).isEqualTo(1);
        assertAccount(actor, "40.0000", "0.0000");

        MvcResult ledger = mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].changeType").value("REFUND"))
                .andExpect(jsonPath("$.items[0].bizType").value("ASSISTANT_RUN"))
                .andExpect(jsonPath("$.items[0].bizId").value((int) runId))
                .andExpect(jsonPath("$.items[1].changeType").value("FREEZE"))
                .andExpect(jsonPath("$.items[1].bizType").value("ASSISTANT_RUN"))
                .andExpect(jsonPath("$.items[1].bizId").value((int) runId))
                .andReturn();
        String ledgerBody = ledger.getResponse().getContentAsString();
        assertThat(readDecimal(ledgerBody, "$.items[0].amount")).isEqualByComparingTo("10.0000");
        assertThat(readDecimal(ledgerBody, "$.items[0].availableBefore")).isEqualByComparingTo("30.0000");
        assertThat(readDecimal(ledgerBody, "$.items[0].availableAfter")).isEqualByComparingTo("40.0000");
        assertThat(readDecimal(ledgerBody, "$.items[0].frozenBefore")).isEqualByComparingTo("10.0000");
        assertThat(readDecimal(ledgerBody, "$.items[0].frozenAfter")).isEqualByComparingTo("0.0000");

        MvcResult replay = complete(actor.caller(), sessionId, body);
        assertThat(readLong(replay.getResponse().getContentAsString(), "$.id")).isEqualTo(runId);
        assertThat(replay.getResponse().getContentAsString()).contains("\"status\":\"FAILED\"");
        assertThat(failingTextProviderClient.callCount()).isEqualTo(callsBefore + 1);
        assertThat(count("select count(*) from rh_assistant_message where session_id = ?", sessionId)).isEqualTo(1);
        assertAccount(actor, "40.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                .andExpect(jsonPath("$.total").value(2));
    }

    @Test
    void unsupportedTextProviderProtocolFailsAndRefunds() throws Exception {
        TestActor actor = createActor("completion-no-adapter", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "20.0000");
        ModelDefinition model = createModel("TEXT", "test-text-missing", "5.0000", true, true);
        long sessionId = createSession(actor.caller(), "No adapter session");

        MvcResult failed = complete(
                actor.caller(),
                sessionId,
                completionBody(model.modelCode(), "No adapter", "no-adapter-" + UUID.randomUUID()));
        String failedBody = failed.getResponse().getContentAsString();
        assertThat(JsonPath.read(failedBody, "$.status").toString()).isEqualTo("FAILED");
        assertThat(JsonPath.read(failedBody, "$.billingStatus").toString()).isEqualTo("REFUNDED");
        assertThat(JsonPath.read(failedBody, "$.errorCode").toString()).isEqualTo("PROVIDER_NOT_FOUND");
        assertThat((Object) JsonPath.read(failedBody, "$.assistantMessage")).isNull();
        assertAccount(actor, "20.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].changeType").value("REFUND"))
                .andExpect(jsonPath("$.items[1].changeType").value("FREEZE"));
    }

    @Test
    void completionPermissionsAndOwnershipAreEnforced() throws Exception {
        TestActor owner = createActor("completion-owner", "assistant:read", "assistant:write", "billing:read");
        TestActor other = createActor("completion-other", "assistant:read", "assistant:write");
        TestActor reader = createActor("completion-reader", "assistant:read");
        TestActor writer = createActor("completion-writer", "assistant:write");
        fundAccount(owner, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "25.0000", true, true);
        long sessionId = createSession(owner.caller(), "Ownership session");
        MvcResult ownerRun = complete(
                owner.caller(),
                sessionId,
                completionBody(model.modelCode(), "Owner question", "owner-" + UUID.randomUUID()));
        long runId = readLong(ownerRun.getResponse().getContentAsString(), "$.id");
        String otherBody = completionBody(model.modelCode(), "Intruder question", "intruder-" + UUID.randomUUID());

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/completions", sessionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(otherBody))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}", sessionId, runId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/completions", sessionId)
                        .with(reader.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(otherBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}", sessionId, runId)
                        .with(writer.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/completions", sessionId)
                        .with(other.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(otherBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_ACCESS_DENIED"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}", sessionId, runId)
                        .with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_ACCESS_DENIED"));
        assertThat(recordingTextProviderClient.callsFor(model.modelCode())).hasSize(1);
        assertThat(count("select count(*) from rh_assistant_message where session_id = ?", sessionId)).isEqualTo(2);
        assertThat(count("select count(*) from rh_assistant_run where session_id = ?", sessionId)).isEqualTo(1);
        assertAccount(owner, "75.0000", "0.0000");

        TestActor mgt = createMgt("assistant:read", "assistant:write");
        MvcResult mgtRun = complete(
                mgt.caller(),
                sessionId,
                completionBody(model.modelCode(), "Mgt question", "mgt-" + UUID.randomUUID()));
        String mgtBody = mgtRun.getResponse().getContentAsString();
        long mgtRunId = readLong(mgtBody, "$.id");
        assertThat(readLong(mgtBody, "$.ownerUserId")).isEqualTo(owner.userId());
        assertThat(readLong(mgtBody, "$.userMessage.ownerUserId")).isEqualTo(owner.userId());
        assertThat(readLong(mgtBody, "$.userMessage.seq")).isEqualTo(3L);
        assertThat(readLong(mgtBody, "$.assistantMessage.seq")).isEqualTo(4L);
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}", sessionId, mgtRunId)
                        .with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));
        assertAccount(owner, "50.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(owner.caller()))
                .andExpect(jsonPath("$.total").value(4));
    }

    @Test
    void missingOrDisabledTextModelIsRejectedWithoutMessageOrRun() throws Exception {
        TestActor actor = createActor("completion-models", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        long sessionId = createSession(actor.caller(), "Model validation session");
        ModelDefinition disabledModel = createModel("TEXT", TEXT_PROTOCOL, "10.0000", false, true);
        ModelDefinition disabledProviderModel = createModel("TEXT", TEXT_PROTOCOL, "10.0000", true, false);
        ModelDefinition imageModel = createModel("IMAGE", TEXT_PROTOCOL, "10.0000", true, true);

        expectModelError(actor.caller(), sessionId, "missing-model-" + UUID.randomUUID(), 404, "MODEL_NOT_FOUND");
        expectModelError(actor.caller(), sessionId, imageModel.modelCode(), 404, "MODEL_NOT_FOUND");
        expectModelError(actor.caller(), sessionId, disabledModel.modelCode(), 404, "MODEL_NOT_FOUND");
        expectModelError(
                actor.caller(), sessionId, disabledProviderModel.modelCode(), 404, "MODEL_PROVIDER_NOT_FOUND");
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/completions", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(completionBody("   ", "Hello", "blank-model-" + UUID.randomUUID())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("modelCode"));

        assertThat(count("select count(*) from rh_assistant_message where session_id = ?", sessionId)).isZero();
        assertThat(count("select count(*) from rh_assistant_run where session_id = ?", sessionId)).isZero();
        assertThat(recordingTextProviderClient.callsFor(disabledModel.modelCode())).isEmpty();
        assertThat(recordingTextProviderClient.callsFor(disabledProviderModel.modelCode())).isEmpty();
        assertAccount(actor, "100.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void missingSessionOrRunReturnsNotFound() throws Exception {
        TestActor actor = createActor("completion-not-found", "assistant:read", "assistant:write");
        long missingSessionId = jdbcTemplate.queryForObject(
                "select coalesce(max(id), 0) from rh_assistant_session", Long.class) + 100000L;
        long missingRunId = jdbcTemplate.queryForObject(
                "select coalesce(max(id), 0) from rh_assistant_run", Long.class) + 100000L;
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "1.0000", true, true);

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/completions", missingSessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(completionBody(model.modelCode(), "Hello", "missing-" + UUID.randomUUID())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}", missingSessionId, missingRunId)
                        .with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_RUN_NOT_FOUND"));

        TestActor owner = createActor("completion-not-found-owner", "assistant:read", "assistant:write", "billing:read");
        fundAccount(owner, "10.0000");
        long sessionId = createSession(owner.caller(), "Run lookup session");
        MvcResult created = complete(
                owner.caller(),
                sessionId,
                completionBody(model.modelCode(), "Hello", "lookup-" + UUID.randomUUID()));
        long runId = readLong(created.getResponse().getContentAsString(), "$.id");
        long otherSessionId = createSession(owner.caller(), "Other lookup session");
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}", otherSessionId, runId)
                        .with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_RUN_NOT_FOUND"));
    }

    @Test
    void insufficientBalanceRollsBackMessageAndRunWithoutFreezing() throws Exception {
        TestActor actor = createActor("completion-insufficient", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "5.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "25.0000", true, true);
        long sessionId = createSession(actor.caller(), "Insufficient session");
        String body = completionBody(model.modelCode(), "Too expensive", "expensive-" + UUID.randomUUID());

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/completions", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_BALANCE"));
        assertThat(count("select count(*) from rh_assistant_message where session_id = ?", sessionId)).isZero();
        assertThat(count("select count(*) from rh_assistant_run where session_id = ?", sessionId)).isZero();
        assertThat(recordingTextProviderClient.callsFor(model.modelCode())).isEmpty();
        assertAccount(actor, "5.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                .andExpect(jsonPath("$.total").value(0));

        fundAccount(actor, "100.0000");
        complete(actor.caller(), sessionId, body);
        assertThat(count("select count(*) from rh_assistant_message where session_id = ?", sessionId)).isEqualTo(2);
        assertThat(count("select count(*) from rh_assistant_run where session_id = ?", sessionId)).isEqualTo(1);
        assertThat(recordingTextProviderClient.callsFor(model.modelCode())).hasSize(1);
        assertAccount(actor, "75.0000", "0.0000");
    }

    @Test
    void completionContextIncludesPriorUserAndAssistantMessages() throws Exception {
        TestActor actor = createActor("completion-context", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "10.0000", true, true);
        long sessionId = createSession(actor.caller(), "Context session");
        LocalPrincipal principal = principal(actor, "assistant:read", "assistant:write");
        assistantService.appendUserMessage(
                sessionId, "Earlier user message", "context-earlier-" + UUID.randomUUID(), principal);

        complete(actor.caller(), sessionId,
                completionBody(model.modelCode(), "First question", "context-first-" + UUID.randomUUID()));
        complete(actor.caller(), sessionId,
                completionBody(model.modelCode(), "Follow up", "context-followup-" + UUID.randomUUID()));

        List<RecordedCall> calls = recordingTextProviderClient.callsFor(model.modelCode());
        assertThat(calls).hasSize(2);
        assertThat(calls.get(0).request().messages()).containsExactly(
                new TextProviderMessage("user", "Earlier user message"),
                new TextProviderMessage("user", "First question"));
        assertThat(calls.get(1).request().messages()).containsExactly(
                new TextProviderMessage("user", "Earlier user message"),
                new TextProviderMessage("user", "First question"),
                new TextProviderMessage("assistant", "Echo First question"),
                new TextProviderMessage("user", "Follow up"));
    }

    @Test
    void completionContextIsLimitedToTheMostRecentMessages() throws Exception {
        TestActor actor = createActor("completion-context-count", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "1.0000", true, true);
        long sessionId = createSession(actor.caller(), "Context count session");
        LocalPrincipal principal = principal(actor, "assistant:read", "assistant:write");
        for (int index = 1; index <= 60; index++) {
            assistantService.appendUserMessage(
                    sessionId, "message-" + index, "context-count-" + index + "-" + UUID.randomUUID(), principal);
        }

        complete(actor.caller(), sessionId,
                completionBody(model.modelCode(), "latest question", "context-count-current-" + UUID.randomUUID()));

        List<RecordedCall> calls = recordingTextProviderClient.callsFor(model.modelCode());
        assertThat(calls).hasSize(1);
        List<TextProviderMessage> messages = calls.getFirst().request().messages();
        assertThat(messages).hasSize(50);
        assertThat(messages.getFirst()).isEqualTo(new TextProviderMessage("user", "message-12"));
        assertThat(messages.getLast()).isEqualTo(new TextProviderMessage("user", "latest question"));
    }

    @Test
    void completionContextStopsAtCharacterBudget() throws Exception {
        TestActor actor = createActor("completion-context-chars", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "1.0000", true, true);
        long sessionId = createSession(actor.caller(), "Context chars session");
        LocalPrincipal principal = principal(actor, "assistant:read", "assistant:write");
        String largePriorMessage = "a".repeat(70_000);
        String currentMessage = "b".repeat(40_000);
        assistantService.appendUserMessage(
                sessionId, largePriorMessage, "context-chars-prior-" + UUID.randomUUID(), principal);

        complete(actor.caller(), sessionId,
                completionBody(model.modelCode(), currentMessage, "context-chars-current-" + UUID.randomUUID()));

        List<RecordedCall> calls = recordingTextProviderClient.callsFor(model.modelCode());
        assertThat(calls).hasSize(1);
        assertThat(calls.getFirst().request().messages())
                .containsExactly(new TextProviderMessage("user", currentMessage));
    }

    @Test
    void concurrentCompletionsAllocateUniqueSequencesAndSettleEachRun() throws Exception {
        TestActor actor = createActor("completion-concurrent", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "10.0000", true, true);
        long sessionId = createSession(actor.caller(), "Concurrent completion session");
        LocalPrincipal principal = principal(actor, "assistant:read", "assistant:write");
        int requestCount = 3;
        ExecutorService executor = Executors.newFixedThreadPool(requestCount);
        CountDownLatch ready = new CountDownLatch(requestCount);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<AssistantRunView>> futures = new ArrayList<>();
        try {
            for (int index = 0; index < requestCount; index++) {
                int requestIndex = index;
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return completionService.complete(
                            sessionId,
                            model.modelCode(),
                            "Concurrent question " + requestIndex,
                            "concurrent-" + requestIndex + "-" + UUID.randomUUID(),
                            principal);
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<Long> runIds = new ArrayList<>();
            for (Future<AssistantRunView> future : futures) {
                AssistantRunView run = future.get(15, TimeUnit.SECONDS);
                assertThat(run.status()).isEqualTo("SUCCEEDED");
                assertThat(run.billingStatus()).isEqualTo("SETTLED");
                runIds.add(run.id());
            }
            assertThat(runIds).doesNotHaveDuplicates();
        } finally {
            executor.shutdownNow();
        }
        List<Long> sequences = jdbcTemplate.queryForList(
                "select seq from rh_assistant_message where session_id = ? order by seq",
                Long.class,
                sessionId);
        assertThat(sequences).containsExactly(1L, 2L, 3L, 4L, 5L, 6L);
        assertThat(count(
                "select count(*) from rh_assistant_message where session_id = ? and role = 'ASSISTANT'", sessionId))
                .isEqualTo(3);
        assertThat(count(
                "select count(*) from rh_assistant_run where session_id = ? "
                        + "and status = 'SUCCEEDED' and assistant_message_id is not null",
                sessionId))
                .isEqualTo(3);
        assertThat(recordingTextProviderClient.callsFor(model.modelCode())).hasSize(3);
        assertAccount(actor, "70.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                .andExpect(jsonPath("$.total").value(6));
    }

    @Test
    void concurrentCompletionReplayCallsProviderOnceAndChargesOnce() throws Exception {
        TestActor actor = createActor("completion-concurrent-replay", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "10.0000", true, true);
        long sessionId = createSession(actor.caller(), "Concurrent replay session");
        LocalPrincipal principal = principal(actor, "assistant:read", "assistant:write");
        String clientRequestId = "concurrent-replay-" + UUID.randomUUID();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<AssistantRunView>> futures = new ArrayList<>();
        try {
            for (int index = 0; index < 2; index++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return completionService.complete(
                            sessionId, model.modelCode(), "Same request", clientRequestId, principal);
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<Long> runIds = new ArrayList<>();
            for (Future<AssistantRunView> future : futures) {
                runIds.add(future.get(15, TimeUnit.SECONDS).id());
            }
            assertThat(runIds).hasSize(2);
            assertThat(runIds.get(0)).isEqualTo(runIds.get(1));
        } finally {
            executor.shutdownNow();
        }
        AssistantRunView finalRun = completionService.getRun(sessionId, futures.getFirst().get().id(), principal);
        assertThat(finalRun.status()).isEqualTo("SUCCEEDED");
        assertThat(finalRun.assistantMessage()).isNotNull();
        assertThat(recordingTextProviderClient.callsFor(model.modelCode())).hasSize(1);
        assertThat(count("select count(*) from rh_assistant_message where session_id = ?", sessionId)).isEqualTo(2);
        assertThat(count("select count(*) from rh_assistant_run where session_id = ?", sessionId)).isEqualTo(1);
        assertAccount(actor, "90.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                .andExpect(jsonPath("$.total").value(2));
    }

    private MvcResult complete(RequestPostProcessor caller, long sessionId, String body) throws Exception {
        return mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/completions", sessionId)
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
    }

    private void assertConflict(long sessionId, RequestPostProcessor caller, String body) throws Exception {
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/completions", sessionId)
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_COMPLETION_IDEMPOTENCY_CONFLICT"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    private void expectModelError(
            RequestPostProcessor caller,
            long sessionId,
            String modelCode,
            int expectedStatus,
            String expectedCode)
            throws Exception {
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/completions", sessionId)
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(completionBody(modelCode, "Hello", "model-error-" + UUID.randomUUID())))
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.code").value(expectedCode))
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

    private LocalPrincipal principal(TestActor actor, String... permissions) {
        return new LocalPrincipal(
                actor.userId(),
                TestAuth.ISSUER,
                actor.subject(),
                actor.subject(),
                null,
                Set.of("USER"),
                Set.of(permissions));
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

    private int count(String sql, long sessionId) {
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, sessionId);
        assertThat(count).isNotNull();
        return count;
    }

    private ModelDefinition createModel(
            String capability, String protocol, String unitCost, boolean modelEnabled, boolean providerEnabled) {
        Instant now = Instant.now();
        String suffix = UUID.randomUUID().toString().replace("-", "");
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix,
                "Test provider",
                protocol,
                "http://provider.invalid",
                null,
                providerEnabled,
                now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "model-" + suffix,
                "Test model",
                capability,
                new BigDecimal(unitCost),
                modelEnabled,
                now));
        return new ModelDefinition(model.getModelCode());
    }

    private static String completionBody(String modelCode, String content, String clientRequestId) {
        return "{\"modelCode\":\"" + modelCode + "\",\"content\":\"" + content
                + "\",\"clientRequestId\":\"" + clientRequestId + "\"}";
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private static BigDecimal readDecimal(String body, String path) {
        Object value = JsonPath.read(body, path);
        return new BigDecimal(value.toString());
    }

    private record TestActor(String subject, long userId, RequestPostProcessor caller) {
    }

    private record ModelDefinition(String modelCode) {
    }

    private record RecordedCall(TextProviderRequest request, boolean transactionActive, String runStateAtCall) {
    }

    @TestConfiguration
    static class TestTextProviderConfiguration {
        @Bean
        RecordingTextProviderClient recordingTextProviderClient(JdbcTemplate jdbcTemplate) {
            return new RecordingTextProviderClient(jdbcTemplate);
        }

        @Bean
        FailingTextProviderClient failingTextProviderClient() {
            return new FailingTextProviderClient();
        }
    }

    static final class RecordingTextProviderClient implements TextProviderClient {
        private final JdbcTemplate jdbcTemplate;
        private final List<RecordedCall> calls = new CopyOnWriteArrayList<>();

        RecordingTextProviderClient(JdbcTemplate jdbcTemplate) {
            this.jdbcTemplate = jdbcTemplate;
        }

        @Override
        public String protocol() {
            return TEXT_PROTOCOL;
        }

        @Override
        public TextProviderResult complete(TextProviderRequest request) {
            String runState = jdbcTemplate.queryForObject(
                    "select concat(status, '/', billing_status) from rh_assistant_run "
                            + "where model_code = ? order by id desc limit 1",
                    String.class,
                    request.modelCode());
            calls.add(new RecordedCall(
                    request, TransactionSynchronizationManager.isActualTransactionActive(), runState));
            return new TextProviderResult("Echo " + request.messages().getLast().content());
        }

        List<RecordedCall> callsFor(String modelCode) {
            return calls.stream()
                    .filter(call -> call.request().modelCode().equals(modelCode))
                    .toList();
        }
    }

    static final class FailingTextProviderClient implements TextProviderClient {
        private final AtomicInteger callCount = new AtomicInteger();

        @Override
        public String protocol() {
            return FAILING_TEXT_PROTOCOL;
        }

        @Override
        public TextProviderResult complete(TextProviderRequest request) {
            callCount.incrementAndGet();
            throw new TextProviderException("TEST_TEXT_FAILED", "Test text provider failed.");
        }

        int callCount() {
            return callCount.get();
        }
    }
}
