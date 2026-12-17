package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.assistant.service.AssistantStreamBroker;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.provider.core.text.StreamCancellationToken;
import com.righthand.provider.core.text.StreamingTextProviderClient;
import com.righthand.provider.core.text.TextProviderException;
import com.righthand.provider.core.text.TextProviderMessage;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import jakarta.servlet.AsyncEvent;
import jakarta.servlet.AsyncListener;
import com.sun.net.httpserver.HttpServer;
import java.io.Closeable;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(AssistantStreamResumeIntegrationTest.TestStreamingResumeConfiguration.class)
class AssistantStreamResumeIntegrationTest {
    private static final String STREAM_PATH = API_PATH + "/assistant/sessions/{sessionId}/completions/stream";
    private static final String RESUME_PATH = API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/events/stream";
    private static final String RESUME_PROTOCOL = "test-resume-stream";
    private static final String MANY_DELTAS_PROTOCOL = "test-resume-many-stream";
    private static final String CONTROLLED_PROTOCOL = "test-resume-controlled-stream";
    private static final String CANCELLABLE_PROTOCOL = "test-resume-cancellable-stream";
    private static final int MANY_DELTA_COUNT = 101;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ModelProviderRepository providerRepository;

    @Autowired
    private AiModelRepository modelRepository;

    @Autowired
    private AssistantStreamBroker streamBroker;

    @Autowired
    private ControlledStreamingTextProviderClient controlledStreamingProviderClient;

    @Autowired
    private CancellableStreamingTextProviderClient cancellableStreamingProviderClient;

    @Autowired
    private List<StreamingTextProviderClient> streamingProviderClients;

