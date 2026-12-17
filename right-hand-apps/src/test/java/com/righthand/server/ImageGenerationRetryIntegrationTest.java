package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.generation.service.ImageGenerationDispatcher;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.provider.core.image.ImageProviderClient;
import com.righthand.provider.core.image.ImageProviderException;
import com.righthand.provider.core.image.ImageProviderRequest;
import com.righthand.provider.core.image.ImageProviderResult;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(ImageGenerationRetryIntegrationTest.TestProviderConfiguration.class)
class ImageGenerationRetryIntegrationTest {
    private static final String SUCCESS_URL = "https://cdn.example.test/retried.png";
    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");
    private static final long RETRY_BACKOFF_SECONDS = 30;
    private static final MutableClock CLOCK = new MutableClock(START);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ImageGenerationDispatcher dispatcher;

    @Autowired
    private ModelProviderRepository providerRepository;

    @Autowired
    private AiModelRepository modelRepository;

    @BeforeEach
    void resetClock() {
        CLOCK.set(START);
    }

    @Test
    void retryableFailuresKeepHoldAndSucceedOnThirdAttempt() throws Exception {
        TestActor actor = createActor("retry-success");
        fundAccount(actor.userId(), "100.0000");
        ModelDefinition model = createModel("test-image-retry-success", "25.0000");
        long taskId = submitTask(actor, model.modelCode(), "Retryable lighthouse " + UUID.randomUUID());
        assertAccount(actor, "75.0000", "25.0000");
        assertLedger(actor, taskId, "25.0000", "FREEZE");

        assertThat(dispatcher.dispatchTask(taskId)).isTrue();
        expectTask(actor, taskId, "PENDING", "FROZEN", 1);
        assertAccount(actor, "75.0000", "25.0000");
        assertLedger(actor, taskId, "25.0000", "FREEZE");
        assertThat(eventTypes(actor, taskId)).containsExactly("CREATED", "PROCESSING", "RETRY_SCHEDULED");
        assertThat(nextAttemptAt(taskId)).isEqualTo(START.plusSeconds(RETRY_BACKOFF_SECONDS));

        CLOCK.set(START.plusSeconds(RETRY_BACKOFF_SECONDS - 1));
        dispatcher.dispatchPending(100);
        expectTask(actor, taskId, "PENDING", "FROZEN", 1);
        assertThat(eventTypes(actor, taskId)).containsExactly("CREATED", "PROCESSING", "RETRY_SCHEDULED");

        CLOCK.set(START.plusSeconds(RETRY_BACKOFF_SECONDS));
        dispatcher.dispatchPending(100);
        expectTask(actor, taskId, "PENDING", "FROZEN", 2);
        assertAccount(actor, "75.0000", "25.0000");
        assertLedger(actor, taskId, "25.0000", "FREEZE");
        assertThat(nextAttemptAt(taskId)).isEqualTo(START.plusSeconds(RETRY_BACKOFF_SECONDS * 2));
        assertThat(eventTypes(actor, taskId)).containsExactly(
                "CREATED", "PROCESSING", "RETRY_SCHEDULED", "PROCESSING", "RETRY_SCHEDULED");

        CLOCK.set(START.plusSeconds(RETRY_BACKOFF_SECONDS * 2));
        dispatcher.dispatchPending(100);
        mockMvc.perform(get(API_PATH + "/image-generations/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                .andExpect(jsonPath("$.resultUrl").value(SUCCESS_URL))
                .andExpect(jsonPath("$.resultAssetId").isNumber())
                .andExpect(jsonPath("$.attemptCount").value(3));
        assertThat(nextAttemptAt(taskId)).isNull();
        assertAccount(actor, "75.0000", "0.0000");
        assertLedger(actor, taskId, "25.0000", "SETTLE", "FREEZE");
        assertThat(eventTypes(actor, taskId)).containsExactly(
                "CREATED",
                "PROCESSING",
                "RETRY_SCHEDULED",
                "PROCESSING",
                "RETRY_SCHEDULED",
                "PROCESSING",
                "SUCCEEDED");

        assertThat(dispatcher.dispatchTask(taskId)).isFalse();
        assertAccount(actor, "75.0000", "0.0000");
    }

    @Test
    void exhaustingMaxAttemptsFailsAndRefundsHold() throws Exception {
        TestActor actor = createActor("retry-exhausted");
        fundAccount(actor.userId(), "40.0000");
        ModelDefinition model = createModel("test-image-retry-exhausted", "10.0000");
        long taskId = submitTask(actor, model.modelCode(), "Always unavailable " + UUID.randomUUID());
        assertAccount(actor, "30.0000", "10.0000");

        assertThat(dispatcher.dispatchTask(taskId)).isTrue();
        expectTask(actor, taskId, "PENDING", "FROZEN", 1);
        assertAccount(actor, "30.0000", "10.0000");
        assertLedger(actor, taskId, "10.0000", "FREEZE");

        CLOCK.set(START.plusSeconds(RETRY_BACKOFF_SECONDS));
        dispatcher.dispatchPending(100);
        expectTask(actor, taskId, "PENDING", "FROZEN", 2);
        assertAccount(actor, "30.0000", "10.0000");
        assertLedger(actor, taskId, "10.0000", "FREEZE");
        assertThat(eventTypes(actor, taskId)).containsExactly(
                "CREATED", "PROCESSING", "RETRY_SCHEDULED", "PROCESSING", "RETRY_SCHEDULED");

        CLOCK.set(START.plusSeconds(RETRY_BACKOFF_SECONDS * 2));
        dispatcher.dispatchPending(100);
        mockMvc.perform(get(API_PATH + "/image-generations/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.errorCode").value("TEST_PROVIDER_UNAVAILABLE"))
                .andExpect(jsonPath("$.errorMessage").value("Test provider is temporarily unavailable."))
                .andExpect(jsonPath("$.attemptCount").value(3));
        assertThat(nextAttemptAt(taskId)).isNull();
        assertAccount(actor, "40.0000", "0.0000");
        assertLedger(actor, taskId, "10.0000", "REFUND", "FREEZE");
        assertThat(eventTypes(actor, taskId)).containsExactly(
                "CREATED",
                "PROCESSING",
                "RETRY_SCHEDULED",
                "PROCESSING",
                "RETRY_SCHEDULED",
                "PROCESSING",
                "FAILED");

        assertThat(dispatcher.dispatchTask(taskId)).isFalse();
        assertLedger(actor, taskId, "10.0000", "REFUND", "FREEZE");
    }

    @Test
    void nonRetryableFailureRefundsImmediately() throws Exception {
        TestActor actor = createActor("retry-rejected");
        fundAccount(actor.userId(), "40.0000");
        ModelDefinition model = createModel("test-image-retry-rejected", "10.0000");
        long taskId = submitTask(actor, model.modelCode(), "Rejected lighthouse " + UUID.randomUUID());
        assertAccount(actor, "30.0000", "10.0000");

        assertThat(dispatcher.dispatchTask(taskId)).isTrue();
        mockMvc.perform(get(API_PATH + "/image-generations/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.errorCode").value("TEST_PROVIDER_REJECTED"))
                .andExpect(jsonPath("$.errorMessage").value("Test provider rejected the request."))
                .andExpect(jsonPath("$.attemptCount").value(1));
        assertThat(nextAttemptAt(taskId)).isNull();
        assertAccount(actor, "40.0000", "0.0000");
        assertLedger(actor, taskId, "10.0000", "REFUND", "FREEZE");
        assertThat(eventTypes(actor, taskId)).containsExactly("CREATED", "PROCESSING", "FAILED");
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
        String body = "{\"modelCode\":\"" + modelCode + "\",\"prompt\":\"" + prompt + "\","
                + "\"size\":\"1024x1024\",\"idempotencyKey\":\"idem-" + UUID.randomUUID() + "\"}";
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

    private void expectTask(TestActor actor, long taskId, String status, String billingStatus, int attemptCount)
            throws Exception {
        mockMvc.perform(get(API_PATH + "/image-generations/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.billingStatus").value(billingStatus))
                .andExpect(jsonPath("$.attemptCount").value(attemptCount));
    }

    private Instant nextAttemptAt(long taskId) {
        OffsetDateTime nextAttemptAt = jdbcTemplate.queryForObject(
                "select next_attempt_at from rh_image_generation_task where id = ?",
                (resultSet, rowNumber) -> resultSet.getObject("next_attempt_at", OffsetDateTime.class),
                taskId);
        return nextAttemptAt == null ? null : nextAttemptAt.toInstant();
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

    private ModelDefinition createModel(String protocol, String unitCost) {
        Instant now = Instant.now();
        String suffix = UUID.randomUUID().toString().replace("-", "");
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix,
                "Retry test provider",
                protocol,
                "http://provider.invalid",
                null,
                true,
                now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "model-" + suffix,
                "Retry test image model",
                "IMAGE",
                new BigDecimal(unitCost),
                true,
                now));
        return new ModelDefinition(model.getModelCode());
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

    private static final class MutableClock extends Clock {
        private volatile Instant current;
        private final ZoneId zone;

        private MutableClock(Instant current, ZoneId zone) {
            this.current = current;
            this.zone = zone;
        }

        private MutableClock(Instant current) {
            this(current, ZoneOffset.UTC);
        }

        private void set(Instant instant) {
            this.current = instant;
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableClock(current, zone);
        }

        @Override
        public Instant instant() {
            return current;
        }
    }

    @TestConfiguration
    static class TestProviderConfiguration {
        @Bean
        @Primary
        Clock testClock() {
            return CLOCK;
        }

        @Bean
        ImageProviderClient retryThenSuccessImageProviderClient() {
            return new ImageProviderClient() {
                private final Map<String, Integer> attemptsByPrompt = new HashMap<>();

                @Override
                public String protocol() {
                    return "test-image-retry-success";
                }

                @Override
                public ImageProviderResult generate(ImageProviderRequest request) {
                    int attempt = attemptsByPrompt.merge(request.prompt(), 1, Integer::sum);
                    if (attempt <= 2) {
                        throw new ImageProviderException(
                                "TEST_PROVIDER_UNAVAILABLE",
                                "Test provider is temporarily unavailable.",
                                true);
                    }
                    return new ImageProviderResult(SUCCESS_URL);
                }
            };
        }

        @Bean
        ImageProviderClient alwaysRetryableFailingImageProviderClient() {
            return new ImageProviderClient() {
                @Override
                public String protocol() {
                    return "test-image-retry-exhausted";
                }

                @Override
                public ImageProviderResult generate(ImageProviderRequest request) {
                    throw new ImageProviderException(
                            "TEST_PROVIDER_UNAVAILABLE",
                            "Test provider is temporarily unavailable.",
                            true);
                }
            };
        }

        @Bean
        ImageProviderClient rejectedImageProviderClient() {
            return new ImageProviderClient() {
                @Override
                public String protocol() {
                    return "test-image-retry-rejected";
                }

                @Override
                public ImageProviderResult generate(ImageProviderRequest request) {
                    throw new ImageProviderException(
                            "TEST_PROVIDER_REJECTED",
                            "Test provider rejected the request.");
                }
            };
        }
    }
}
