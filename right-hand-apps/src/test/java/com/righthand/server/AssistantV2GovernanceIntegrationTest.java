package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static com.righthand.server.TestAuth.mgtAuth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.assistant.infrastructure.persistence.AssistantRunEntity;
import com.righthand.assistant.infrastructure.persistence.AssistantRunRepository;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AssistantV2GovernanceIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ModelProviderRepository providerRepository;

    @Autowired
    private AiModelRepository modelRepository;

    @Autowired
    private AssistantRunRepository runRepository;

    @Test
    void capabilitiesReasoningContextEventsAndPermissions() throws Exception {
        mockMvc.perform(get(API_PATH + "/assistant/capabilities"))
                .andExpect(status().isUnauthorized());

        TestActor forbidden = createActor("v2-cap-no-perm");
        mockMvc.perform(get(API_PATH + "/assistant/capabilities").with(forbidden.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        TestActor reader = createActor("v2-cap-reader", "assistant:read");
        mockMvc.perform(get(API_PATH + "/assistant/capabilities").with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value("assistant-v2"))
                .andExpect(jsonPath("$.realtime").value(true))
                .andExpect(jsonPath("$.features").isArray());

        TestActor actor = createActor("v2-session-ext", "assistant:read", "assistant:write");
        long sessionId = createSession(actor.caller(), "Extension session");

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/reasoning", sessionId)
                        .with(reader.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"nope\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/reasoning", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"thinking\",\"content\":\"First thought\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kind").value("THINKING"))
                .andExpect(jsonPath("$.content").value("First thought"))
                .andExpect(jsonPath("$.id").isNumber());

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/reasoning", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("content"));

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/reasoning", sessionId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].content").value("First thought"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20));

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/reasoning?page=-1", sessionId)
                        .with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/context/refresh", sessionId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionId").value((int) sessionId))
                .andExpect(jsonPath("$.messageCount").value(0))
                .andExpect(jsonPath("$.lastMessageSeq").value(0))
                .andExpect(jsonPath("$.memoryCount").value(0))
                .andExpect(jsonPath("$.runCount").value(0))
                .andExpect(jsonPath("$.eventId").isNumber());

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/events", sessionId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].eventType").value("CONTEXT_REFRESHED"))
                .andExpect(jsonPath("$.items[1].eventType").value("REASONING"));

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/events?type=reasoning&size=1", sessionId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items.length()").value(1));

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/events?type=" + "X".repeat(49), sessionId)
                        .with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_EVENT_TYPE"));

        TestActor other = createActor("v2-session-intruder", "assistant:read");
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/events", sessionId)
                        .with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_ACCESS_DENIED"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/999999999/events")
                        .with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_NOT_FOUND"));
    }

    @Test
    void realtimeTicketRunControlStepsAndSoftDelete() throws Exception {
        TestActor actor = createActor("v2-run-control", "assistant:read", "assistant:write");
        long sessionId = createSession(actor.caller(), "Run control session");

        MvcResult ticket = mockMvc.perform(post(
                        API_PATH + "/assistant/sessions/{sessionId}/realtime-ticket", sessionId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticket").isNotEmpty())
                .andExpect(jsonPath("$.channel").value("assistant-session:" + sessionId))
                .andExpect(jsonPath("$.expiresAt").isNotEmpty())
                .andReturn();
        assertThat(ticket.getResponse().getHeader("Cache-Control")).contains("no-store");

        long messageId = appendMessage(actor.caller(), sessionId, "Run control message", newId("msg"));
        long runId = createRun(sessionId, actor.userId(), messageId, "0.0000");

        mockMvc.perform(delete(API_PATH + "/assistant/sessions/{sessionId}", sessionId).with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_HAS_ACTIVE_RUN"));

        mockMvc.perform(post(
                        API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/pause", sessionId, runId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAUSED"));
        mockMvc.perform(post(
                        API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/pause", sessionId, runId)
                        .with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_RUN_NOT_RUNNING"));

        mockMvc.perform(post(
                        API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/resume", sessionId, runId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RUNNING"));
        mockMvc.perform(post(
                        API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/resume", sessionId, runId)
                        .with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_RUN_NOT_PAUSED"));

        mockMvc.perform(post(
                        API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/stop", sessionId, runId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mockMvc.perform(post(
                        API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/stop", sessionId, runId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(get(
                        API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/steps?page=0&size=1",
                        sessionId,
                        runId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].eventType").value("RUN_PAUSED"));
        mockMvc.perform(get(
                        API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/steps?page=1&size=1",
                        sessionId,
                        runId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].eventType").value("RUN_RESUMED"));

        TestActor intruder = createActor("v2-run-control-intruder", "assistant:read", "assistant:write");
        mockMvc.perform(post(
                        API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}/pause", sessionId, runId)
                        .with(intruder.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_ACCESS_DENIED"));
        mockMvc.perform(delete(API_PATH + "/assistant/sessions/{sessionId}", sessionId)
                        .with(intruder.caller()))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete(API_PATH + "/assistant/sessions/{sessionId}", sessionId).with(actor.caller()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}", sessionId).with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/events", sessionId).with(actor.caller()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(API_PATH + "/assistant/sessions").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void planningQuoteLifecycleAndFailures() throws Exception {
        TestActor actor = createActor("v2-planning", "assistant:read", "assistant:write");
        String modelCode = createTextModel("25.0000");
        long sessionId = createSession(actor.caller(), "Planning session");
        String clientRequestId = newId("plan");
        String quoteBody = "{\"modelCode\":\"" + modelCode
                + "\",\"content\":\"Plan this task\",\"clientRequestId\":\"" + clientRequestId + "\"}";

        MvcResult quoted = mockMvc.perform(
                        post(API_PATH + "/assistant/sessions/{sessionId}/planning-quotes", sessionId)
                                .with(actor.caller())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(quoteBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kind").value("PLAN"))
                .andExpect(jsonPath("$.status").value("QUOTED"))
                .andExpect(jsonPath("$.subject").value(modelCode))
                .andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.clientRequestId").value(clientRequestId))
                .andExpect(jsonPath("$.quote.estimatedTokens").isNumber())
                .andExpect(jsonPath("$.expiresAt").isNotEmpty())
                .andReturn();
        String body = quoted.getResponse().getContentAsString();
        long quoteId = longAt(body, "$.id");
        assertThat(decimalAt(body, "$.quotedCost")).isEqualByComparingTo("25.0000");

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/planning-quotes", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(quoteBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) quoteId));

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/planning-quotes", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modelCode\":\"" + modelCode
                                + "\",\"content\":\"Different content\",\"clientRequestId\":\""
                                + clientRequestId + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_APPROVAL_IDEMPOTENCY_CONFLICT"));

        mockMvc.perform(post(API_PATH + "/assistant/planning-quotes/{quoteId}/confirm", quoteId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.revision").value(2))
                .andExpect(jsonPath("$.decidedByUserId").value((int) actor.userId()));
        mockMvc.perform(post(API_PATH + "/assistant/planning-quotes/{quoteId}/confirm", quoteId)
                        .with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_PLAN_QUOTE_NOT_CONFIRMABLE"));

        mockMvc.perform(get(API_PATH + "/assistant/planning-quotes/{quoteId}", quoteId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) quoteId));
        mockMvc.perform(get(API_PATH + "/assistant/approvals/{quoteId}", quoteId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kind").value("PLAN"));

        TestActor other = createActor("v2-planning-intruder", "assistant:read");
        mockMvc.perform(get(API_PATH + "/assistant/planning-quotes/{quoteId}", quoteId).with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_ACCESS_DENIED"));

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/planning-quotes", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modelCode\":\"" + modelCode
                                + "\",\"content\":\"Plan this task\",\"clientRequestId\":\"" + newId("plan")
                                + "\",\"expiresInSeconds\":30}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/planning-quotes", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modelCode\":\"missing-model-" + UUID.randomUUID()
                                + "\",\"content\":\"Plan this task\",\"clientRequestId\":\"" + newId("plan")
                                + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MODEL_NOT_FOUND"));
    }

    @Test
    void operationQuoteApprovalAndEffectLifecycle() throws Exception {
        TestActor actor = createActor("v2-operation", "assistant:read", "assistant:write");
        long sessionId = createSession(actor.caller(), "Operation session");
        String clientRequestId = newId("op");
        String body = "{\"toolName\":\"remember\",\"arguments\":{\"content\":\"Remember this\"},"
                + "\"clientRequestId\":\"" + clientRequestId + "\"}";

        MvcResult quoted = mockMvc.perform(
                        post(API_PATH + "/assistant/sessions/{sessionId}/operation-quotes", sessionId)
                                .with(actor.caller())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kind").value("OPERATION"))
                .andExpect(jsonPath("$.status").value("QUOTED"))
                .andExpect(jsonPath("$.subject").value("remember"))
                .andExpect(jsonPath("$.input.arguments.content").value("Remember this"))
                .andReturn();
        long quoteId = longAt(quoted.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post(API_PATH + "/assistant/operation-quotes/{quoteId}/effect", quoteId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"outcome\":\"SUCCESS\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_OPERATION_NOT_APPROVED"));

        TestActor intruder = createActor("v2-operation-intruder", "assistant:read", "assistant:write");
        mockMvc.perform(post(API_PATH + "/assistant/operation-quotes/{quoteId}/approve", quoteId)
                        .with(intruder.caller()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post(API_PATH + "/assistant/operation-quotes/{quoteId}/approve", quoteId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.revision").value(2));
        mockMvc.perform(post(API_PATH + "/assistant/operation-quotes/{quoteId}/approve", quoteId)
                        .with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_OPERATION_NOT_QUOTED"));

        mockMvc.perform(post(API_PATH + "/assistant/operation-quotes/{quoteId}/effect", quoteId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"outcome\":\"success\",\"detail\":{\"applied\":true}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.effectStatus").value("SUCCESS"))
                .andExpect(jsonPath("$.effect.applied").value(true));
        mockMvc.perform(post(API_PATH + "/assistant/operation-quotes/{quoteId}/effect", quoteId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"outcome\":\"SUCCESS\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_EFFECT_ALREADY_RESOLVED"));

        mockMvc.perform(get(API_PATH + "/assistant/approvals/{quoteId}", quoteId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.effectStatus").value("SUCCESS"));
        mockMvc.perform(get(API_PATH + "/assistant/operation-quotes/{quoteId}", quoteId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) quoteId));

        MvcResult rejectedQuote = mockMvc.perform(
                        post(API_PATH + "/assistant/sessions/{sessionId}/operation-quotes", sessionId)
                                .with(actor.caller())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"toolName\":\"remember\",\"clientRequestId\":\""
                                        + newId("op-reject") + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        long rejectedId = longAt(rejectedQuote.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post(API_PATH + "/assistant/operation-quotes/{quoteId}/reject", rejectedId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        mockMvc.perform(post(API_PATH + "/assistant/operation-quotes/{quoteId}/approve", rejectedId)
                        .with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_OPERATION_NOT_QUOTED"));

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/operation-quotes", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"toolName\":\"missing_tool\",\"clientRequestId\":\"" + newId("op") + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("UNKNOWN_ASSISTANT_TOOL"));
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/operation-quotes", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"toolName\":\" \",\"clientRequestId\":\"" + newId("op") + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/operation-quotes", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"toolName\":\"remember\",\"runId\":999999999,\"clientRequestId\":\""
                                + newId("op") + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_RUN_NOT_FOUND"));
    }

    @Test
    void budgetPolicyRejectsRunsAndTracksUsage() throws Exception {
        TestActor actor = createActor("v2-budget", "assistant:read", "assistant:write");
        String modelCode = createTextModel("25.0000");
        long sessionId = createSession(actor.caller(), "Budget session");

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/budget", sessionId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionId").value((int) sessionId))
                .andExpect(jsonPath("$.revision").value(0))
                .andExpect(jsonPath("$.spentCost").value(0))
                .andExpect(jsonPath("$.id").doesNotExist());

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/budget/revise", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"maxTotalCost\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        MvcResult revised = mockMvc.perform(
                        post(API_PATH + "/assistant/sessions/{sessionId}/budget/revise", sessionId)
                                .with(actor.caller())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"maxTotalCost\":5,\"maxRunCost\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.id").isNumber())
                .andReturn();
        long budgetId = longAt(revised.getResponse().getContentAsString(), "$.id");
        assertThat(decimalAt(revised.getResponse().getContentAsString(), "$.remainingCost"))
                .isEqualByComparingTo("5.0000");

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/budget/revise", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"maxTotalCost\":100,\"expectedRevision\":0}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_BUDGET_REVISION_CONFLICT"));

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/completions", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modelCode\":\"" + modelCode
                                + "\",\"content\":\"Too expensive\",\"clientRequestId\":\""
                                + newId("blocked") + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_BUDGET_EXCEEDED"));
        assertThat(count("select count(*) from rh_assistant_run where session_id = ?", sessionId)).isZero();
        assertThat(count("select count(*) from rh_assistant_message where session_id = ?", sessionId)).isZero();

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/budget/revise", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"maxTotalCost\":100,\"maxRunCost\":100,\"expectedRevision\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(2));

        long messageId = appendMessage(actor.caller(), sessionId, "Completed run", newId("msg"));
        long runId = createRun(sessionId, actor.userId(), messageId, "25.0000");
        jdbcTemplate.update(
                "update rh_assistant_run set status = 'SUCCEEDED', billing_status = 'SETTLED',"
                        + " actual_cost = ? where id = ?",
                new BigDecimal("25.0000"),
                runId);

        MvcResult detail = mockMvc.perform(
                        get(API_PATH + "/assistant/sessions/{sessionId}/budget", sessionId)
                                .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.committedCost").value(25.0))
                .andExpect(jsonPath("$.spentCost").value(25.0))
                .andExpect(jsonPath("$.runCount").value(1))
                .andExpect(jsonPath("$.exceeded").value(false))
                .andReturn();
        assertThat(decimalAt(detail.getResponse().getContentAsString(), "$.remainingCost"))
                .isEqualByComparingTo("75.0000");

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/budget/revise", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"maxTotalCost\":10,\"maxRunCost\":100,\"expectedRevision\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exceeded").value(true));

        TestActor other = createActor("v2-budget-intruder", "assistant:read");
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/budget", sessionId)
                        .with(other.caller()))
                .andExpect(status().isForbidden());

        TestActor mgt = createMgtActor("assistant:mgt");
        mockMvc.perform(get(API_PATH + "/assistant/mgt/budgets/{budgetId}", budgetId)
                        .with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) budgetId))
                .andExpect(jsonPath("$.sessionId").value((int) sessionId));
    }

    @Test
    void inputRequestDraftViewSubmitAndSuspend() throws Exception {
        TestActor actor = createActor("v2-input", "assistant:read", "assistant:write");
        long sessionId = createSession(actor.caller(), "Input session");
        long messageId = appendMessage(actor.caller(), sessionId, "Need input", newId("msg"));
        long runId = createRun(sessionId, actor.userId(), messageId, "0.0000");

        MvcResult created = mockMvc.perform(
                        post(API_PATH + "/assistant/sessions/{sessionId}/input-requests", sessionId)
                                .with(actor.caller())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"prompt\":\"Provide details\",\"runId\":" + runId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.runId").value((int) runId))
                .andReturn();
        long inputId = longAt(created.getResponse().getContentAsString(), "$.id");
        assertThat(runStatus(runId)).isEqualTo("WAITING_INPUT");

        mockMvc.perform(put(API_PATH + "/assistant/input-requests/{inputId}/draft", inputId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"draft\":{\"answer\":\"partial\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(2))
                .andExpect(jsonPath("$.draft.answer").value("partial"));
        mockMvc.perform(put(API_PATH + "/assistant/input-requests/{inputId}/view", inputId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"view\":{\"layout\":\"form\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(3))
                .andExpect(jsonPath("$.view.layout").value("form"));

        mockMvc.perform(post(API_PATH + "/assistant/input-requests/{inputId}/suspend", inputId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Waiting for details\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"))
                .andExpect(jsonPath("$.suspendedReason").value("Waiting for details"));
        mockMvc.perform(post(API_PATH + "/assistant/input-requests/{inputId}/suspend", inputId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_INPUT_NOT_OPEN"));

        mockMvc.perform(post(API_PATH + "/assistant/input-requests/{inputId}/submit", inputId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"input\":{\"text\":\"final answer\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.submitted.text").value("final answer"))
                .andExpect(jsonPath("$.submittedAt").isNotEmpty());
        assertThat(runStatus(runId)).isEqualTo("RUNNING");
        mockMvc.perform(post(API_PATH + "/assistant/input-requests/{inputId}/submit", inputId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"input\":{}}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_INPUT_ALREADY_SUBMITTED"));
        mockMvc.perform(put(API_PATH + "/assistant/input-requests/{inputId}/draft", inputId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"draft\":{}}"))
                .andExpect(status().isConflict());

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/input-requests?status=SUBMITTED", sessionId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) inputId));

        TestActor other = createActor("v2-input-intruder", "assistant:read");
        mockMvc.perform(get(API_PATH + "/assistant/input-requests/{inputId}", inputId).with(other.caller()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(API_PATH + "/assistant/input-requests/999999999").with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_INPUT_REQUEST_NOT_FOUND"));
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/input-requests", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prompt\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/input-requests", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prompt\":\"Missing run\",\"runId\":999999999}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_RUN_NOT_FOUND"));
    }

    @Test
    void mgtQueriesRequirePermissionAndReturnData() throws Exception {
        TestActor user = createActor("v2-mgt-target", "assistant:read", "assistant:write");
        long sessionId = createSession(user.caller(), "Mgt target session");
        long messageId = appendMessage(user.caller(), sessionId, "Mgt run message", newId("msg"));
        long runId = createRun(sessionId, user.userId(), messageId, "0.0000");
        MvcResult budget = mockMvc.perform(
                        post(API_PATH + "/assistant/sessions/{sessionId}/budget/revise", sessionId)
                                .with(user.caller())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"maxTotalCost\":10}"))
                .andExpect(status().isOk())
                .andReturn();
        long budgetId = longAt(budget.getResponse().getContentAsString(), "$.id");
        MvcResult input = mockMvc.perform(
                        post(API_PATH + "/assistant/sessions/{sessionId}/input-requests", sessionId)
                                .with(user.caller())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"prompt\":\"Mgt visible input\"}"))
                .andExpect(status().isOk())
                .andReturn();
        long inputId = longAt(input.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(get(API_PATH + "/assistant/mgt/runs").with(user.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        TestActor mgt = createMgtActor("assistant:mgt");
        mockMvc.perform(get(API_PATH + "/assistant/mgt/runs?ownerUserId=" + user.userId()
                        + "&status=RUNNING&page=0&size=10")
                        .with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) runId))
                .andExpect(jsonPath("$.items[0].kind").value("COMPLETION"));

        mockMvc.perform(get(API_PATH + "/assistant/mgt/runs/{runId}", runId).with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.id").value((int) runId))
                .andExpect(jsonPath("$.run.status").value("RUNNING"))
                .andExpect(jsonPath("$.steps").isArray());
        mockMvc.perform(get(API_PATH + "/assistant/mgt/runs/999999999").with(mgt.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_RUN_NOT_FOUND"));

        mockMvc.perform(get(API_PATH + "/assistant/mgt/tools?page=0&size=1").with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].name").isNotEmpty())
                .andExpect(jsonPath("$.total").isNumber());

        mockMvc.perform(get(API_PATH + "/assistant/mgt/budgets/{budgetId}", budgetId).with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) budgetId));
        mockMvc.perform(get(API_PATH + "/assistant/mgt/budgets?page=0&size=100").with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").isNumber());

        mockMvc.perform(get(API_PATH + "/assistant/mgt/input-requests?ownerUserId=" + user.userId())
                        .with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) inputId));
        mockMvc.perform(get(API_PATH + "/assistant/mgt/input-requests/{inputId}", inputId)
                        .with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.prompt").value("Mgt visible input"));

        mockMvc.perform(get(API_PATH + "/assistant/mgt/tools?page=-1").with(mgt.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));
    }

    @Test
    void mgtPermissionIsSeededOnlyForMgtRole() {
        Integer permissionCount = jdbcTemplate.queryForObject(
                "select count(*) from rh_identity_permission where id = 18 and code = 'assistant:mgt'",
                Integer.class);
        assertThat(permissionCount).isEqualTo(1);
        Integer mgtGrant = jdbcTemplate.queryForObject(
                "select count(*) from rh_identity_role_permission where role_id = 2 and permission_id = 18",
                Integer.class);
        assertThat(mgtGrant).isEqualTo(1);
        Integer userGrant = jdbcTemplate.queryForObject(
                "select count(*) from rh_identity_role_permission where role_id = 1 and permission_id = 18",
                Integer.class);
        assertThat(userGrant).isZero();
    }

    private int count(String sql, long sessionId) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class, sessionId);
        assertThat(value).isNotNull();
        return value;
    }

    private String runStatus(long runId) {
        return jdbcTemplate.queryForObject(
                "select status from rh_assistant_run where id = ?", String.class, runId);
    }

    private long createRun(long sessionId, long ownerUserId, long messageId, String unitCost) {
        AssistantRunEntity run = new AssistantRunEntity(
                sessionId,
                ownerUserId,
                messageId,
                "v2-model-" + UUID.randomUUID(),
                new BigDecimal(unitCost),
                "trace-" + UUID.randomUUID(),
                Instant.now());
        return runRepository.save(run).getId();
    }

    private String createTextModel(String unitCost) {
        Instant now = Instant.now();
        String suffix = UUID.randomUUID().toString().replace("-", "");
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "v2-provider-" + suffix,
                "V2 test provider",
                "v2-test-text",
                "http://provider.invalid",
                null,
                true,
                now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "v2-model-" + suffix,
                "V2 test model",
                "TEXT",
                new BigDecimal(unitCost),
                true,
                now));
        return model.getModelCode();
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        return createActorForSubject(prefix + "-" + UUID.randomUUID(), permissions);
    }

    private TestActor createMgtActor(String... permissions) throws Exception {
        return createMgtActorForSubject("mgt-subject", permissions);
    }

    private TestActor createActorForSubject(String subject, String... permissions) throws Exception {
        RequestPostProcessor caller = auth(subject, permissions);
        return createActorForSubject(subject, caller);
    }

    private TestActor createMgtActorForSubject(String subject, String... permissions) throws Exception {
        RequestPostProcessor caller = mgtAuth(subject, permissions);
        return createActorForSubject(subject, caller);
    }

    private TestActor createActorForSubject(String subject, RequestPostProcessor caller) throws Exception {
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        Number userId = JsonPath.read(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(subject, userId.longValue(), caller);
    }

    private long createSession(RequestPostProcessor caller, String title) throws Exception {
        MvcResult result = mockMvc.perform(post(API_PATH + "/assistant/sessions")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return longAt(result.getResponse().getContentAsString(), "$.id");
    }

    private long appendMessage(
            RequestPostProcessor caller, long sessionId, String content, String clientRequestId)
            throws Exception {
        MvcResult result = mockMvc.perform(
                        post(API_PATH + "/assistant/sessions/{sessionId}/messages", sessionId)
                                .with(caller)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"content\":\"" + content + "\",\"clientRequestId\":\""
                                        + clientRequestId + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return longAt(result.getResponse().getContentAsString(), "$.id");
    }

    private static String newId(String prefix) {
        return prefix + "-" + UUID.randomUUID();
    }

    private static long longAt(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private static BigDecimal decimalAt(String body, String path) {
        Object value = JsonPath.read(body, path);
        return new BigDecimal(value.toString());
    }

    private record TestActor(String subject, long userId, RequestPostProcessor caller) {
    }
}
