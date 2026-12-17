package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.generation.service.ImageGenerationRecoveryService;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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
class ImageGenerationRecoveryIntegrationTest {
    private static final String TIMEOUT_MESSAGE = "Image generation timed out before completion.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ImageGenerationRecoveryService recoveryService;

    @Autowired
    private ModelProviderRepository providerRepository;

    @Autowired
    private AiModelRepository modelRepository;

    @Test
    void timedOutProcessingTaskIsFailedRefundedAndRecoveredOnce() throws Exception {
        TestActor actor = createActor("recovery-timeout");
        fundAccount(actor.userId(), "100.0000");
        ModelDefinition model = createModel("25.0000");
        long taskId = submitTask(actor, model.modelCode(), "A cinematic lighthouse");
        assertAccount(actor, "75.0000", "25.0000");
        assertLedger(actor, taskId, "25.0000", "FREEZE");

        Instant recent = Instant.now();
        markProcessing(taskId, recent);
        insertEvent(taskId, 2L, "PROCESSING", recent);
        assertThat(recoveryService.recoverTask(taskId)).isFalse();
        assertAccount(actor, "75.0000", "25.0000");
        assertLedger(actor, taskId, "25.0000", "FREEZE");

        markProcessing(taskId, Instant.now().minusSeconds(3600));

        int recovered = recoveryService.recoverStuckTasks();
        assertThat(recovered).isGreaterThanOrEqualTo(1);

        mockMvc.perform(get(API_PATH + "/image-generations/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.errorCode").value("GENERATION_TIMEOUT"))
                .andExpect(jsonPath("$.errorMessage").value(TIMEOUT_MESSAGE));
        assertAccount(actor, "100.0000", "0.0000");
        assertLedger(actor, taskId, "25.0000", "REFUND", "FREEZE");
        assertThat(eventTypes(actor, taskId)).containsExactly("CREATED", "PROCESSING", "FAILED");

        assertThat(recoveryService.recoverTask(taskId)).isFalse();
        recoveryService.recoverStuckTasks();
        assertAccount(actor, "100.0000", "0.0000");
        assertLedger(actor, taskId, "25.0000", "REFUND", "FREEZE");
        assertThat(eventTypes(actor, taskId)).containsExactly("CREATED", "PROCESSING", "FAILED");
    }

    @Test
    void failedTaskWithFrozenHoldIsRefundedWithoutReplacingFailure() throws Exception {
        TestActor actor = createActor("recovery-failed-frozen");
        fundAccount(actor.userId(), "40.0000");
        ModelDefinition model = createModel("10.0000");
        long taskId = submitTask(actor, model.modelCode(), "A failed prompt");
        assertAccount(actor, "30.0000", "10.0000");

        Instant now = Instant.now();
        int updated = jdbcTemplate.update(
                "update rh_image_generation_task set status = 'FAILED', error_code = ?, error_message = ?, "
                        + "updated_at = ? where id = ?",
                "TEST_PROVIDER_FAILED",
                "Provider rejected the request.",
                toDbTime(now),
                taskId);
        assertThat(updated).isEqualTo(1);
        insertEvent(taskId, 2L, "FAILED", now);

        int recovered = recoveryService.recoverStuckTasks();
        assertThat(recovered).isGreaterThanOrEqualTo(1);

        mockMvc.perform(get(API_PATH + "/image-generations/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.errorCode").value("TEST_PROVIDER_FAILED"))
                .andExpect(jsonPath("$.errorMessage").value("Provider rejected the request."));
        assertAccount(actor, "40.0000", "0.0000");
        assertLedger(actor, taskId, "10.0000", "REFUND", "FREEZE");
        assertThat(eventTypes(actor, taskId)).containsExactly("CREATED", "FAILED");

        assertThat(recoveryService.recoverTask(taskId)).isFalse();
        recoveryService.recoverStuckTasks();
        assertAccount(actor, "40.0000", "0.0000");
        assertLedger(actor, taskId, "10.0000", "REFUND", "FREEZE");
        assertThat(eventTypes(actor, taskId)).containsExactly("CREATED", "FAILED");
    }

