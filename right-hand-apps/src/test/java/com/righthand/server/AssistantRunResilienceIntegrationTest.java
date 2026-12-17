package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.assistant.service.AssistantCompletionService;
import com.righthand.assistant.service.AssistantRunRecoveryService;
import com.righthand.assistant.service.AssistantRunView;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.provider.core.text.TextProviderClient;
import com.righthand.provider.core.text.TextProviderException;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(AssistantRunResilienceIntegrationTest.TestTextProviderConfiguration.class)
class AssistantRunResilienceIntegrationTest {
    private static final String ECHO_PROTOCOL = "test-text-echo";
    private static final String BLOCKING_PROTOCOL = "test-text-blocking";
    private static final String TIMEOUT_MESSAGE = "Assistant run timed out before completion.";
    private static final String CANCELLED_MESSAGE = "Assistant run was cancelled.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ModelProviderRepository providerRepository;

    @Autowired
    private AiModelRepository modelRepository;

    @Autowired
    private AssistantCompletionService completionService;

    @Autowired
    private AssistantRunRecoveryService recoveryService;

    @Autowired
    private BlockingTextProviderClient blockingTextProviderClient;

    @Test
    void stuckRunningRunTimesOutWithRefundAndIsRecoveredOnce() throws Exception {
        TestActor actor = createActor("resilience-timeout", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(BLOCKING_PROTOCOL, "25.0000");
        long sessionId = createSession(actor.caller(), "Stuck run session");
        LocalPrincipal principal = principal(actor);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            blockingTextProviderClient.arm();
            Future<AssistantRunView> future = executor.submit(() -> completionService.complete(
                    sessionId, model.modelCode(), "Stuck question", "stuck-" + UUID.randomUUID(), principal));
            assertThat(blockingTextProviderClient.awaitEntered()).isTrue();
            long runId = latestRunId(sessionId);
            assertThat(runState(runId)).isEqualTo("RUNNING/FROZEN");

            assertThat(recoveryService.recoverRun(runId)).isFalse();
            recoveryService.recoverStuckRuns();
            assertThat(runState(runId)).isEqualTo("RUNNING/FROZEN");
            assertThat(runErrorCode(runId)).isNull();
            assertAccount(actor, "75.0000", "25.0000");
            assertLedger(actor, runId, "25.0000", "FREEZE");

            backdateRun(runId, Instant.now().minusSeconds(3600));
            assertThat(recoveryService.recoverStuckRuns()).isGreaterThanOrEqualTo(1);

            MvcResult recovered = mockMvc.perform(
                            get(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}", sessionId, runId)
                                    .with(actor.caller()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("FAILED"))
                    .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                    .andExpect(jsonPath("$.errorCode").value("ASSISTANT_RUN_TIMEOUT"))
                    .andExpect(jsonPath("$.errorMessage").value(TIMEOUT_MESSAGE))
                    .andReturn();
            String recoveredBody = recovered.getResponse().getContentAsString();
            assertThat((Object) JsonPath.read(recoveredBody, "$.assistantMessage")).isNull();
            assertThat(readDecimal(recoveredBody, "$.actualCost")).isEqualByComparingTo("0.0000");
            assertThat(readDecimal(recoveredBody, "$.unitCost")).isEqualByComparingTo("25.0000");
            assertAccount(actor, "100.0000", "0.0000");
            assertLedger(actor, runId, "25.0000", "REFUND", "FREEZE");
            assertThat(messageCount(sessionId)).isEqualTo(1);
            assertThat(assistantMessageCount(sessionId)).isZero();

            assertThat(recoveryService.recoverRun(runId)).isFalse();
            recoveryService.recoverStuckRuns();
            assertThat(runState(runId)).isEqualTo("FAILED/REFUNDED");
            assertThat(runErrorCode(runId)).isEqualTo("ASSISTANT_RUN_TIMEOUT");
            assertAccount(actor, "100.0000", "0.0000");
            assertLedger(actor, runId, "25.0000", "REFUND", "FREEZE");
            assertThat(messageCount(sessionId)).isEqualTo(1);

            blockingTextProviderClient.release();
            AssistantRunView late = future.get(10, TimeUnit.SECONDS);
            assertThat(late.id()).isEqualTo(runId);
            assertThat(late.status()).isEqualTo("FAILED");
            assertThat(late.billingStatus()).isEqualTo("REFUNDED");
            assertThat(late.errorCode()).isEqualTo("ASSISTANT_RUN_TIMEOUT");
            assertThat(late.assistantMessage()).isNull();
            assertAccount(actor, "100.0000", "0.0000");
            assertLedger(actor, runId, "25.0000", "REFUND", "FREEZE");
            assertThat(messageCount(sessionId)).isEqualTo(1);
            assertThat(assistantMessageCount(sessionId)).isZero();
        } finally {
            blockingTextProviderClient.release();
            executor.shutdownNow();
        }
    }

    @Test
    void recentRunningAndTerminalRunsAreNotChangedByRecovery() throws Exception {
        TestActor actor = createActor("resilience-untouched", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition echoModel = createModel(ECHO_PROTOCOL, "10.0000");
        ModelDefinition missingModel = createModel("test-text-missing", "5.0000");
        ModelDefinition blockingModel = createModel(BLOCKING_PROTOCOL, "20.0000");
        long sessionId = createSession(actor.caller(), "Untouched session");

        MvcResult succeeded = complete(actor.caller(), sessionId,
                completionBody(echoModel.modelCode(), "Completed", "completed-" + UUID.randomUUID()));
        long succeededRunId = readLong(succeeded.getResponse().getContentAsString(), "$.id");
        MvcResult failed = complete(actor.caller(), sessionId,
                completionBody(missingModel.modelCode(), "Missing provider", "missing-" + UUID.randomUUID()));
        String failedBody = failed.getResponse().getContentAsString();
        long failedRunId = readLong(failedBody, "$.id");
        assertThat(JsonPath.read(failedBody, "$.status").toString()).isEqualTo("FAILED");
        assertThat(JsonPath.read(failedBody, "$.errorCode").toString()).isEqualTo("PROVIDER_NOT_FOUND");
        String failedErrorMessage = JsonPath.read(failedBody, "$.errorMessage").toString();

        Instant stale = Instant.now().minusSeconds(3600);
        backdateRun(succeededRunId, stale);
        backdateRun(failedRunId, stale);
        OffsetDateTime succeededUpdatedAt = runUpdatedAt(succeededRunId);
        OffsetDateTime failedUpdatedAt = runUpdatedAt(failedRunId);

        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            blockingTextProviderClient.arm();
            Future<AssistantRunView> future = executor.submit(() -> completionService.complete(
                    sessionId, blockingModel.modelCode(), "Still running", "running-" + UUID.randomUUID(),
                    principal(actor)));
            assertThat(blockingTextProviderClient.awaitEntered()).isTrue();
            long runningRunId = latestRunId(sessionId);
            assertThat(runState(runningRunId)).isEqualTo("RUNNING/FROZEN");

            recoveryService.recoverStuckRuns();
            assertThat(recoveryService.recoverRun(succeededRunId)).isFalse();
            assertThat(recoveryService.recoverRun(failedRunId)).isFalse();
            assertThat(recoveryService.recoverRun(runningRunId)).isFalse();

            assertThat(runState(succeededRunId)).isEqualTo("SUCCEEDED/SETTLED");
            assertThat(runUpdatedAt(succeededRunId)).isEqualTo(succeededUpdatedAt);
            assertThat(runState(failedRunId)).isEqualTo("FAILED/REFUNDED");
            assertThat(runErrorCode(failedRunId)).isEqualTo("PROVIDER_NOT_FOUND");
            assertThat(runErrorMessage(failedRunId)).isEqualTo(failedErrorMessage);
            assertThat(runUpdatedAt(failedRunId)).isEqualTo(failedUpdatedAt);
            assertThat(runState(runningRunId)).isEqualTo("RUNNING/FROZEN");
            assertThat(runErrorCode(runningRunId)).isNull();
            assertAccount(actor, "70.0000", "20.0000");
            assertLedger(actor, succeededRunId, "10.0000", "SETTLE", "FREEZE");
            assertLedger(actor, failedRunId, "5.0000", "REFUND", "FREEZE");
            assertLedger(actor, runningRunId, "20.0000", "FREEZE");
            assertThat(messageCount(sessionId)).isEqualTo(4);
            assertThat(assistantMessageCount(sessionId)).isEqualTo(1);

            mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/cancel", sessionId, runningRunId)
                            .with(actor.caller()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"));
            blockingTextProviderClient.release();
            AssistantRunView late = future.get(10, TimeUnit.SECONDS);
            assertThat(late.status()).isEqualTo("CANCELLED");
            assertThat(late.assistantMessage()).isNull();
            assertAccount(actor, "90.0000", "0.0000");
            assertThat(assistantMessageCount(sessionId)).isEqualTo(1);
        } finally {
            blockingTextProviderClient.release();
            executor.shutdownNow();
        }
    }

    @Test
    void cancelRunningRunRefundsAndReplayIsIdempotentWhileLateSuccessIsIgnored() throws Exception {
        TestActor actor = createActor("resilience-cancel", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(BLOCKING_PROTOCOL, "25.0000");
        long sessionId = createSession(actor.caller(), "Cancel session");
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            blockingTextProviderClient.arm();
            Future<AssistantRunView> future = executor.submit(() -> completionService.complete(
                    sessionId, model.modelCode(), "Cancel me", "cancel-" + UUID.randomUUID(), principal(actor)));
            assertThat(blockingTextProviderClient.awaitEntered()).isTrue();
            long runId = latestRunId(sessionId);

            MvcResult first = mockMvc.perform(
                            post(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/cancel", sessionId, runId)
                                    .with(actor.caller()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value((int) runId))
                    .andExpect(jsonPath("$.status").value("CANCELLED"))
                    .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                    .andExpect(jsonPath("$.errorCode").value("ASSISTANT_RUN_CANCELLED"))
                    .andExpect(jsonPath("$.errorMessage").value(CANCELLED_MESSAGE))
                    .andReturn();
            String firstBody = first.getResponse().getContentAsString();
            assertThat((Object) JsonPath.read(firstBody, "$.assistantMessage")).isNull();
            assertThat(readDecimal(firstBody, "$.actualCost")).isEqualByComparingTo("0.0000");
            assertThat(readDecimal(firstBody, "$.unitCost")).isEqualByComparingTo("25.0000");
            assertAccount(actor, "100.0000", "0.0000");
            assertLedger(actor, runId, "25.0000", "REFUND", "FREEZE");
            assertThat(messageCount(sessionId)).isEqualTo(1);
            assertThat(assistantMessageCount(sessionId)).isZero();
            OffsetDateTime cancelledUpdatedAt = runUpdatedAt(runId);

            MvcResult replay = mockMvc.perform(
                            post(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/cancel", sessionId, runId)
                                    .with(actor.caller()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value((int) runId))
                    .andExpect(jsonPath("$.status").value("CANCELLED"))
                    .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                    .andExpect(jsonPath("$.errorCode").value("ASSISTANT_RUN_CANCELLED"))
                    .andExpect(jsonPath("$.errorMessage").value(CANCELLED_MESSAGE))
                    .andReturn();
            assertThat((Object) JsonPath.read(replay.getResponse().getContentAsString(), "$.assistantMessage"))
                    .isNull();
            assertThat(runUpdatedAt(runId)).isEqualTo(cancelledUpdatedAt);
            assertAccount(actor, "100.0000", "0.0000");
            assertLedger(actor, runId, "25.0000", "REFUND", "FREEZE");
            assertThat(messageCount(sessionId)).isEqualTo(1);

            blockingTextProviderClient.release();
            AssistantRunView late = future.get(10, TimeUnit.SECONDS);
            assertThat(late.id()).isEqualTo(runId);
            assertThat(late.status()).isEqualTo("CANCELLED");
            assertThat(late.billingStatus()).isEqualTo("REFUNDED");
            assertThat(late.errorCode()).isEqualTo("ASSISTANT_RUN_CANCELLED");
            assertThat(late.assistantMessage()).isNull();
            assertAccount(actor, "100.0000", "0.0000");
            assertLedger(actor, runId, "25.0000", "REFUND", "FREEZE");
            assertThat(messageCount(sessionId)).isEqualTo(1);
            assertThat(assistantMessageCount(sessionId)).isZero();
        } finally {
            blockingTextProviderClient.release();
            executor.shutdownNow();
        }
    }

    @Test
    void cancelingTerminalRunLeavesOutcomeUnchanged() throws Exception {
        TestActor actor = createActor(
                "resilience-cancel-terminal", "assistant:read", "assistant:write", "billing:read");
        fundAccount(actor, "100.0000");
        ModelDefinition echoModel = createModel(ECHO_PROTOCOL, "10.0000");
        ModelDefinition missingModel = createModel("test-text-missing", "5.0000");
        long sessionId = createSession(actor.caller(), "Terminal cancel session");
        MvcResult succeeded = complete(actor.caller(), sessionId,
                completionBody(echoModel.modelCode(), "Done already", "terminal-done-" + UUID.randomUUID()));
        String succeededBody = succeeded.getResponse().getContentAsString();
        long succeededRunId = readLong(succeededBody, "$.id");
        long assistantMessageId = readLong(succeededBody, "$.assistantMessage.id");
        MvcResult failed = complete(actor.caller(), sessionId,
                completionBody(missingModel.modelCode(), "Failed already", "terminal-failed-" + UUID.randomUUID()));
        long failedRunId = readLong(failed.getResponse().getContentAsString(), "$.id");
        OffsetDateTime succeededUpdatedAt = runUpdatedAt(succeededRunId);
        OffsetDateTime failedUpdatedAt = runUpdatedAt(failedRunId);
        assertAccount(actor, "90.0000", "0.0000");
        assertLedger(actor, succeededRunId, "10.0000", "SETTLE", "FREEZE");
        assertLedger(actor, failedRunId, "5.0000", "REFUND", "FREEZE");

        MvcResult cancelledSucceeded = mockMvc.perform(
                        post(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/cancel", sessionId, succeededRunId)
                                .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) succeededRunId))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                .andExpect(jsonPath("$.assistantMessage.id").value((int) assistantMessageId))
                .andReturn();
        String cancelledSucceededBody = cancelledSucceeded.getResponse().getContentAsString();
        assertThat((Object) JsonPath.read(cancelledSucceededBody, "$.errorCode")).isNull();
        assertThat(readDecimal(cancelledSucceededBody, "$.actualCost")).isEqualByComparingTo("10.0000");
        assertThat(runUpdatedAt(succeededRunId)).isEqualTo(succeededUpdatedAt);
        assertAccount(actor, "90.0000", "0.0000");
        assertLedger(actor, succeededRunId, "10.0000", "SETTLE", "FREEZE");
        assertThat(messageCount(sessionId)).isEqualTo(3);
        assertThat(assistantMessageCount(sessionId)).isEqualTo(1);

        mockMvc.perform(
                        post(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/cancel", sessionId, failedRunId)
                                .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) failedRunId))
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.errorCode").value("PROVIDER_NOT_FOUND"));
        assertThat(runUpdatedAt(failedRunId)).isEqualTo(failedUpdatedAt);
        assertAccount(actor, "90.0000", "0.0000");
        assertLedger(actor, succeededRunId, "10.0000", "SETTLE", "FREEZE");
        assertLedger(actor, failedRunId, "5.0000", "REFUND", "FREEZE");
        assertThat(messageCount(sessionId)).isEqualTo(3);
    }

    @Test
    void listRunsPaginatesNewestFirstAndEnforcesOwnershipAndPermissions() throws Exception {
        TestActor owner = createActor(
                "resilience-list-owner", "assistant:read", "assistant:write", "billing:read");
        TestActor other = createActor("resilience-list-other", "assistant:read", "assistant:write");
        TestActor mgt = createMgt("assistant:read", "assistant:write");
        TestActor reader = createActor("resilience-list-reader", "assistant:read");
        TestActor writer = createActor("resilience-list-writer", "assistant:write");
        fundAccount(owner, "100.0000");
        ModelDefinition model = createModel(ECHO_PROTOCOL, "1.0000");
        long sessionId = createSession(owner.caller(), "List runs session");
        long otherSessionId = createSession(owner.caller(), "Other list runs session");
        List<Long> runIds = new ArrayList<>();
        for (int index = 1; index <= 3; index++) {
            MvcResult created = complete(owner.caller(), sessionId,
                    completionBody(model.modelCode(), "Question " + index,
                            "list-" + index + "-" + UUID.randomUUID()));
            runIds.add(readLong(created.getResponse().getContentAsString(), "$.id"));
        }
        complete(owner.caller(), otherSessionId,
                completionBody(model.modelCode(), "Other session question", "other-list-" + UUID.randomUUID()));

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/runs?page=0&size=2", sessionId)
                        .with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value(runIds.get(2).intValue()))
                .andExpect(jsonPath("$.items[0].sessionId").value((int) sessionId))
                .andExpect(jsonPath("$.items[0].status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.items[0].billingStatus").value("SETTLED"))
                .andExpect(jsonPath("$.items[0].modelCode").value(model.modelCode()))
                .andExpect(jsonPath("$.items[0].userMessage.content").value("Question 3"))
                .andExpect(jsonPath("$.items[0].assistantMessage.content").value("Echo Question 3"))
                .andExpect(jsonPath("$.items[1].id").value(runIds.get(1).intValue()));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/runs?page=1&size=2", sessionId)
                        .with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(runIds.get(0).intValue()));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/runs?page=2&size=2", sessionId)
                        .with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/runs", sessionId).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.total").value(3));

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/runs", sessionId).with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_ACCESS_DENIED"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/runs", sessionId).with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/runs", sessionId).with(writer.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/runs", sessionId))
                .andExpect(status().isUnauthorized());
        long missingSessionId = jdbcTemplate.queryForObject(
                "select coalesce(max(id), 0) from rh_assistant_session", Long.class) + 100000L;
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/runs", missingSessionId)
                        .with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/runs?page=-1&size=20", sessionId)
                        .with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/runs?page=0&size=0", sessionId)
                        .with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/runs?page=0&size=101", sessionId)
                        .with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/cancel", sessionId, runIds.get(0))
                        .with(reader.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void cancelEnforcesOwnershipPermissionsAndManagerAccess() throws Exception {
        TestActor owner = createActor(
                "resilience-cancel-owner", "assistant:read", "assistant:write", "billing:read");
        TestActor other = createActor("resilience-cancel-other", "assistant:read", "assistant:write");
        TestActor reader = createActor("resilience-cancel-reader", "assistant:read");
        TestActor mgt = createMgt("assistant:read", "assistant:write");
        fundAccount(owner, "100.0000");
        ModelDefinition model = createModel(BLOCKING_PROTOCOL, "25.0000");
        long sessionId = createSession(owner.caller(), "Cancel access session");
        long otherSessionId = createSession(owner.caller(), "Cancel access other session");
        long missingRunId = jdbcTemplate.queryForObject(
                "select coalesce(max(id), 0) from rh_assistant_run", Long.class) + 100000L;
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            blockingTextProviderClient.arm();
            Future<AssistantRunView> future = executor.submit(() -> completionService.complete(
                    sessionId, model.modelCode(), "Owner question", "cancel-access-" + UUID.randomUUID(),
                    principal(owner)));
            assertThat(blockingTextProviderClient.awaitEntered()).isTrue();
            long runId = latestRunId(sessionId);

            mockMvc.perform(
                            post(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/cancel", sessionId, runId))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(
                            post(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/cancel", sessionId, runId)
                                    .with(reader.caller()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mockMvc.perform(
                            post(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/cancel", sessionId, runId)
                                    .with(other.caller()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_ACCESS_DENIED"));
            mockMvc.perform(
                            post(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/cancel", otherSessionId, runId)
                                    .with(owner.caller()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ASSISTANT_RUN_NOT_FOUND"));
            mockMvc.perform(
                            post(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/cancel", sessionId, missingRunId)
                                    .with(owner.caller()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ASSISTANT_RUN_NOT_FOUND"));
            assertThat(runState(runId)).isEqualTo("RUNNING/FROZEN");
            assertAccount(owner, "75.0000", "25.0000");
            assertLedger(owner, runId, "25.0000", "FREEZE");

            mockMvc.perform(
                            post(API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/cancel", sessionId, runId)
                                    .with(mgt.caller()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value((int) runId))
                    .andExpect(jsonPath("$.status").value("CANCELLED"))
                    .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                    .andExpect(jsonPath("$.errorCode").value("ASSISTANT_RUN_CANCELLED"));
            assertAccount(owner, "100.0000", "0.0000");
            assertLedger(owner, runId, "25.0000", "REFUND", "FREEZE");

            blockingTextProviderClient.release();
            AssistantRunView late = future.get(10, TimeUnit.SECONDS);
            assertThat(late.status()).isEqualTo("CANCELLED");
            assertThat(late.assistantMessage()).isNull();
            assertAccount(owner, "100.0000", "0.0000");
            assertLedger(owner, runId, "25.0000", "REFUND", "FREEZE");
            assertThat(messageCount(sessionId)).isEqualTo(1);
            assertThat(assistantMessageCount(sessionId)).isZero();
        } finally {
            blockingTextProviderClient.release();
            executor.shutdownNow();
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

    private MvcResult complete(RequestPostProcessor caller, long sessionId, String body) throws Exception {
        return mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/completions", sessionId)
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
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
            assertThat(JsonPath.read(body, "$.items[" + index + "].bizType").toString()).isEqualTo("ASSISTANT_RUN");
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
                "Resilience test provider",
                protocol,
                "http://provider.invalid",
                null,
                true,
                now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "model-" + suffix,
                "Resilience test model",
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

    private void backdateRun(long runId, Instant updatedAt) {
        int updated = jdbcTemplate.update(
                "update rh_assistant_run set updated_at = ? where id = ?", toDbTime(updatedAt), runId);
        assertThat(updated).isEqualTo(1);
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

    private String runErrorMessage(long runId) {
        return jdbcTemplate.queryForObject(
                "select error_message from rh_assistant_run where id = ?", String.class, runId);
    }

    private OffsetDateTime runUpdatedAt(long runId) {
        return jdbcTemplate.queryForObject(
                "select updated_at from rh_assistant_run where id = ?", OffsetDateTime.class, runId);
    }

    private int messageCount(long sessionId) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from rh_assistant_message where session_id = ?", Integer.class, sessionId);
        assertThat(count).isNotNull();
        return count;
    }

    private int assistantMessageCount(long sessionId) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from rh_assistant_message where session_id = ? and role = 'ASSISTANT'",
                Integer.class,
                sessionId);
        assertThat(count).isNotNull();
        return count;
    }

    private static String completionBody(String modelCode, String content, String clientRequestId) {
        return "{\"modelCode\":\"" + modelCode + "\",\"content\":\"" + content
                + "\",\"clientRequestId\":\"" + clientRequestId + "\"}";
    }

    private static OffsetDateTime toDbTime(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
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

    @TestConfiguration
    static class TestTextProviderConfiguration {
        @Bean
        BlockingTextProviderClient blockingTextProviderClient() {
            return new BlockingTextProviderClient();
        }

        @Bean
        EchoTextProviderClient echoTextProviderClient() {
            return new EchoTextProviderClient();
        }
    }

    static final class BlockingTextProviderClient implements TextProviderClient {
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

        @Override
        public String protocol() {
            return BLOCKING_PROTOCOL;
        }

        @Override
        public TextProviderResult complete(TextProviderRequest request) {
            CountDownLatch currentEntered = entered;
            CountDownLatch currentRelease = release;
            currentEntered.countDown();
            try {
                if (!currentRelease.await(15, TimeUnit.SECONDS)) {
                    throw new TextProviderException(
                            "TEST_TEXT_BLOCK_TIMEOUT", "Blocking text provider was not released.");
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new TextProviderException(
                        "TEST_TEXT_INTERRUPTED", "Blocking text provider was interrupted.", exception);
            }
            return new TextProviderResult("Late " + request.messages().getLast().content());
        }
    }

    static final class EchoTextProviderClient implements TextProviderClient {
        @Override
        public String protocol() {
            return ECHO_PROTOCOL;
        }

        @Override
        public TextProviderResult complete(TextProviderRequest request) {
            return new TextProviderResult("Echo " + request.messages().getLast().content());
        }
    }
}
