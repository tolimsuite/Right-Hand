package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.provider.core.text.StreamingTextProviderClient;
import com.righthand.provider.core.text.TextProviderException;
import com.righthand.provider.core.text.TextProviderMessage;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import jakarta.servlet.AsyncEvent;
import jakarta.servlet.AsyncListener;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockAsyncContext;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(AssistantStreamingIntegrationTest.TestStreamingProviderConfiguration.class)
class AssistantStreamingIntegrationTest {
    private static final String STREAM_PATH = API_PATH + "/assistant/sessions/{sessionId}/completions/stream";
    private static final String STREAM_PROTOCOL = "test-stream";
    private static final String FAILING_STREAM_PROTOCOL = "test-stream-fail";
    private static final String OVERLONG_STREAM_PROTOCOL = "test-stream-overlong";
    private static final String BLOCKING_STREAM_PROTOCOL = "test-stream-blocking";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ModelProviderRepository providerRepository;

    @Autowired
    private AiModelRepository modelRepository;

    @Autowired
    private ChunkedStreamingTextProviderClient chunkedStreamingProviderClient;

    @Autowired
    private FailingStreamingTextProviderClient failingStreamingProviderClient;

    @Autowired
    private OverlongStreamingTextProviderClient overlongStreamingProviderClient;

    @Autowired
    private BlockingStreamingTextProviderClient blockingStreamingProviderClient;

    @Test
    void streamEmitsStartDeltasAndDoneAndSettlesPersistedReply() throws Exception {
        TestActor actor = createActor("stream-success", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(STREAM_PROTOCOL, "25.0000");
        long sessionId = createSession(actor.caller(), "Stream success session");
        String clientRequestId = "stream-" + UUID.randomUUID();

        MvcResult result = openStream(
                actor.caller(), sessionId, completionBody(model.modelCode(), "Hello stream", clientRequestId));
        assertThat(result.getResponse().getContentType()).startsWith(MediaType.TEXT_EVENT_STREAM_VALUE);
        List<SseFrame> frames = awaitDone(result);

        assertThat(frames)
                .extracting(SseFrame::event)
                .containsExactly("start", "delta", "delta", "delta", "done");
        String startData = frames.getFirst().data();
        assertThat((Map<String, Object>) JsonPath.read(startData, "$")).containsOnlyKeys("runId", "sessionId");
        long runId = readLong(startData, "$.runId");
        assertThat(readLong(startData, "$.sessionId")).isEqualTo(sessionId);

        List<String> deltas = new ArrayList<>();
        for (SseFrame frame : frames.subList(1, frames.size() - 1)) {
            assertThat(readLong(frame.data(), "$.runId")).isEqualTo(runId);
            assertThat((Map<String, Object>) JsonPath.read(frame.data(), "$")).containsOnlyKeys("runId", "delta");
            deltas.add((String) JsonPath.read(frame.data(), "$.delta"));
        }
        assertThat(deltas).containsExactly("Echo ", "Hel", "lo stream");
        assertThat(String.join("", deltas)).isEqualTo("Echo Hello stream");

        String doneData = frames.getLast().data();
        assertThat(readLong(doneData, "$.id")).isEqualTo(runId);
        assertThat(readLong(doneData, "$.sessionId")).isEqualTo(sessionId);
        assertThat((String) JsonPath.read(doneData, "$.status")).isEqualTo("SUCCEEDED");
        assertThat((String) JsonPath.read(doneData, "$.billingStatus")).isEqualTo("SETTLED");
        assertThat(readDecimal(doneData, "$.unitCost")).isEqualByComparingTo("25.0000");
        assertThat(readDecimal(doneData, "$.actualCost")).isEqualByComparingTo("25.0000");
        assertThat((String) JsonPath.read(doneData, "$.userMessage.role")).isEqualTo("USER");
        assertThat((String) JsonPath.read(doneData, "$.userMessage.content")).isEqualTo("Hello stream");
        assertThat(readLong(doneData, "$.userMessage.seq")).isEqualTo(1L);
        assertThat((String) JsonPath.read(doneData, "$.userMessage.clientRequestId")).isEqualTo(clientRequestId);
        assertThat((String) JsonPath.read(doneData, "$.assistantMessage.role")).isEqualTo("ASSISTANT");
        assertThat((String) JsonPath.read(doneData, "$.assistantMessage.content")).isEqualTo("Echo Hello stream");
        assertThat(readLong(doneData, "$.assistantMessage.seq")).isEqualTo(2L);
        String fetchedRun = getRunBody(actor, sessionId, runId);
        assertThat((Map<String, Object>) JsonPath.read(doneData, "$"))
                .isEqualTo(JsonPath.read(fetchedRun, "$"));

        assertThat(messageSummaries(sessionId)).containsExactly(
                "1:USER:Hello stream",
                "2:ASSISTANT:Echo Hello stream");
        assertThat(runState(runId)).isEqualTo("SUCCEEDED/SETTLED");
        assertAccount(actor, "75.0000", "0.0000");
        assertLedger(actor, runId, "25.0000", "SETTLE", "FREEZE");
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));