    private TestActor createActor(String prefix) throws Exception {
        String subject = prefix + "-" + UUID.randomUUID();
        RequestPostProcessor caller = auth(
                subject, "billing:read", "generation:submit", "generation:read");
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        long userId = readLong(me.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(get(API_PATH + "/billing/account").with(caller)).andExpect(status().isOk());
        return new TestActor(caller, userId);
    }

    private void fundAccount(long userId, String amount) {
        int updated = jdbcTemplate.update(
                "update rh_billing_account set available_balance = ?, frozen_balance = 0 where user_id = ?",
                new BigDecimal(amount),
                userId);
        assertThat(updated).isEqualTo(1);
    }

    private long submitTask(TestActor actor, String modelCode, String prompt) throws Exception {
        String idempotencyKey = "idem-" + UUID.randomUUID();
        String body = "{\"modelCode\":\"" + modelCode + "\",\"prompt\":\"" + prompt + "\","
                + "\"size\":\"1024x1024\",\"idempotencyKey\":\"" + idempotencyKey + "\"}";
        MvcResult created = mockMvc.perform(post(API_PATH + "/image-generations")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.billingStatus").value("FROZEN"))
                .andReturn();
        return readLong(created.getResponse().getContentAsString(), "$.id");
    }

    private void markProcessing(long taskId, Instant updatedAt) {
        int updated = jdbcTemplate.update(
                "update rh_image_generation_task set status = 'PROCESSING', attempt_count = 1, "
                        + "next_attempt_at = null, updated_at = ? where id = ?",
                toDbTime(updatedAt),
                taskId);
        assertThat(updated).isEqualTo(1);
    }

    private void insertEvent(long taskId, long seq, String eventType, Instant createdAt) {
        jdbcTemplate.update(
                "insert into rh_generation_task_event (task_id, seq, event_type, created_at) values (?, ?, ?, ?)",
                taskId, seq, eventType, toDbTime(createdAt));
    }

    private List<String> eventTypes(TestActor actor, long taskId) throws Exception {
        MvcResult events = mockMvc.perform(
                        get(API_PATH + "/image-generations/" + taskId + "/events?afterSeq=0&limit=20")
                                .with(actor.caller()))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(events.getResponse().getContentAsString(), "$.items[*].eventType");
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
            TestActor actor, long taskId, String expectedAmount, String... expectedChangeTypes) throws Exception {
        MvcResult result = mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(expectedChangeTypes.length))
                .andReturn();
        String body = result.getResponse().getContentAsString();
        List<String> changeTypes = JsonPath.read(body, "$.items[*].changeType");
        assertThat(changeTypes).containsExactly(expectedChangeTypes);
        for (int index = 0; index < expectedChangeTypes.length; index++) {
            Number bizId = JsonPath.read(body, "$.items[" + index + "].bizId");
            assertThat(bizId.longValue()).isEqualTo(taskId);
            assertThat(readDecimal(body, "$.items[" + index + "].amount")).isEqualByComparingTo(expectedAmount);
        }
    }

    private ModelDefinition createModel(String unitCost) {
        Instant now = Instant.now();
        String suffix = UUID.randomUUID().toString().replace("-", "");
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix,
                "Recovery test provider",
                "test-image",
                "http://provider.invalid",
                null,
                true,
                now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "model-" + suffix,
                "Recovery test image model",
                "IMAGE",
                new BigDecimal(unitCost),
                true,
                now));
        return new ModelDefinition(model.getModelCode());
    }

    private static OffsetDateTime toDbTime(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static BigDecimal readDecimal(String body, String path) {
        Number value = JsonPath.read(body, path);
        return new BigDecimal(value.toString());
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private record TestActor(RequestPostProcessor caller, long userId) {
    }

    private record ModelDefinition(String modelCode) {
    }
}
