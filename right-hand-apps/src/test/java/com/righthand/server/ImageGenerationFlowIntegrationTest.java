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
import java.time.Instant;
import java.util.List;
import java.util.UUID;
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
@Import(ImageGenerationFlowIntegrationTest.TestProviderConfiguration.class)
class ImageGenerationFlowIntegrationTest {
    private static final String SUCCESS_URL = "https://cdn.example.test/generated.png";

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

    @Test
    void imageGenerationChargesSettlesAndPersistsAsset() throws Exception {
        TestActor actor = createActor("gen-success");
        fundAccount(actor.userId(), "100.0000");
        ModelDefinition model = createModel("IMAGE", "test-image", "25.0000");

        RequestPostProcessor caller = actor.caller();
        String idempotencyKey = "idem-" + UUID.randomUUID();
        String body = submitBody(model.modelCode(), "A cinematic lighthouse", "1024x1024", idempotencyKey);

        MvcResult created = mockMvc.perform(post(API_PATH + "/image-generations")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.billingStatus").value("FROZEN"))
                .andReturn();
        long taskId = readLong(created.getResponse().getContentAsString(), "$.id");

        assertAccount(actor, "75.0000", "25.0000");

        assertThat(dispatcher.dispatchTask(taskId)).isTrue();
        mockMvc.perform(get(API_PATH + "/image-generations/" + taskId).with(caller))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                .andExpect(jsonPath("$.resultUrl").value(SUCCESS_URL))
                .andExpect(jsonPath("$.resultAssetId").isNumber())
                .andExpect(jsonPath("$.attemptCount").value(1));

        assertAccount(actor, "75.0000", "0.0000");
        assertThat(dispatcher.dispatchTask(taskId)).isFalse();
        assertAccount(actor, "75.0000", "0.0000");

        MvcResult events = mockMvc.perform(get(API_PATH + "/image-generations/" + taskId + "/events?afterSeq=0&limit=20")
                        .with(caller))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(3))
                .andReturn();
        List<String> eventTypes = JsonPath.read(events.getResponse().getContentAsString(), "$.items[*].eventType");
        assertThat(eventTypes).containsExactly("CREATED", "PROCESSING", "SUCCEEDED");

        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(caller))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].changeType").value("SETTLE"))
                .andExpect(jsonPath("$.items[1].changeType").value("FREEZE"));

        mockMvc.perform(post(API_PATH + "/image-generations")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value((int) taskId));
        assertAccount(actor, "75.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(caller))
                .andExpect(jsonPath("$.total").value(2));

        mockMvc.perform(post(API_PATH + "/image-generations")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(submitBody(model.modelCode(), "Different prompt", "1024x1024", idempotencyKey)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_CONFLICT"));
    }

    @Test
    void providerFailureRefundsHold() throws Exception {
        TestActor actor = createActor("gen-failure");
        fundAccount(actor.userId(), "40.0000");
        ModelDefinition model = createModel("IMAGE", "test-image-fail", "10.0000");
        String idempotencyKey = "fail-" + UUID.randomUUID();

        MvcResult created = mockMvc.perform(post(API_PATH + "/image-generations")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(submitBody(model.modelCode(), "A failed prompt", "1024x1024", idempotencyKey)))
                .andExpect(status().isCreated())
                .andReturn();
        long taskId = readLong(created.getResponse().getContentAsString(), "$.id");
        assertAccount(actor, "30.0000", "10.0000");

        assertThat(dispatcher.dispatchTask(taskId)).isTrue();
        mockMvc.perform(get(API_PATH + "/image-generations/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.errorCode").value("TEST_PROVIDER_FAILED"));
        assertAccount(actor, "40.0000", "0.0000");

        mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=20").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].changeType").value("REFUND"))
                .andExpect(jsonPath("$.items[1].changeType").value("FREEZE"));
    }

    @Test
    void insufficientBalanceRejectsBeforeTaskCreation() throws Exception {
        TestActor actor = createActor("gen-insufficient");
        fundAccount(actor.userId(), "5.0000");
        ModelDefinition model = createModel("IMAGE", "test-image", "25.0000");

        mockMvc.perform(post(API_PATH + "/image-generations")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(submitBody(model.modelCode(), "Too expensive", "1024x1024", "idem-" + UUID.randomUUID())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_BALANCE"));
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from rh_image_generation_task where owner_user_id = ?",
                Integer.class,
                actor.userId());
        assertThat(count).isZero();
        assertAccount(actor, "5.0000", "0.0000");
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

    private void assertAccount(TestActor actor, String available, String frozen) throws Exception {
        MvcResult result = mockMvc.perform(get(API_PATH + "/billing/account").with(actor.caller()))
                .andExpect(status().isOk())
                .andReturn();
        Number availableValue = JsonPath.read(result.getResponse().getContentAsString(), "$.availableBalance");
        Number frozenValue = JsonPath.read(result.getResponse().getContentAsString(), "$.frozenBalance");
        assertThat(new BigDecimal(availableValue.toString())).isEqualByComparingTo(available);
        assertThat(new BigDecimal(frozenValue.toString())).isEqualByComparingTo(frozen);
    }

    private ModelDefinition createModel(String capability, String protocol, String unitCost) {
        Instant now = Instant.now();
        String suffix = UUID.randomUUID().toString().replace("-", "");
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix,
                "Test provider",
                protocol,
                "http://provider.invalid",
                null,
                true,
                now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "model-" + suffix,
                "Test image model",
                capability,
                new BigDecimal(unitCost),
                true,
                now));
        return new ModelDefinition(model.getModelCode());
    }

    private static String submitBody(String modelCode, String prompt, String size, String idempotencyKey) {
        return "{\"modelCode\":\"" + modelCode + "\",\"prompt\":\"" + prompt + "\","
                + "\"size\":\"" + size + "\",\"idempotencyKey\":\"" + idempotencyKey + "\"}";
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private record TestActor(RequestPostProcessor caller, long userId) {
    }

    private record ModelDefinition(String modelCode) {
    }

    @TestConfiguration
    static class TestProviderConfiguration {
        @Bean
        ImageProviderClient testImageProviderClient() {
            return new ImageProviderClient() {
                @Override
                public String protocol() {
                    return "test-image";
                }

                @Override
                public ImageProviderResult generate(ImageProviderRequest request) {
                    return new ImageProviderResult(SUCCESS_URL);
                }
            };
        }

        @Bean
        ImageProviderClient failingImageProviderClient() {
            return new ImageProviderClient() {
                @Override
                public String protocol() {
                    return "test-image-fail";
                }

                @Override
                public ImageProviderResult generate(ImageProviderRequest request) {
                    throw new ImageProviderException("TEST_PROVIDER_FAILED", "Test provider failed.");
                }
            };
        }
    }
}