        List<RecordedStreamCall> calls = chunkedStreamingProviderClient.callsFor(model.modelCode());
        assertThat(calls).hasSize(1);
        RecordedStreamCall call = calls.getFirst();
        assertThat(call.transactionActive()).isFalse();
        assertThat(call.runStateAtCall()).isEqualTo("RUNNING/FROZEN");
        assertThat(call.request().modelCode()).isEqualTo(model.modelCode());
        assertThat(call.request().baseUrl()).isEqualTo("http://provider.invalid");
        assertThat(call.request().providerCode()).startsWith("provider-");
        assertThat(call.request().messages()).containsExactly(new TextProviderMessage("user", "Hello stream"));
    }

    @Test
    void replayReturnsOriginalOutcomeWithoutAnotherProviderCallOrCharge() throws Exception {
        TestActor actor = createActor("stream-replay", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(STREAM_PROTOCOL, "25.0000");
        long sessionId = createSession(actor.caller(), "Stream replay session");
        String clientRequestId = "replay-" + UUID.randomUUID();
        String body = completionBody(model.modelCode(), "Replay me", clientRequestId);

        MvcResult first = openStream(actor.caller(), sessionId, body);
        List<SseFrame> firstFrames = awaitDone(first);
        long runId = readLong(firstFrames.getFirst().data(), "$.runId");

        MvcResult replay = openStream(actor.caller(), sessionId, body);
        List<SseFrame> replayFrames = awaitDone(replay);
        assertThat(replayFrames).extracting(SseFrame::event).containsExactly("start", "done");
        assertThat(readLong(replayFrames.getFirst().data(), "$.runId")).isEqualTo(runId);
        assertThat(readLong(replayFrames.getFirst().data(), "$.sessionId")).isEqualTo(sessionId);
        assertThat((Map<String, Object>) JsonPath.read(replayFrames.getLast().data(), "$"))
                .isEqualTo(JsonPath.read(firstFrames.getLast().data(), "$"));
        assertThat((String) JsonPath.read(replayFrames.getLast().data(), "$.status")).isEqualTo("SUCCEEDED");
        assertThat((String) JsonPath.read(replayFrames.getLast().data(), "$.assistantMessage.content"))
                .isEqualTo("Echo Replay me");
        assertThat(chunkedStreamingProviderClient.callsFor(model.modelCode())).hasSize(1);
        assertThat(messageSummaries(sessionId)).containsExactly(
                "1:USER:Replay me",
                "2:ASSISTANT:Echo Replay me");
        assertAccount(actor, "75.0000", "0.0000");
        assertLedger(actor, runId, "25.0000", "SETTLE", "FREEZE");
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));

        mockMvc.perform(post(STREAM_PATH, sessionId)
                        .with(actor.caller())
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(completionBody(model.modelCode(), "Different content", clientRequestId)))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("ASSISTANT_COMPLETION_IDEMPOTENCY_CONFLICT"));
        assertThat(chunkedStreamingProviderClient.callsFor(model.modelCode())).hasSize(1);
        assertAccount(actor, "75.0000", "0.0000");
    }

    @Test
    void concurrentReplayWhileRunningReturnsCurrentRunWithoutStartingProvider() throws Exception {
        TestActor actor = createActor("stream-concurrent", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(BLOCKING_STREAM_PROTOCOL, "25.0000");
        long sessionId = createSession(actor.caller(), "Stream concurrent replay session");
        String body = completionBody(model.modelCode(), "Concurrent stream", "concurrent-" + UUID.randomUUID());
        int callsBefore = blockingStreamingProviderClient.callCount();
        blockingStreamingProviderClient.arm();
        try {
            MvcResult first = openStream(actor.caller(), sessionId, body);
            assertThat(blockingStreamingProviderClient.awaitEntered()).isTrue();
            long runId = latestRunId(sessionId);
            assertThat(runState(runId)).isEqualTo("RUNNING/FROZEN");

            MvcResult replay = openStream(actor.caller(), sessionId, body);
            List<SseFrame> replayFrames = awaitDone(replay);
            assertThat(replayFrames).extracting(SseFrame::event).containsExactly("start", "done");
            assertThat(readLong(replayFrames.getLast().data(), "$.id")).isEqualTo(runId);
            assertThat((String) JsonPath.read(replayFrames.getLast().data(), "$.status")).isEqualTo("RUNNING");
            assertThat((String) JsonPath.read(replayFrames.getLast().data(), "$.billingStatus"))
                    .isEqualTo("FROZEN");
            assertThat((Object) JsonPath.read(replayFrames.getLast().data(), "$.assistantMessage")).isNull();
            assertThat(blockingStreamingProviderClient.callCount() - callsBefore).isEqualTo(1);
            assertAccount(actor, "75.0000", "25.0000");
            assertLedger(actor, runId, "25.0000", "FREEZE");

            blockingStreamingProviderClient.release();
            List<SseFrame> firstFrames = awaitDone(first);
            assertThat((String) JsonPath.read(firstFrames.getLast().data(), "$.status")).isEqualTo("SUCCEEDED");
            assertThat((String) JsonPath.read(firstFrames.getLast().data(), "$.billingStatus"))
                    .isEqualTo("SETTLED");
            assertThat(blockingStreamingProviderClient.callCount() - callsBefore).isEqualTo(1);
            assertThat(messageSummaries(sessionId)).containsExactly(
                    "1:USER:Concurrent stream",
                    "2:ASSISTANT:Late reply");
            assertAccount(actor, "75.0000", "0.0000");
            assertLedger(actor, runId, "25.0000", "SETTLE", "FREEZE");
        } finally {
            blockingStreamingProviderClient.release();
        }
    }

    @Test
    void failingStreamRefundsHoldAndWritesNoAssistantMessage() throws Exception {
        TestActor actor = createActor("stream-failure", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "40.0000");
        ModelDefinition model = createModel(FAILING_STREAM_PROTOCOL, "10.0000");
        long sessionId = createSession(actor.caller(), "Stream failure session");
        int callsBefore = failingStreamingProviderClient.callCount();

        MvcResult result = openStream(
                actor.caller(),
                sessionId,
                completionBody(model.modelCode(), "Will fail", "fail-" + UUID.randomUUID()));
        List<SseFrame> frames = awaitDone(result);
        assertThat(frames).extracting(SseFrame::event).containsExactly("start", "delta", "done");
        long runId = readLong(frames.getFirst().data(), "$.runId");
        assertThat(readLong(frames.get(1).data(), "$.runId")).isEqualTo(runId);
        assertThat((String) JsonPath.read(frames.get(1).data(), "$.delta")).isEqualTo("Partial ");
        String doneData = frames.getLast().data();
        assertThat((String) JsonPath.read(doneData, "$.status")).isEqualTo("FAILED");
        assertThat((String) JsonPath.read(doneData, "$.billingStatus")).isEqualTo("REFUNDED");
        assertThat((String) JsonPath.read(doneData, "$.errorCode")).isEqualTo("TEST_STREAM_FAILED");
        assertThat((String) JsonPath.read(doneData, "$.errorMessage"))
                .isEqualTo("Test streaming provider failed.");
        assertThat((Object) JsonPath.read(doneData, "$.assistantMessage")).isNull();
        assertThat(readDecimal(doneData, "$.actualCost")).isEqualByComparingTo("0.0000");
        assertThat(failingStreamingProviderClient.callCount() - callsBefore).isEqualTo(1);
        assertThat(messageSummaries(sessionId)).containsExactly("1:USER:Will fail");
        assertThat(runState(runId)).isEqualTo("FAILED/REFUNDED");
        assertAccount(actor, "40.0000", "0.0000");
        assertLedger(actor, runId, "10.0000", "REFUND", "FREEZE");
    }

    @Test
    void overlongStreamFailsRefundsAndWritesNoAssistantMessage() throws Exception {
        TestActor actor = createActor("stream-overlong", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "40.0000");
        ModelDefinition model = createModel(OVERLONG_STREAM_PROTOCOL, "10.0000");
        long sessionId = createSession(actor.caller(), "Stream overlong session");
        int callsBefore = overlongStreamingProviderClient.callCount();

        MvcResult result = openStream(
                actor.caller(),
                sessionId,
                completionBody(model.modelCode(), "Long answer", "long-" + UUID.randomUUID()));
        List<SseFrame> frames = awaitDone(result);
        assertThat(frames).extracting(SseFrame::event).containsExactly("start", "delta", "done");
        long runId = readLong(frames.getFirst().data(), "$.runId");
        String doneData = frames.getLast().data();
        assertThat((String) JsonPath.read(doneData, "$.status")).isEqualTo("FAILED");
        assertThat((String) JsonPath.read(doneData, "$.billingStatus")).isEqualTo("REFUNDED");
        assertThat((String) JsonPath.read(doneData, "$.errorCode")).isEqualTo("PROVIDER_RESPONSE_TOO_LONG");
        assertThat((String) JsonPath.read(doneData, "$.errorMessage"))
                .isEqualTo("Text provider response exceeds the allowed length.");
        assertThat((Object) JsonPath.read(doneData, "$.assistantMessage")).isNull();
        assertThat(overlongStreamingProviderClient.callCount() - callsBefore).isEqualTo(1);
        assertThat(messageSummaries(sessionId)).containsExactly("1:USER:Long answer");
        assertThat(runState(runId)).isEqualTo("FAILED/REFUNDED");
        assertAccount(actor, "40.0000", "0.0000");
        assertLedger(actor, runId, "10.0000", "REFUND", "FREEZE");
    }

    @Test
    void streamContextIncludesPriorUserAndAssistantMessages() throws Exception {
        TestActor actor = createActor("stream-context", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(STREAM_PROTOCOL, "10.0000");
        long sessionId = createSession(actor.caller(), "Stream context session");

        List<SseFrame> firstFrames = awaitDone(openStream(
                actor.caller(),
                sessionId,
                completionBody(model.modelCode(), "First question", "first-" + UUID.randomUUID())));
        assertThat(readLong(firstFrames.getLast().data(), "$.assistantMessage.seq")).isEqualTo(2L);
        List<SseFrame> secondFrames = awaitDone(openStream(
                actor.caller(),
                sessionId,
                completionBody(model.modelCode(), "Second question", "second-" + UUID.randomUUID())));
        String doneData = secondFrames.getLast().data();
        assertThat(readLong(doneData, "$.userMessage.seq")).isEqualTo(3L);
        assertThat(readLong(doneData, "$.assistantMessage.seq")).isEqualTo(4L);
        assertThat((String) JsonPath.read(doneData, "$.assistantMessage.content"))
                .isEqualTo("Echo Second question");

        List<RecordedStreamCall> calls = chunkedStreamingProviderClient.callsFor(model.modelCode());
        assertThat(calls).hasSize(2);
        assertThat(calls.getFirst().request().messages())
                .containsExactly(new TextProviderMessage("user", "First question"));
        assertThat(calls.get(1).request().messages()).containsExactly(
                new TextProviderMessage("user", "First question"),
                new TextProviderMessage("assistant", "Echo First question"),
                new TextProviderMessage("user", "Second question"));
        assertThat(messageSummaries(sessionId)).containsExactly(
                "1:USER:First question",
                "2:ASSISTANT:Echo First question",
                "3:USER:Second question",
                "4:ASSISTANT:Echo Second question");
        assertAccount(actor, "80.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4));
    }

    @Test
    void streamPreflightEnforcesPermissionsOwnershipAndValidationWithJsonErrors() throws Exception {
        TestActor owner = createActor("stream-owner", "assistant:read", "assistant:write", "billing:read");
        TestActor foreign = createActor("stream-foreign", "assistant:read", "assistant:write");
        TestActor reader = createActor("stream-reader", "assistant:read");
        fundAccount(owner, "100.0000");
        ModelDefinition model = createModel(STREAM_PROTOCOL, "10.0000");
        long sessionId = createSession(owner.caller(), "Stream access session");
        String body = completionBody(model.modelCode(), "Hello", "access-" + UUID.randomUUID());

        mockMvc.perform(post(STREAM_PATH, sessionId)
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(STREAM_PATH, sessionId)
                        .with(reader.caller())
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(post(STREAM_PATH, sessionId)
                        .with(foreign.caller())
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_ACCESS_DENIED"));
        long missingSessionId = jdbcTemplate.queryForObject(
                "select coalesce(max(id), 0) from rh_assistant_session", Long.class) + 100000L;
        mockMvc.perform(post(STREAM_PATH, missingSessionId)
                        .with(owner.caller())
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_NOT_FOUND"));
        mockMvc.perform(post(STREAM_PATH, sessionId)
                        .with(owner.caller())
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(completionBody(model.modelCode(), "   ", "blank-content-" + UUID.randomUUID())))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("content"));
        mockMvc.perform(post(STREAM_PATH, sessionId)
                        .with(owner.caller())
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(completionBody("   ", "Hello", "blank-model-" + UUID.randomUUID())))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("modelCode"));
        mockMvc.perform(post(STREAM_PATH, sessionId)
                        .with(owner.caller())
                .accept(MediaType.TEXT_EVENT_STREAM)
                .contentType(MediaType.APPLICATION_JSON)
                .content(completionBody(
                        "missing-model-" + UUID.randomUUID(), "Hello", "missing-" + UUID.randomUUID())))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("MODEL_NOT_FOUND"));

        assertThat(messageSummaries(sessionId)).isEmpty();
        assertThat(count("select count(*) from rh_assistant_run where session_id = ?", sessionId)).isZero();
        assertThat(chunkedStreamingProviderClient.callsFor(model.modelCode())).isEmpty();
        assertAccount(owner, "100.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void cancelledRunningStreamDoesNotSettleOrWriteReplyOnLateCompletion() throws Exception {
        TestActor actor = createActor("stream-cancel", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(BLOCKING_STREAM_PROTOCOL, "25.0000");
        long sessionId = createSession(actor.caller(), "Stream cancel session");
        blockingStreamingProviderClient.arm();
        try {
            MvcResult result = openStream(
                    actor.caller(),
                    sessionId,
                    completionBody(model.modelCode(), "Cancel stream", "cancel-" + UUID.randomUUID()));
            assertThat(blockingStreamingProviderClient.awaitEntered()).isTrue();
            long runId = latestRunId(sessionId);
            mockMvc.perform(post(
                            API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/cancel", sessionId, runId)
                            .with(actor.caller()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"))
                    .andExpect(jsonPath("$.billingStatus").value("REFUNDED"));
            assertAccount(actor, "100.0000", "0.0000");
            assertLedger(actor, runId, "25.0000", "REFUND", "FREEZE");

            blockingStreamingProviderClient.release();
            List<SseFrame> frames = awaitDone(result);
            String doneData = frames.getLast().data();
            assertThat(readLong(doneData, "$.id")).isEqualTo(runId);
            assertThat((String) JsonPath.read(doneData, "$.status")).isEqualTo("CANCELLED");
            assertThat((String) JsonPath.read(doneData, "$.billingStatus")).isEqualTo("REFUNDED");
            assertThat((Object) JsonPath.read(doneData, "$.assistantMessage")).isNull();
            assertThat(messageSummaries(sessionId)).containsExactly("1:USER:Cancel stream");
            assertAccount(actor, "100.0000", "0.0000");
            assertLedger(actor, runId, "25.0000", "REFUND", "FREEZE");
        } finally {
            blockingStreamingProviderClient.release();
        }
    }

    @Test
    void disconnectedStreamCancelsRunRefundsAndIgnoresLateCompletion() throws Exception {
        TestActor actor = createActor("stream-disconnect", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(BLOCKING_STREAM_PROTOCOL, "25.0000");
        long sessionId = createSession(actor.caller(), "Stream disconnect session");
        int callsBefore = blockingStreamingProviderClient.callCount();
        int interruptsBefore = blockingStreamingProviderClient.interruptCount();
        blockingStreamingProviderClient.arm();
        MvcResult result = null;
        try {
            result = openStream(
                    actor.caller(),
                    sessionId,
                    completionBody(model.modelCode(), "Disconnect stream", "disconnect-" + UUID.randomUUID()));
            assertThat(blockingStreamingProviderClient.awaitEntered()).isTrue();
            long runId = latestRunId(sessionId);
            MockAsyncContext asyncContext = (MockAsyncContext) result.getRequest().getAsyncContext();
            for (AsyncListener listener : List.copyOf(asyncContext.getListeners())) {
                listener.onError(new AsyncEvent(asyncContext, new IOException("client disconnected")));
            }
            await().atMost(Duration.ofSeconds(10))
                    .untilAsserted(() -> assertThat(runState(runId)).isEqualTo("CANCELLED/REFUNDED"));
            await().atMost(Duration.ofSeconds(10))
                    .untilAsserted(() -> assertThat(blockingStreamingProviderClient.interruptCount())
                            .isGreaterThan(interruptsBefore));
            assertThat(jdbcTemplate.queryForObject(
                            "select error_code from rh_assistant_run where id = ?", String.class, runId))
                    .isEqualTo("ASSISTANT_STREAM_DISCONNECTED");
            blockingStreamingProviderClient.release();
            assertThat(blockingStreamingProviderClient.callCount() - callsBefore).isEqualTo(1);
            assertThat(messageSummaries(sessionId)).containsExactly("1:USER:Disconnect stream");
            assertAccount(actor, "100.0000", "0.0000");
            assertLedger(actor, runId, "25.0000", "REFUND", "FREEZE");
        } finally {
            blockingStreamingProviderClient.release();
            if (result != null && result.getRequest().isAsyncStarted()) {
                result.getRequest().getAsyncContext().complete();
            }
        }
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

    private void assertAccount(TestActor actor, String available, String frozen) throws Exception {
        MvcResult result = mockMvc.perform(get(API_PATH + "/billing/account").with(actor.caller()))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        assertThat(readDecimal(body, "$.availableBalance")).isEqualByComparingTo(available);
        assertThat(readDecimal(body, "$.frozenBalance")).isEqualByComparingTo(frozen);
    }

    private void assertLedger(
            TestActor actor, long runId, String expectedAmount, String... expectedChangeTypes) throws Exception {
        MvcResult result = mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=100").with(actor.caller()))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        List<String> changeTypes = JsonPath.read(body, "$.items[*].changeType");
        List<String> matching = new ArrayList<>();
        for (int index = 0; index < changeTypes.size(); index++) {
            Number bizId = JsonPath.read(body, "$.items[" + index + "].bizId");
            if (bizId.longValue() != runId) {
                continue;
            }
            assertThat(JsonPath.read(body, "$.items[" + index + "].bizType").toString())
                    .isEqualTo("ASSISTANT_RUN");
            assertThat(readDecimal(body, "$.items[" + index + "].amount")).isEqualByComparingTo(expectedAmount);
            matching.add(changeTypes.get(index));
        }
        assertThat(matching).containsExactly(expectedChangeTypes);
    }

    private ModelDefinition createModel(String protocol, String unitCost) {
        Instant now = Instant.now();
        String suffix = UUID.randomUUID().toString().replace("-", "");
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix,
                "Streaming test provider",
                protocol,
                "http://provider.invalid",
                null,
                true,
                now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "model-" + suffix,
                "Streaming test model",
                "TEXT",
                new BigDecimal(unitCost),
                true,
                now));
        return new ModelDefinition(model.getModelCode());
    }

    private String getRunBody(TestActor actor, long sessionId, long runId) throws Exception {
        return mockMvc.perform(
                        get(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}", sessionId, runId)
                                .with(actor.caller()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private long latestRunId(long sessionId) {
        Long runId = jdbcTemplate.queryForObject(
                "select coalesce(max(id), 0) from rh_assistant_run where session_id = ?", Long.class, sessionId);
        assertThat(runId).isNotNull();
        return runId;
    }

    private String runState(long runId) {
        return jdbcTemplate.queryForObject(
                "select concat(status, '/', billing_status) from rh_assistant_run where id = ?",
                String.class,
                runId);
    }

    private List<String> messageSummaries(long sessionId) {
        return jdbcTemplate.queryForList(
                "select concat(seq, ':', role, ':', content) from rh_assistant_message "
                        + "where session_id = ? order by seq",
                String.class,
                sessionId);
    }

    private int count(String sql, long sessionId) {
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, sessionId);
        assertThat(count).isNotNull();
        return count;
    }

    private MvcResult openStream(RequestPostProcessor caller, long sessionId, String body) throws Exception {
        return mockMvc.perform(post(STREAM_PATH, sessionId)
                        .with(caller)
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
    }

    private static List<SseFrame> awaitDone(MvcResult result) {
        AtomicReference<List<SseFrame>> captured = new AtomicReference<>();
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            List<SseFrame> frames = sseFrames(result);
            assertThat(frames).hasSizeGreaterThanOrEqualTo(2);
            assertThat(frames.getLast().event()).isEqualTo("done");
            captured.set(frames);
        });
        return captured.get();
    }

    private static List<SseFrame> sseFrames(MvcResult result) {
        String content = new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        List<SseFrame> frames = new ArrayList<>();
        String[] blocks = content.split("\n\n", -1);
        int completeBlocks = content.endsWith("\n\n") ? blocks.length : blocks.length - 1;
        for (int index = 0; index < completeBlocks; index++) {
            String block = blocks[index];
            if (block.isEmpty()) {
                continue;
            }
            String event = null;
            StringBuilder data = new StringBuilder();
            for (String line : block.split("\n")) {
                if (line.startsWith("event:")) {
                    event = line.substring("event:".length()).trim();
                } else if (line.startsWith("data:")) {
                    String value = line.substring("data:".length());
                    if (value.startsWith(" ")) {
                        value = value.substring(1);
                    }
                    if (data.length() > 0) {
                        data.append('\n');
                    }
                    data.append(value);
                }
            }
            if (event != null || data.length() > 0) {
                frames.add(new SseFrame(event, data.toString()));
            }
        }
        return frames;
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

    private record RecordedStreamCall(TextProviderRequest request, boolean transactionActive, String runStateAtCall) {
    }

    private record SseFrame(String event, String data) {
    }

    @TestConfiguration
    static class TestStreamingProviderConfiguration {
        @Bean
        ChunkedStreamingTextProviderClient chunkedStreamingTextProviderClient(JdbcTemplate jdbcTemplate) {
            return new ChunkedStreamingTextProviderClient(jdbcTemplate);
        }

        @Bean
        FailingStreamingTextProviderClient failingStreamingTextProviderClient() {
            return new FailingStreamingTextProviderClient();
        }

        @Bean
        OverlongStreamingTextProviderClient overlongStreamingTextProviderClient() {
            return new OverlongStreamingTextProviderClient();
        }

        @Bean
        BlockingStreamingTextProviderClient blockingStreamingTextProviderClient() {
            return new BlockingStreamingTextProviderClient();
        }
    }

    static final class ChunkedStreamingTextProviderClient implements StreamingTextProviderClient {
        private final JdbcTemplate jdbcTemplate;
        private final List<RecordedStreamCall> calls = new CopyOnWriteArrayList<>();

        ChunkedStreamingTextProviderClient(JdbcTemplate jdbcTemplate) {
            this.jdbcTemplate = jdbcTemplate;
        }

        @Override
        public String protocol() {
            return STREAM_PROTOCOL;
        }

        @Override
        public TextProviderResult stream(TextProviderRequest request, DeltaListener deltaListener) {
            String runState = jdbcTemplate.queryForObject(
                    "select concat(status, '/', billing_status) from rh_assistant_run "
                            + "where model_code = ? order by id desc limit 1",
                    String.class,
                    request.modelCode());
            calls.add(new RecordedStreamCall(
                    request, TransactionSynchronizationManager.isActualTransactionActive(), runState));
            String lastContent = request.messages().getLast().content();
            String prefix = "Echo ";
            deltaListener.onDelta(prefix);
            deltaListener.onDelta(lastContent.substring(0, Math.min(3, lastContent.length())));
            if (lastContent.length() > 3) {
                deltaListener.onDelta(lastContent.substring(3));
            }
            return new TextProviderResult(prefix + lastContent);
        }

        List<RecordedStreamCall> callsFor(String modelCode) {
            return calls.stream()
                    .filter(call -> call.request().modelCode().equals(modelCode))
                    .toList();
        }
    }

    static final class FailingStreamingTextProviderClient implements StreamingTextProviderClient {
        private final AtomicInteger callCount = new AtomicInteger();

        @Override
        public String protocol() {
            return FAILING_STREAM_PROTOCOL;
        }

        @Override
        public TextProviderResult stream(TextProviderRequest request, DeltaListener deltaListener) {
            callCount.incrementAndGet();
            deltaListener.onDelta("Partial ");
            throw new TextProviderException("TEST_STREAM_FAILED", "Test streaming provider failed.");
        }

        int callCount() {
            return callCount.get();
        }
    }

    static final class OverlongStreamingTextProviderClient implements StreamingTextProviderClient {
        private final AtomicInteger callCount = new AtomicInteger();

        @Override
        public String protocol() {
            return OVERLONG_STREAM_PROTOCOL;
        }

        @Override
        public TextProviderResult stream(TextProviderRequest request, DeltaListener deltaListener) {
            callCount.incrementAndGet();
            String firstChunk = "a".repeat(60_000);
            String secondChunk = "b".repeat(40_001);
            deltaListener.onDelta(firstChunk);
            deltaListener.onDelta(secondChunk);
            return new TextProviderResult(firstChunk + secondChunk);
        }

        int callCount() {
            return callCount.get();
        }
    }

    static final class BlockingStreamingTextProviderClient implements StreamingTextProviderClient {
        private final AtomicInteger callCount = new AtomicInteger();
        private final AtomicInteger interruptCount = new AtomicInteger();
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

        int interruptCount() {
            return interruptCount.get();
        }

        @Override
        public String protocol() {
            return BLOCKING_STREAM_PROTOCOL;
        }

        @Override
        public TextProviderResult stream(TextProviderRequest request, DeltaListener deltaListener) {
            callCount.incrementAndGet();
            entered.countDown();
            try {
                if (!release.await(15, TimeUnit.SECONDS)) {
                    throw new TextProviderException(
                            "TEST_STREAM_BLOCK_TIMEOUT", "Blocking streaming provider was not released.");
                }
            } catch (InterruptedException exception) {
                interruptCount.incrementAndGet();
                Thread.currentThread().interrupt();
                throw new TextProviderException(
                        "TEST_STREAM_INTERRUPTED", "Blocking streaming provider was interrupted.", exception);
            }
            deltaListener.onDelta("Late ");
            deltaListener.onDelta("reply");
            return new TextProviderResult("Late reply");
        }
    }
}