    @Test
    void streamPersistsDeltasAndTerminalResumeReplaysWithAfterSeqAndLastEventId() throws Exception {
        TestActor actor = createActor("resume-history", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(RESUME_PROTOCOL, "10.0000");
        long sessionId = createSession(actor.caller(), "Resume history session");
        String body = completionBody(model.modelCode(), "History", "resume-history-" + UUID.randomUUID());

        MvcResult original = openCompletion(actor.caller(), sessionId, body);
        List<SseFrame> frames = awaitDone(original);
        long runId = readLong(frames.getFirst().data(), "$.runId");
        assertThat(frames)
                .extracting(SseFrame::event)
                .containsExactly("start", "delta", "delta", "delta", "done");
        assertThat(deltaRows(runId))
                .extracting(row -> ((Number) row.get("seq")).longValue())
                .containsExactly(1L, 2L, 3L);
        assertThat(deltaRows(runId))
                .extracting(row -> (String) row.get("delta"))
                .containsExactly("Reply ", "for ", "History");
        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from rh_assistant_stream_delta where run_id = ?", Integer.class, runId))
                .isEqualTo(3);

        String path = resumePath(sessionId, runId);
        MvcResult fromSeq = openResume(path, actor.caller(), "1", null);
        List<SseFrame> resumed = awaitDone(fromSeq);
        assertThat(resumed).extracting(SseFrame::event).containsExactly("delta", "delta", "done");
        assertThat(resumed).extracting(SseFrame::id).containsExactly("2", "3", null);
        assertThat(resumed.subList(0, 2))
                .extracting(frame -> (String) JsonPath.read(frame.data(), "$.delta"))
                .containsExactly("for ", "History");
        assertThat(resumed.subList(0, 2))
                .extracting(frame -> readLong(frame.data(), "$.runId"))
                .containsExactly(runId, runId);
        assertThat((Map<String, Object>) JsonPath.read(resumed.getLast().data(), "$"))
                .isEqualTo(JsonPath.read(getRunBody(actor, sessionId, runId), "$"));

        MvcResult headerResumed = openResume(path, actor.caller(), "0", "1");
        List<SseFrame> headerFrames = awaitDone(headerResumed);
        assertThat(headerFrames).extracting(SseFrame::event).containsExactly("delta", "delta", "done");
        assertThat(headerFrames).extracting(SseFrame::id).containsExactly("2", "3", null);

        MvcResult full = openResume(path, actor.caller(), "0", null);
        List<SseFrame> fullFrames = awaitDone(full);
        assertThat(fullFrames).extracting(SseFrame::id).containsExactly("1", "2", "3", null);
        assertThat(fullFrames.subList(0, 3))
                .extracting(frame -> (String) JsonPath.read(frame.data(), "$.delta"))
                .containsExactly("Reply ", "for ", "History");

        MvcResult beyond = openResume(path, actor.caller(), "99", null);
        List<SseFrame> beyondFrames = awaitDone(beyond);
        assertThat(beyondFrames).extracting(SseFrame::event).containsExactly("done");
        assertThat((String) JsonPath.read(beyondFrames.getFirst().data(), "$.status")).isEqualTo("SUCCEEDED");

        MvcResult replay = openCompletion(actor.caller(), sessionId, body);
        List<SseFrame> replayFrames = awaitDone(replay);
        assertThat(replayFrames).extracting(SseFrame::event).containsExactly("start", "done");
        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from rh_assistant_stream_delta where run_id = ?", Integer.class, runId))
                .isEqualTo(3);

        emitCompletion(original);
        emitCompletion(full);
        assertThat(runState(runId)).isEqualTo("SUCCEEDED/SETTLED");
        assertThat(messageSummaries(sessionId)).containsExactly(
                "1:USER:History",
                "2:ASSISTANT:Reply for History");
        assertAccount(actor, "90.0000", "0.0000");
        assertLedger(actor, runId, "10.0000", "SETTLE", "FREEZE");
    }

    @Test
    void terminalResumeReplaysAllDeltaPagesInSequence() throws Exception {
        TestActor actor = createActor("resume-pages", "assistant:read", "assistant:write");
        ModelDefinition model = createModel(MANY_DELTAS_PROTOCOL, "0.0000");
        long sessionId = createSession(actor.caller(), "Resume pages session");
        MvcResult original = openCompletion(
                actor.caller(),
                sessionId,
                completionBody(model.modelCode(), "Many", "resume-pages-" + UUID.randomUUID()));
        List<SseFrame> frames = awaitDone(original);
        long runId = readLong(frames.getFirst().data(), "$.runId");
        assertThat(frames).hasSize(MANY_DELTA_COUNT + 2);
        List<Long> seqs = jdbcTemplate.queryForList(
                "select seq from rh_assistant_stream_delta where run_id = ? order by seq", Long.class, runId);
        assertThat(seqs).hasSize(MANY_DELTA_COUNT);
        assertThat(seqs.getFirst()).isEqualTo(1L);
        assertThat(seqs.getLast()).isEqualTo((long) MANY_DELTA_COUNT);

        MvcResult resumed = openResume(resumePath(sessionId, runId), actor.caller(), "0", null);
        List<SseFrame> resumedFrames = awaitDone(resumed);
        assertThat(resumedFrames).hasSize(MANY_DELTA_COUNT + 1);
        assertThat(resumedFrames.getLast().event()).isEqualTo("done");
        for (int index = 0; index < MANY_DELTA_COUNT; index++) {
            SseFrame frame = resumedFrames.get(index);
            assertThat(frame.event()).isEqualTo("delta");
            assertThat(frame.id()).isEqualTo(Long.toString(index + 1L));
            assertThat((String) JsonPath.read(frame.data(), "$.delta")).isEqualTo("d");
        }

        MvcResult tail = openResume(resumePath(sessionId, runId), actor.caller(), "95", null);
        List<SseFrame> tailFrames = awaitDone(tail);
        assertThat(tailFrames).hasSize(7);
        assertThat(tailFrames.subList(0, 6)).extracting(SseFrame::id)
                .containsExactly("96", "97", "98", "99", "100", "101");
        assertThat(tailFrames.getLast().event()).isEqualTo("done");
    }

    @Test
    void liveResumeReplaysCommittedDeltasThenStreamsAppendedDeltasToDone() throws Exception {
        TestActor actor = createActor("resume-live", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(CONTROLLED_PROTOCOL, "10.0000");
        long sessionId = createSession(actor.caller(), "Resume live session");
        controlledStreamingProviderClient.arm();
        MvcResult original = null;
        MvcResult resume = null;
        try {
            original = openCompletion(
                    actor.caller(),
                    sessionId,
                    completionBody(model.modelCode(), "Live", "resume-live-" + UUID.randomUUID()));
            assertThat(controlledStreamingProviderClient.awaitFirstDeltaEmitted()).isTrue();
            long runId = latestRunId(sessionId);
            assertThat(runState(runId)).isEqualTo("RUNNING/FROZEN");
            assertThat(deltaContents(runId)).containsExactly("First ");

            resume = openResume(resumePath(sessionId, runId), actor.caller(), "0", null);
            MvcResult openedResume = resume;
            awaitFrames(openedResume, current -> {
                assertThat(current).hasSize(1);
                assertThat(current.getFirst().event()).isEqualTo("delta");
                assertThat(current.getFirst().id()).isEqualTo("1");
                assertThat((String) JsonPath.read(current.getFirst().data(), "$.delta")).isEqualTo("First ");
            });
            assertThat(streamBroker.subscriberCount(runId)).isEqualTo(1);

            controlledStreamingProviderClient.release();
            List<SseFrame> resumed = awaitDone(openedResume);
            assertThat(resumed).extracting(SseFrame::event)
                    .containsExactly("delta", "delta", "delta", "done");
            assertThat(resumed).extracting(SseFrame::id).containsExactly("1", "2", "3", null);
            assertThat(resumed.subList(0, 3))
                    .extracting(frame -> (String) JsonPath.read(frame.data(), "$.delta"))
                    .containsExactly("First ", "second ", "third");
            assertThat((String) JsonPath.read(resumed.getLast().data(), "$.status")).isEqualTo("SUCCEEDED");

            List<SseFrame> originalFrames = awaitDone(original);
            assertThat((String) JsonPath.read(originalFrames.getLast().data(), "$.status"))
                    .isEqualTo("SUCCEEDED");
            await().atMost(Duration.ofSeconds(10))
                    .untilAsserted(() -> assertThat(streamBroker.subscriberCount(runId)).isZero());
            assertThat(deltaContents(runId)).containsExactly("First ", "second ", "third");
            assertThat(runState(runId)).isEqualTo("SUCCEEDED/SETTLED");
            assertThat(messageSummaries(sessionId)).containsExactly(
                    "1:USER:Live",
                    "2:ASSISTANT:First second third");
            assertAccount(actor, "90.0000", "0.0000");
        } finally {
            controlledStreamingProviderClient.release();
            completeAsync(original);
            completeAsync(resume);
        }
    }

    @Test
    void resumePreflightEnforcesPermissionsOwnershipAndCursorValidation() throws Exception {
        TestActor owner = createActor("resume-owner", "assistant:read", "assistant:write", "billing:read");
        TestActor foreign = createActor("resume-foreign", "assistant:read");
        TestActor noRead = createActor("resume-no-read", "assistant:write");
        ModelDefinition model = createModel(RESUME_PROTOCOL, "0.0000");
        long sessionId = createSession(owner.caller(), "Resume access session");
        long otherSessionId = createSession(owner.caller(), "Resume other session");
        MvcResult original = openCompletion(
                owner.caller(),
                sessionId,
                completionBody(model.modelCode(), "Access", "resume-access-" + UUID.randomUUID()));
        List<SseFrame> frames = awaitDone(original);
        long runId = readLong(frames.getFirst().data(), "$.runId");
        String path = resumePath(sessionId, runId);

        mockMvc.perform(get(path).accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(path).with(noRead.caller()).accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(path).with(foreign.caller()).accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_ACCESS_DENIED"));
        mockMvc.perform(get(RESUME_PATH, sessionId, runId + 100000L)
                        .with(owner.caller())
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("ASSISTANT_RUN_NOT_FOUND"));
        mockMvc.perform(get(path).with(owner.caller()).param("afterSeq", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_AFTER_SEQ"));
        mockMvc.perform(get(path).with(owner.caller()).header("Last-Event-ID", "invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LAST_EVENT_ID"));
        mockMvc.perform(get(path).with(owner.caller()).header("Last-Event-ID", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LAST_EVENT_ID"));
        mockMvc.perform(get(path)
                        .with(owner.caller())
                        .param("afterSeq", "0")
                        .header("Last-Event-ID", "invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LAST_EVENT_ID"));
        mockMvc.perform(get(RESUME_PATH, otherSessionId, runId).with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_RUN_NOT_FOUND"));
        assertThat(streamBroker.subscriberCount(runId)).isZero();
    }

    @Test
    void disconnectOnCompletionStreamCancelsRunRefundsAndDiscardsLateResult() throws Exception {
        TestActor actor = createActor("resume-disconnect", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(CANCELLABLE_PROTOCOL, "25.0000");
        long sessionId = createSession(actor.caller(), "Resume disconnect session");
        cancellableStreamingProviderClient.arm();
        MvcResult result = null;
        try {
            result = openCompletion(
                    actor.caller(),
                    sessionId,
                    completionBody(model.modelCode(), "Disconnect", "resume-disconnect-" + UUID.randomUUID()));
            assertThat(cancellableStreamingProviderClient.awaitStarted()).isTrue();
            long runId = latestRunId(sessionId);
            await().atMost(Duration.ofSeconds(10))
                    .untilAsserted(() -> assertThat(deltaContents(runId)).containsExactly("Before "));
            assertThat(runState(runId)).isEqualTo("RUNNING/FROZEN");

            emitError(result);
            await().atMost(Duration.ofSeconds(10))
                    .untilAsserted(() -> assertThat(runState(runId)).isEqualTo("CANCELLED/REFUNDED"));
            await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
                assertThat(cancellableStreamingProviderClient.cancelSignalled()).isTrue();
                assertThat(cancellableStreamingProviderClient.interrupted()).isTrue();
            });
            assertThat(runErrorCode(runId)).isEqualTo("ASSISTANT_STREAM_DISCONNECTED");
            assertThat(messageSummaries(sessionId)).containsExactly("1:USER:Disconnect");
            assertAccount(actor, "100.0000", "0.0000");
            assertLedger(actor, runId, "25.0000", "REFUND", "FREEZE");

            cancellableStreamingProviderClient.releaseLate();
            await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
                assertThat(cancellableStreamingProviderClient.lateListenerRejected()).isTrue();
                assertThat(cancellableStreamingProviderClient.lateResultReturned()).isTrue();
            });
            assertThat(deltaContents(runId)).containsExactly("Before ");
            assertThat(messageSummaries(sessionId)).containsExactly("1:USER:Disconnect");
            assertThat(runState(runId)).isEqualTo("CANCELLED/REFUNDED");
            assertAccount(actor, "100.0000", "0.0000");
            assertLedger(actor, runId, "25.0000", "REFUND", "FREEZE");
        } finally {
            cancellableStreamingProviderClient.releaseLate();
            completeAsync(result);
        }
    }

    @Test
    void disconnectOnResumeStreamCancelsRunningRunAndProvider() throws Exception {
        TestActor actor = createActor("resume-close", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(CANCELLABLE_PROTOCOL, "25.0000");
        long sessionId = createSession(actor.caller(), "Resume disconnect resume session");
        cancellableStreamingProviderClient.arm();
        MvcResult original = null;
        MvcResult resume = null;
        try {
            original = openCompletion(
                    actor.caller(),
                    sessionId,
                    completionBody(model.modelCode(), "Resume close", "resume-close-" + UUID.randomUUID()));
            assertThat(cancellableStreamingProviderClient.awaitStarted()).isTrue();
            await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                    assertThat(jdbcTemplate.queryForObject(
                            "select count(*) from rh_assistant_stream_delta where run_id = ?",
                            Integer.class,
                            latestRunId(sessionId))).isEqualTo(1));
            long runId = latestRunId(sessionId);

            resume = openResume(resumePath(sessionId, runId), actor.caller(), "0", null);
            MvcResult openedResume = resume;
            awaitFrames(openedResume, current -> {
                assertThat(current).hasSize(1);
                assertThat(current.getFirst().id()).isEqualTo("1");
                assertThat(current.getFirst().event()).isEqualTo("delta");
            });

            emitError(openedResume);
            await().atMost(Duration.ofSeconds(10))
                    .untilAsserted(() -> assertThat(runState(runId)).isEqualTo("CANCELLED/REFUNDED"));
            await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
                assertThat(cancellableStreamingProviderClient.cancelSignalled()).isTrue();
                assertThat(cancellableStreamingProviderClient.interrupted()).isTrue();
                assertThat(streamBroker.subscriberCount(runId)).isZero();
            });
            assertThat(runErrorCode(runId)).isEqualTo("ASSISTANT_STREAM_DISCONNECTED");
            assertAccount(actor, "100.0000", "0.0000");
            assertLedger(actor, runId, "25.0000", "REFUND", "FREEZE");

            cancellableStreamingProviderClient.releaseLate();
            await().atMost(Duration.ofSeconds(10))
                    .untilAsserted(() -> assertThat(cancellableStreamingProviderClient.lateResultReturned()).isTrue());
            List<SseFrame> originalFrames = awaitDone(original);
            assertThat((String) JsonPath.read(originalFrames.getLast().data(), "$.status"))
                    .isEqualTo("CANCELLED");
            assertThat((String) JsonPath.read(originalFrames.getLast().data(), "$.billingStatus"))
                    .isEqualTo("REFUNDED");
            assertThat((String) JsonPath.read(originalFrames.getLast().data(), "$.errorCode"))
                    .isEqualTo("ASSISTANT_STREAM_DISCONNECTED");
            assertThat(deltaContents(runId)).containsExactly("Before ");
            assertThat(messageSummaries(sessionId)).containsExactly("1:USER:Resume close");
            assertAccount(actor, "100.0000", "0.0000");
            assertLedger(actor, runId, "25.0000", "REFUND", "FREEZE");
        } finally {
            cancellableStreamingProviderClient.releaseLate();
            completeAsync(original);
            completeAsync(resume);
        }
    }

    @Test
    void normalCompletionEmitterCallbackDoesNotCancelSucceededRun() throws Exception {
        TestActor actor = createActor("resume-normal", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(RESUME_PROTOCOL, "10.0000");
        long sessionId = createSession(actor.caller(), "Resume normal session");
        MvcResult original = openCompletion(
                actor.caller(),
                sessionId,
                completionBody(model.modelCode(), "Normal", "resume-normal-" + UUID.randomUUID()));
        List<SseFrame> frames = awaitDone(original);
        long runId = readLong(frames.getFirst().data(), "$.runId");
        assertThat(runState(runId)).isEqualTo("SUCCEEDED/SETTLED");

        emitCompletion(original);
        MvcResult resumed = openResume(resumePath(sessionId, runId), actor.caller(), "0", null);
        awaitDone(resumed);
        emitCompletion(resumed);
        emitError(original);
        assertThat(runState(runId)).isEqualTo("SUCCEEDED/SETTLED");
        assertThat(runErrorCode(runId)).isNull();
        assertThat(messageSummaries(sessionId)).containsExactly(
                "1:USER:Normal",
                "2:ASSISTANT:Reply for Normal");
        assertAccount(actor, "90.0000", "0.0000");
        assertLedger(actor, runId, "10.0000", "SETTLE", "FREEZE");
    }

    @Test
    void resumeOfStaleRunningRunRecoversTimeoutAndEndsStreamWithFailedDone() throws Exception {
        TestActor actor = createActor("resume-stale", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(CANCELLABLE_PROTOCOL, "25.0000");
        long sessionId = createSession(actor.caller(), "Resume stale session");
        cancellableStreamingProviderClient.arm();
        MvcResult original = null;
        MvcResult resume = null;
        try {
            original = openCompletion(
                    actor.caller(),
                    sessionId,
                    completionBody(model.modelCode(), "Stale", "resume-stale-" + UUID.randomUUID()));
            assertThat(cancellableStreamingProviderClient.awaitStarted()).isTrue();
            long runId = latestRunId(sessionId);
            await().atMost(Duration.ofSeconds(10))
                    .untilAsserted(() -> assertThat(deltaContents(runId)).containsExactly("Before "));
            backdateRun(runId, Instant.now().minusSeconds(3600));

            resume = openResume(resumePath(sessionId, runId), actor.caller(), "0", null);
            List<SseFrame> resumed = awaitDone(resume);
            assertThat(resumed).extracting(SseFrame::event).containsExactly("delta", "done");
            assertThat(resumed.getFirst().id()).isEqualTo("1");
            assertThat((String) JsonPath.read(resumed.getLast().data(), "$.status")).isEqualTo("FAILED");
            assertThat((String) JsonPath.read(resumed.getLast().data(), "$.billingStatus")).isEqualTo("REFUNDED");
            assertThat((String) JsonPath.read(resumed.getLast().data(), "$.errorCode"))
                    .isEqualTo("ASSISTANT_RUN_TIMEOUT");
            assertThat(runState(runId)).isEqualTo("FAILED/REFUNDED");
            assertAccount(actor, "100.0000", "0.0000");
            assertLedger(actor, runId, "25.0000", "REFUND", "FREEZE");

            cancellableStreamingProviderClient.releaseLate();
            await().atMost(Duration.ofSeconds(10))
                    .untilAsserted(() -> assertThat(cancellableStreamingProviderClient.lateResultReturned()).isTrue());
            List<SseFrame> originalFrames = awaitDone(original);
            assertThat((String) JsonPath.read(originalFrames.getLast().data(), "$.status")).isEqualTo("FAILED");
            assertThat((String) JsonPath.read(originalFrames.getLast().data(), "$.errorCode"))
                    .isEqualTo("ASSISTANT_RUN_TIMEOUT");
            assertThat(deltaContents(runId)).containsExactly("Before ");
            assertThat(messageSummaries(sessionId)).containsExactly("1:USER:Stale");
            assertAccount(actor, "100.0000", "0.0000");
            assertLedger(actor, runId, "25.0000", "REFUND", "FREEZE");
        } finally {
            cancellableStreamingProviderClient.releaseLate();
            completeAsync(original);
            completeAsync(resume);
        }
    }

    @Test
    void openAiCompatibleAdapterCancelsBlockingReadWhenTokenIsCancelled() throws Exception {
        StreamingTextProviderClient client = streamingProviderClients.stream()
                .filter(candidate -> candidate.protocol().equals("openai-compatible-text"))
                .findFirst()
                .orElseThrow();
        CountDownLatch firstDeltaReceived = new CountDownLatch(1);
        CountDownLatch finishResponse = new CountDownLatch(1);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                body.write(("data: {\"choices\":[{\"delta\":{\"content\":\"Hello\"}}]}\n\n")
                        .getBytes(StandardCharsets.UTF_8));
                body.flush();
                try {
                    finishResponse.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                }
            }
        });
        server.start();
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        ManualCancellationToken cancellationToken = new ManualCancellationToken();
        try {
            Future<TextProviderResult> future = executor.submit(() -> client.stream(
                    new TextProviderRequest(
                            "openai",
                            "http://127.0.0.1:" + server.getAddress().getPort() + "/v1",
                            "test-api-key",
                            "gpt-resume-test",
                            List.of(new TextProviderMessage("user", "Hi"))),
                    delta -> {
                        assertThat(delta).isEqualTo("Hello");
                        firstDeltaReceived.countDown();
                    },
                    cancellationToken));
            assertThat(firstDeltaReceived.await(5, TimeUnit.SECONDS)).isTrue();
            cancellationToken.cancel();
            assertThatThrownBy(() -> future.get(5, TimeUnit.SECONDS))
                    .isInstanceOfSatisfying(ExecutionException.class, exception ->
                            assertThat(exception.getCause())
                                    .isInstanceOfSatisfying(TextProviderException.class, providerException ->
                                            assertThat(providerException.code())
                                                    .isEqualTo("PROVIDER_STREAM_CANCELLED")));
        } finally {
            finishResponse.countDown();
            executor.shutdownNow();
            server.stop(0);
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
                "Resume test provider",
                protocol,
                "http://provider.invalid",
                null,
                true,
                now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "model-" + suffix,
                "Resume test model",
                "TEXT",
                new BigDecimal(unitCost),
                true,
                now));
        return new ModelDefinition(model.getModelCode());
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

    private String runErrorCode(long runId) {
        return jdbcTemplate.queryForObject(
                "select error_code from rh_assistant_run where id = ?", String.class, runId);
    }

    private List<String> deltaContents(long runId) {
        return jdbcTemplate.queryForList(
                "select delta from rh_assistant_stream_delta where run_id = ? order by seq",
                String.class,
                runId);
    }

    private List<Map<String, Object>> deltaRows(long runId) {
        return jdbcTemplate.queryForList(
                "select seq, delta from rh_assistant_stream_delta where run_id = ? order by seq", runId);
    }

    private List<String> messageSummaries(long sessionId) {
        return jdbcTemplate.queryForList(
                "select concat(seq, ':', role, ':', content) from rh_assistant_message "
                        + "where session_id = ? order by seq",
                String.class,
                sessionId);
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

    private void backdateRun(long runId, Instant updatedAt) {
        int updated = jdbcTemplate.update(
                "update rh_assistant_run set updated_at = ? where id = ?",
                OffsetDateTime.ofInstant(updatedAt, ZoneOffset.UTC),
                runId);
        assertThat(updated).isEqualTo(1);
    }

    private static String resumePath(long sessionId, long runId) {
        return API_PATH + "/assistant/sessions/" + sessionId + "/runs/" + runId + "/events/stream";
    }

    private MvcResult openCompletion(RequestPostProcessor caller, long sessionId, String body) throws Exception {
        return mockMvc.perform(post(STREAM_PATH, sessionId)
                        .with(caller)
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andReturn();
    }

    private MvcResult openResume(
            String path, RequestPostProcessor caller, String afterSeq, String lastEventId) throws Exception {
        MockHttpServletRequestBuilder request = get(path).with(caller).accept(MediaType.TEXT_EVENT_STREAM);
        if (afterSeq != null) {
            request.param("afterSeq", afterSeq);
        }
        if (lastEventId != null) {
            request.header("Last-Event-ID", lastEventId);
        }
        return mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andReturn();
    }

    private static void completeAsync(MvcResult result) {
        if (result != null && result.getRequest().isAsyncStarted()) {
            result.getRequest().getAsyncContext().complete();
        }
    }

    private static void emitError(MvcResult result) throws IOException {
        MockAsyncContext asyncContext = (MockAsyncContext) result.getRequest().getAsyncContext();
        for (AsyncListener listener : List.copyOf(asyncContext.getListeners())) {
            listener.onError(new AsyncEvent(asyncContext, new IOException("client disconnected")));
        }
    }

    private static void emitCompletion(MvcResult result) throws IOException {
        MockAsyncContext asyncContext = (MockAsyncContext) result.getRequest().getAsyncContext();
        for (AsyncListener listener : List.copyOf(asyncContext.getListeners())) {
            listener.onComplete(new AsyncEvent(asyncContext));
        }
    }

    private static List<SseFrame> awaitDone(MvcResult result) {
        AtomicReference<List<SseFrame>> captured = new AtomicReference<>();
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            List<SseFrame> frames = sseFrames(result);
            assertThat(frames).isNotEmpty();
            assertThat(frames.getLast().event()).isEqualTo("done");
            captured.set(frames);
        });
        return captured.get();
    }

    private static void awaitFrames(MvcResult result, Consumer<List<SseFrame>> assertions) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertions.accept(sseFrames(result)));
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
            String id = null;
            String event = null;
            StringBuilder data = new StringBuilder();
            for (String line : block.split("\n")) {
                if (line.startsWith("id:")) {
                    id = line.substring("id:".length()).trim();
                } else if (line.startsWith("event:")) {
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
                frames.add(new SseFrame(id, event, data.toString()));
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

    private record SseFrame(String id, String event, String data) {
    }

    @TestConfiguration
    static class TestStreamingResumeConfiguration {
        @Bean
        ImmediateStreamingTextProviderClient immediateStreamingTextProviderClient() {
            return new ImmediateStreamingTextProviderClient();
        }

        @Bean
        ManyDeltasStreamingTextProviderClient manyDeltasStreamingTextProviderClient() {
            return new ManyDeltasStreamingTextProviderClient();
        }

        @Bean
        ControlledStreamingTextProviderClient controlledStreamingTextProviderClient() {
            return new ControlledStreamingTextProviderClient();
        }

        @Bean
        CancellableStreamingTextProviderClient cancellableStreamingTextProviderClient() {
            return new CancellableStreamingTextProviderClient();
        }
    }

    static final class ManualCancellationToken implements StreamCancellationToken {
        private final AtomicBoolean cancelled = new AtomicBoolean();
        private final List<Closeable> actions = new CopyOnWriteArrayList<>();

        void cancel() {
            if (cancelled.compareAndSet(false, true)) {
                for (Closeable action : List.copyOf(actions)) {
                    close(action);
                }
                actions.clear();
            }
        }

        @Override
        public boolean isCancelled() {
            return cancelled.get();
        }

        @Override
        public void onCancel(Closeable action) {
            actions.add(action);
            if (cancelled.get() && actions.remove(action)) {
                close(action);
            }
        }

        private static void close(Closeable action) {
            try {
                action.close();
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }
    }

    static final class ImmediateStreamingTextProviderClient implements StreamingTextProviderClient {
        @Override
        public String protocol() {
            return RESUME_PROTOCOL;
        }

        @Override
        public TextProviderResult stream(TextProviderRequest request, DeltaListener deltaListener) {
            String lastContent = request.messages().getLast().content();
            deltaListener.onDelta("Reply ");
            deltaListener.onDelta("for ");
            deltaListener.onDelta(lastContent);
            return new TextProviderResult("Reply for " + lastContent);
        }
    }

    static final class ManyDeltasStreamingTextProviderClient implements StreamingTextProviderClient {
        @Override
        public String protocol() {
            return MANY_DELTAS_PROTOCOL;
        }

        @Override
        public TextProviderResult stream(TextProviderRequest request, DeltaListener deltaListener) {
            for (int index = 0; index < MANY_DELTA_COUNT; index++) {
                deltaListener.onDelta("d");
            }
            return new TextProviderResult("d".repeat(MANY_DELTA_COUNT));
        }
    }

    static final class ControlledStreamingTextProviderClient implements StreamingTextProviderClient {
        private final AtomicInteger callCount = new AtomicInteger();
        private volatile CountDownLatch firstDeltaEmitted = new CountDownLatch(1);
        private volatile CountDownLatch release = new CountDownLatch(1);

        void arm() {
            firstDeltaEmitted = new CountDownLatch(1);
            release = new CountDownLatch(1);
        }

        boolean awaitFirstDeltaEmitted() throws InterruptedException {
            return firstDeltaEmitted.await(5, TimeUnit.SECONDS);
        }

        void release() {
            release.countDown();
        }

        int callCount() {
            return callCount.get();
        }

        @Override
        public String protocol() {
            return CONTROLLED_PROTOCOL;
        }

        @Override
        public TextProviderResult stream(TextProviderRequest request, DeltaListener deltaListener) {
            callCount.incrementAndGet();
            deltaListener.onDelta("First ");
            firstDeltaEmitted.countDown();
            try {
                if (!release.await(15, TimeUnit.SECONDS)) {
                    throw new TextProviderException(
                            "TEST_STREAM_BLOCK_TIMEOUT", "Controlled streaming provider was not released.");
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new TextProviderException(
                        "TEST_STREAM_INTERRUPTED", "Controlled streaming provider was interrupted.", exception);
            }
            deltaListener.onDelta("second ");
            deltaListener.onDelta("third");
            return new TextProviderResult("First second third");
        }
    }

    static final class CancellableStreamingTextProviderClient implements StreamingTextProviderClient {
        private final AtomicInteger callCount = new AtomicInteger();
        private volatile CountDownLatch started = new CountDownLatch(1);
        private volatile CountDownLatch cancelSignalled = new CountDownLatch(1);
        private volatile CountDownLatch interrupted = new CountDownLatch(1);
        private volatile CountDownLatch releaseLate = new CountDownLatch(1);
        private volatile CountDownLatch lateListenerRejected = new CountDownLatch(1);
        private volatile CountDownLatch lateResultReturned = new CountDownLatch(1);
        private final AtomicBoolean lateRejectionObserved = new AtomicBoolean();

        void arm() {
            started = new CountDownLatch(1);
            cancelSignalled = new CountDownLatch(1);
            interrupted = new CountDownLatch(1);
            releaseLate = new CountDownLatch(1);
            lateListenerRejected = new CountDownLatch(1);
            lateResultReturned = new CountDownLatch(1);
            lateRejectionObserved.set(false);
        }

        boolean awaitStarted() throws InterruptedException {
            return started.await(5, TimeUnit.SECONDS);
        }

        boolean cancelSignalled() {
            return cancelSignalled.getCount() == 0;
        }

        boolean interrupted() {
            return interrupted.getCount() == 0;
        }

        boolean lateListenerRejected() {
            return lateRejectionObserved.get();
        }

        boolean lateResultReturned() {
            return lateResultReturned.getCount() == 0;
        }

        void releaseLate() {
            releaseLate.countDown();
        }

        int callCount() {
            return callCount.get();
        }

        @Override
        public String protocol() {
            return CANCELLABLE_PROTOCOL;
        }

        @Override
        public TextProviderResult stream(TextProviderRequest request, DeltaListener deltaListener) {
            return stream(request, deltaListener, StreamCancellationToken.NONE);
        }

        @Override
        public TextProviderResult stream(
                TextProviderRequest request,
                DeltaListener deltaListener,
                StreamCancellationToken cancellationToken) {
            callCount.incrementAndGet();
            started.countDown();
            cancellationToken.onCancel(cancelSignalled::countDown);
            deltaListener.onDelta("Before ");
            boolean released = false;
            while (!released) {
                try {
                    if (!releaseLate.await(15, TimeUnit.SECONDS)) {
                        throw new TextProviderException(
                                "TEST_STREAM_BLOCK_TIMEOUT", "Cancellable streaming provider was not released.");
                    }
                    released = true;
                } catch (InterruptedException exception) {
                    interrupted.countDown();
                }
            }
            try {
                deltaListener.onDelta("late ");
            } catch (RuntimeException exception) {
                lateRejectionObserved.set(true);
                lateListenerRejected.countDown();
            }
            lateResultReturned.countDown();
            return new TextProviderResult("Before late ");
        }
    }
}
