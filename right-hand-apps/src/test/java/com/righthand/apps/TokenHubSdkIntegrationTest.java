package com.righthand.apps;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.apps.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.model.configuration.TokenHubModelProperties;
import com.righthand.model.entity.model.AiModelEntity;
import com.righthand.model.repository.model.AiModelRepository;
import com.righthand.model.service.model.ModelMgtService;
import com.righthand.model.service.model.SaveModelCommand;
import com.righthand.model.service.provider.SaveModelProviderCommand;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TokenHubSdkIntegrationTest {
    private static final MockTokenHubApiServer MOCK = MockTokenHubApiServer.start();
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String SECRET_ID = "tokenhub-sdk-test-secret-id";
    private static final String SECRET_KEY = "tokenhub-sdk-test-secret-key";
    private static final String SESSION_TOKEN = "tokenhub-sdk-test-session-token";
    private static final String MANAGE = "model:manage";

    @DynamicPropertySource
    static void tokenHubProperties(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.datasource.url",
                () -> "jdbc:h2:mem:right_hand_tokenhub_sdk;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        registry.add("right-hand.model.tokenhub.endpoint", MOCK::baseUrl);
        registry.add("right-hand.model.tokenhub.region", () -> "ap-guangzhou");
        registry.add("right-hand.model.tokenhub.request-timeout-ms", () -> "5000");
        registry.add("right-hand.model.tokenhub.connect-timeout-ms", () -> "5000");
        registry.add("TENCENTCLOUD_SECRET_ID", () -> SECRET_ID);
        registry.add("TENCENTCLOUD_SECRET_KEY", () -> SECRET_KEY);
        registry.add("TENCENTCLOUD_SESSION_TOKEN", () -> SESSION_TOKEN);
    }

    @AfterAll
    static void stopMockServer() {
        MOCK.close();
    }

    @BeforeEach
    void resetMockServer() {
        MOCK.reset();
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ModelMgtService modelMgtService;

    @Autowired
    private AiModelRepository modelRepository;

    @Autowired
    private ConfigurableEnvironment environment;

    @Test
    void listsModelsThroughOfficialSdkWithPagingFilteringAndSuggestedCapability() throws Exception {
        String suffix = uniqueSuffix();
        String textOne = "text-one-" + suffix;
        String textTwo = "text-two-" + suffix;
        String textThree = "text-three-" + suffix;
        String visionOne = "vision-one-" + suffix;
        MOCK.setModels(List.of(
                model(textOne, "text-name-one", "Text One", "Text", "online"),
                model(textTwo, "text-name-two", "Text Two", "Text", "online"),
                model(textThree, "text-name-three", "Text Three", "Text", "online"),
                model(visionOne, "vision-name", "Vision One", "Vision", "online")));
        long providerId = createProvider("tokenhub-chat");

        mockMvc.perform(get(modelsUrl(providerId))
                        .param("modelType", "Text")
                        .param("page", "0")
                        .param("size", "2")
                        .with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].modelId").value(textOne))
                .andExpect(jsonPath("$.items[0].modelName").value("text-name-one"))
                .andExpect(jsonPath("$.items[0].displayName").value("Text One"))
                .andExpect(jsonPath("$.items[0].modelType").value("Text"))
                .andExpect(jsonPath("$.items[0].status").value("online"))
                .andExpect(jsonPath("$.items[0].brand").value("Tencent Cloud"))
                .andExpect(jsonPath("$.items[0].provider").value("Tencent"))
                .andExpect(jsonPath("$.items[0].description").value("Description for " + textOne))
                .andExpect(jsonPath("$.items[0].suggestedCapability").value("TEXT"))
                .andExpect(jsonPath("$.data").doesNotExist());

        mockMvc.perform(get(modelsUrl(providerId))
                        .param("modelType", "Text")
                        .param("page", "1")
                        .param("size", "2")
                        .with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].modelId").value(textThree))
                .andExpect(jsonPath("$.items[0].suggestedCapability").value("TEXT"));

        String visionBody = mockMvc.perform(get(modelsUrl(providerId))
                        .param("modelType", "Vision")
                        .with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andReturn()
                .getResponse()
                .getContentAsString();
        Object visionSuggestion = JsonPath.read(visionBody, "$.items[0].suggestedCapability");
        assertThat(visionSuggestion).isNull();

        mockMvc.perform(get(modelsUrl(providerId)).param("size", "100").with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.items.length()").value(4));

        List<MockTokenHubApiServer.RecordedRequest> calls = MOCK.actions("DescribeModelList");
        assertThat(calls).hasSize(4);
        MockTokenHubApiServer.RecordedRequest first = calls.get(0);
        assertThat(first.method()).isEqualTo("POST");
        assertThat(first.path()).isEqualTo("/");
        assertThat(first.header("X-TC-Action")).isEqualTo("DescribeModelList");
        assertThat(first.header("X-TC-Region")).isEqualTo("ap-guangzhou");
        assertThat(first.header("X-TC-Token")).isEqualTo(SESSION_TOKEN);
        assertThat(first.header("Authorization")).startsWith("TC3-HMAC-SHA256 ");
        JsonNode firstBody = first.json();
        assertThat(firstBody.get("ModelTypes").size()).isEqualTo(1);
        assertThat(firstBody.get("ModelTypes").get(0).stringValue()).isEqualTo("Text");
        assertThat(firstBody.get("Limit").longValue()).isEqualTo(2L);
        assertThat(firstBody.get("Offset").longValue()).isEqualTo(0L);
        JsonNode secondBody = calls.get(1).json();
        assertThat(secondBody.get("Offset").longValue()).isEqualTo(2L);
        assertThat(secondBody.get("Limit").longValue()).isEqualTo(2L);
        assertThat(calls.get(2).json().get("ModelTypes").get(0).stringValue()).isEqualTo("Vision");
        assertThat(calls.get(3).json().get("ModelTypes")).isNull();
        assertThat(calls.get(3).json().get("Limit").longValue()).isEqualTo(100L);
    }

    @Test
    void listsModelEndpointsThroughOfficialSdk() throws Exception {
        String suffix = uniqueSuffix();
        String endpointOne = "ep-one-" + suffix;
        String endpointTwo = "ep-two-" + suffix;
        MOCK.setEndpoints(List.of(
                endpoint(endpointOne, "Endpoint One", "text-one", "Text One", "ACTIVE", "online", true),
                endpoint(endpointTwo, "Endpoint Two", "text-two", "Text Two", "INACTIVE", "offline", false)));
        long providerId = createProvider("tokenhub-chat");

        mockMvc.perform(get(endpointsUrl(providerId))
                        .param("page", "0")
                        .param("size", "1")
                        .with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].endpointId").value(endpointOne))
                .andExpect(jsonPath("$.items[0].endpointName").value("Endpoint One"))
                .andExpect(jsonPath("$.items[0].modelId").value("text-one"))
                .andExpect(jsonPath("$.items[0].modelName").value("Text One"))
                .andExpect(jsonPath("$.items[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.items[0].modelStatus").value("online"))
                .andExpect(jsonPath("$.items[0].serviceType").value("TEXT_GENERATION"))
                .andExpect(jsonPath("$.items[0].chargeType").value("TOKEN"))
                .andExpect(jsonPath("$.items[0].paymentEnabled").value(true))
                .andExpect(jsonPath("$.items[0].modelChargeUnit").value("TOKEN"))
                .andExpect(jsonPath("$.items[0].rpm").value(60))
                .andExpect(jsonPath("$.items[0].tpm").value(120000));

        mockMvc.perform(get(endpointsUrl(providerId))
                        .param("page", "1")
                        .param("size", "1")
                        .with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].endpointId").value(endpointTwo))
                .andExpect(jsonPath("$.items[0].paymentEnabled").value(false));

        List<MockTokenHubApiServer.RecordedRequest> calls = MOCK.actions("DescribeModelEndpointList");
        assertThat(calls).hasSize(2);
        assertThat(calls.get(0).header("X-TC-Action")).isEqualTo("DescribeModelEndpointList");
        assertThat(calls.get(0).json().get("Limit").longValue()).isEqualTo(1L);
        assertThat(calls.get(0).json().get("Offset").longValue()).isEqualTo(0L);
        assertThat(calls.get(1).json().get("Offset").longValue()).isEqualTo(1L);
    }

    @Test
    void syncImportsOnlineTextModelsAndSkipsExistingAndOfflineModels() throws Exception {
        String suffix = uniqueSuffix();
        String importedId = "text-new-" + suffix;
        String existingSameId = "text-same-" + suffix;
        String existingOtherId = "text-other-" + suffix;
        String offlineId = "text-offline-" + suffix;
        String visionId = "vision-skip-" + suffix;
        long providerId = createProvider("tokenhub-chat");
        long otherProviderId = createProvider("tokenhub-chat");
        long existingSameRow = createModel(providerId, existingSameId, "Existing same", "LEGACY", "9.0000", false);
        long existingOtherRow = createModel(otherProviderId, existingOtherId, "Existing other", "OTHER", "7.0000", true);

        MOCK.setModels(List.of(
                model(importedId, "text-new-name", "New Text Model", "Text", "online"),
                model(existingSameId, "text-same-name", "Existing Same", "Text", "online"),
                model(existingOtherId, "text-other-name", "Existing Other", "Text", "online"),
                model(offlineId, "text-offline-name", "Offline Text", "Text", "offline"),
                model(visionId, "vision-name", "Vision Model", "Vision", "online")));

        mockMvc.perform(post(modelsUrl(providerId) + "/sync")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"capability\":\"TEXT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scanned").value(4))
                .andExpect(jsonPath("$.imported").value(1))
                .andExpect(jsonPath("$.skippedExisting").value(2))
                .andExpect(jsonPath("$.skippedNotOnline").value(1))
                .andExpect(jsonPath("$.importedModelIds.length()").value(1))
                .andExpect(jsonPath("$.importedModelIds[0]").value(importedId));

        AiModelEntity imported = modelRepository.findByModelCode(importedId).orElseThrow();
        assertThat(imported.getProviderId()).isEqualTo(providerId);
        assertThat(imported.getDisplayName()).isEqualTo("New Text Model");
        assertThat(imported.getCapability()).isEqualTo("TEXT");
        assertThat(imported.getUnitCost()).isEqualByComparingTo("0.0000");
        assertThat(imported.isEnabled()).isTrue();
        assertThat(imported.getLifecycleStatus()).isEqualTo("ACTIVE");

        AiModelEntity existingSame = modelRepository.findByModelCode(existingSameId).orElseThrow();
        assertThat(existingSame.getId()).isEqualTo(existingSameRow);
        assertThat(existingSame.getCapability()).isEqualTo("LEGACY");
        assertThat(existingSame.getUnitCost()).isEqualByComparingTo("9.0000");
        assertThat(existingSame.isEnabled()).isFalse();
        AiModelEntity existingOther = modelRepository.findByModelCode(existingOtherId).orElseThrow();
        assertThat(existingOther.getId()).isEqualTo(existingOtherRow);
        assertThat(existingOther.getProviderId()).isEqualTo(otherProviderId);
        assertThat(existingOther.getCapability()).isEqualTo("OTHER");
        assertThat(existingOther.isEnabled()).isTrue();
        assertThat(modelRepository.findByModelCode(offlineId)).isEmpty();
        assertThat(modelRepository.findByModelCode(visionId)).isEmpty();

        List<MockTokenHubApiServer.RecordedRequest> calls = MOCK.actions("DescribeModelList");
        assertThat(calls).hasSize(1);
        JsonNode requestBody = calls.getFirst().json();
        assertThat(requestBody.get("ModelTypes").size()).isEqualTo(1);
        assertThat(requestBody.get("ModelTypes").get(0).stringValue()).isEqualTo("Text");
        assertThat(requestBody.get("Limit").longValue()).isEqualTo(100L);
        assertThat(requestBody.get("Offset").longValue()).isEqualTo(0L);
    }

    @Test
    void syncAppliesModelIdsFilterAndExplicitOptions() throws Exception {
        String suffix = uniqueSuffix();
        String longId = "text-long-" + suffix;
        String fallbackId = "text-fallback-" + suffix;
        String ignoredId = "text-ignored-" + suffix;
        long providerId = createProvider("tokenhub-chat");
        MOCK.setModels(List.of(
                model(longId, "Long Model Name", "L".repeat(150), "Text", "online"),
                model(fallbackId, "Fallback Model Name", null, "Text", "online"),
                model(ignoredId, "Ignored Name", "Ignored Display", "Text", "online")));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("modelType", "Text");
        payload.put("capability", "CUSTOM_CAP");
        payload.put("enabled", false);
        payload.put("unitCost", new BigDecimal("1.2345"));
        payload.put("modelIds", List.of(longId, fallbackId));

        mockMvc.perform(post(modelsUrl(providerId) + "/sync")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(payload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scanned").value(2))
                .andExpect(jsonPath("$.imported").value(2))
                .andExpect(jsonPath("$.skippedExisting").value(0))
                .andExpect(jsonPath("$.skippedNotOnline").value(0))
                .andExpect(jsonPath("$.importedModelIds[0]").value(longId))
                .andExpect(jsonPath("$.importedModelIds[1]").value(fallbackId));

        AiModelEntity longModel = modelRepository.findByModelCode(longId).orElseThrow();
        assertThat(longModel.getDisplayName()).isEqualTo("L".repeat(128));
        assertThat(longModel.getCapability()).isEqualTo("CUSTOM_CAP");
        assertThat(longModel.getUnitCost()).isEqualByComparingTo("1.2345");
        assertThat(longModel.isEnabled()).isFalse();
        AiModelEntity fallbackModel = modelRepository.findByModelCode(fallbackId).orElseThrow();
        assertThat(fallbackModel.getDisplayName()).isEqualTo("Fallback Model Name");
        assertThat(modelRepository.findByModelCode(ignoredId)).isEmpty();
    }

    @Test
    void syncPagesThroughAllModelListPagesInBatchesOfOneHundred() throws Exception {
        String suffix = uniqueSuffix();
        String prefix = "text-page-" + suffix + "-";
        List<Map<String, Object>> dataset = new ArrayList<>();
        for (int index = 0; index < 105; index++) {
            dataset.add(model(prefix + index, "name-" + index, "Display " + index, "Text", "online"));
        }
        MOCK.setModels(dataset);
        long providerId = createProvider("tokenhub-chat");

        mockMvc.perform(post(modelsUrl(providerId) + "/sync")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"capability\":\"TEXT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scanned").value(105))
                .andExpect(jsonPath("$.imported").value(105))
                .andExpect(jsonPath("$.skippedExisting").value(0))
                .andExpect(jsonPath("$.skippedNotOnline").value(0))
                .andExpect(jsonPath("$.importedModelIds.length()").value(105));

        List<MockTokenHubApiServer.RecordedRequest> calls = MOCK.actions("DescribeModelList");
        assertThat(calls).hasSize(2);
        assertThat(calls.get(0).json().get("Limit").longValue()).isEqualTo(100L);
        assertThat(calls.get(0).json().get("Offset").longValue()).isEqualTo(0L);
        assertThat(calls.get(0).json().get("ModelTypes").get(0).stringValue()).isEqualTo("Text");
        assertThat(calls.get(1).json().get("Limit").longValue()).isEqualTo(100L);
        assertThat(calls.get(1).json().get("Offset").longValue()).isEqualTo(100L);
        assertThat(modelRepository.findByProviderIdOrderByIdAsc(providerId)).hasSize(105);
        assertThat(modelRepository.existsByModelCode(prefix + "0")).isTrue();
        assertThat(modelRepository.existsByModelCode(prefix + "104")).isTrue();
    }

    @Test
    void missingCredentialsReturnStableDomainErrorWithoutRevealingValues() throws Exception {
        long providerId = createProvider("tokenhub-chat");
        MapPropertySource missingId = new MapPropertySource(
                "tokenhub-missing-secret-id", Map.of("TENCENTCLOUD_SECRET_ID", ""));
        environment.getPropertySources().addFirst(missingId);
        try {
            String body = mockMvc.perform(get(modelsUrl(providerId)).with(manager()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("TOKENHUB_SDK_NOT_CONFIGURED"))
                    .andExpect(jsonPath("$.traceId").isNotEmpty())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            String message = JsonPath.read(body, "$.message");
            assertThat(message).contains("TENCENTCLOUD_SECRET_ID");
            assertThat(message).doesNotContain(SECRET_ID, SECRET_KEY, SESSION_TOKEN);
        } finally {
            environment.getPropertySources().remove("tokenhub-missing-secret-id");
        }
        assertThat(MOCK.actions("DescribeModelList")).isEmpty();

        MapPropertySource missingKey = new MapPropertySource(
                "tokenhub-missing-secret-key",
                Map.of("TENCENTCLOUD_SECRET_ID", SECRET_ID, "TENCENTCLOUD_SECRET_KEY", ""));
        environment.getPropertySources().addFirst(missingKey);
        try {
            String body = mockMvc.perform(get(modelsUrl(providerId)).with(manager()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("TOKENHUB_SDK_NOT_CONFIGURED"))
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            String message = JsonPath.read(body, "$.message");
            assertThat(message).contains("TENCENTCLOUD_SECRET_KEY");
            assertThat(message).doesNotContain(SECRET_ID, SECRET_KEY, SESSION_TOKEN);
        } finally {
            environment.getPropertySources().remove("tokenhub-missing-secret-key");
        }
    }

    @Test
    void sdkErrorsAreTranslatedToSafeDomainErrors() throws Exception {
        long providerId = createProvider("tokenhub-chat");

        MOCK.failWithApiError("AuthFailure.SignatureFailure", "signature check failed");
        String authBody = mockMvc.perform(get(modelsUrl(providerId)).with(manager()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TOKENHUB_SDK_AUTH_FAILED"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat((String) JsonPath.read(authBody, "$.message"))
                .contains("AuthFailure.SignatureFailure")
                .doesNotContain(SECRET_ID, SECRET_KEY, SESSION_TOKEN);

        MOCK.clearFailure();
        MOCK.failWithApiError("InvalidParameterValue.ModelTypes", "unsupported model type");
        String requestFailureBody = mockMvc.perform(get(modelsUrl(providerId)).with(manager()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TOKENHUB_SDK_REQUEST_FAILED"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat((String) JsonPath.read(requestFailureBody, "$.message"))
                .contains("InvalidParameterValue.ModelTypes");

        MOCK.clearFailure();
        MOCK.failWithHttpStatus(401);
        String unauthorizedBody = mockMvc.perform(get(modelsUrl(providerId)).with(manager()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TOKENHUB_SDK_AUTH_FAILED"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat((String) JsonPath.read(unauthorizedBody, "$.message")).contains("401");

        MOCK.clearFailure();
        String longCode = "E".repeat(300);
        MOCK.failWithApiError(longCode, "M".repeat(600));
        String truncatedBody = mockMvc.perform(get(modelsUrl(providerId)).with(manager()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TOKENHUB_SDK_REQUEST_FAILED"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String truncatedMessage = JsonPath.read(truncatedBody, "$.message");
        assertThat(truncatedMessage.length()).isLessThan(500);
        assertThat(truncatedMessage).doesNotContain(longCode);
    }

    @Test
    void managementEndpointsRequireModelManageAuthority() throws Exception {
        long providerId = createProvider("tokenhub-chat");
        String syncBody = "{\"capability\":\"TEXT\"}";

        mockMvc.perform(get(modelsUrl(providerId))).andExpect(status().isUnauthorized());
        mockMvc.perform(get(endpointsUrl(providerId))).andExpect(status().isUnauthorized());
        mockMvc.perform(post(modelsUrl(providerId) + "/sync")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(syncBody))
                .andExpect(status().isUnauthorized());

        RequestPostProcessor reader = auth("tokenhub-reader-" + uniqueSuffix(), "model:read");
        mockMvc.perform(get(modelsUrl(providerId)).with(reader))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(endpointsUrl(providerId)).with(reader))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(modelsUrl(providerId) + "/sync")
                        .with(reader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(syncBody))
                .andExpect(status().isForbidden());

        mockMvc.perform(get(modelsUrl(providerId)).with(manager())).andExpect(status().isOk());
    }

    @Test
    void rejectsNonTokenHubProvidersAndUnknownProviders() throws Exception {
        long otherProviderId = createProvider("openai");
        mockMvc.perform(get(modelsUrl(otherProviderId)).with(manager()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("NOT_TOKENHUB_PROVIDER"));
        mockMvc.perform(get(endpointsUrl(otherProviderId)).with(manager()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("NOT_TOKENHUB_PROVIDER"));
        mockMvc.perform(post(modelsUrl(otherProviderId) + "/sync")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"capability\":\"TEXT\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("NOT_TOKENHUB_PROVIDER"));

        mockMvc.perform(get(API_PATH + "/model-providers/" + Long.MAX_VALUE + "/tokenhub/models").with(manager()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MODEL_PROVIDER_NOT_FOUND"));
        assertThat(MOCK.requests()).isEmpty();
    }

    @Test
    void rejectsInvalidModelTypesAndPaging() throws Exception {
        long providerId = createProvider("tokenhub-chat");

        mockMvc.perform(get(modelsUrl(providerId)).param("modelType", "text").with(manager()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKENHUB_MODEL_TYPE"));
        mockMvc.perform(get(modelsUrl(providerId)).param("modelType", "Image").with(manager()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKENHUB_MODEL_TYPE"));
        mockMvc.perform(get(modelsUrl(providerId)).param("page", "-1").with(manager()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));
        mockMvc.perform(get(modelsUrl(providerId)).param("size", "101").with(manager()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(get(endpointsUrl(providerId)).param("size", "0").with(manager()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(post(modelsUrl(providerId) + "/sync")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"capability\":\"TEXT\",\"modelType\":\"text\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TOKENHUB_MODEL_TYPE"));
        assertThat(MOCK.requests()).isEmpty();
    }

    @Test
    void invalidSyncRequestsAreRejectedBeforeCallingTheSdk() throws Exception {
        long providerId = createProvider("tokenhub-chat");

        expectSyncValidationFailure(providerId, "{\"modelType\":\"Text\"}", "capability");
        expectSyncValidationFailure(providerId, "{\"capability\":\"   \"}", "capability");
        expectSyncValidationFailure(providerId, "{\"capability\":\"TEXT\",\"unitCost\":-1}", "unitCost");
        expectSyncValidationFailure(providerId, "{\"capability\":\"TEXT\",\"unitCost\":1.23456}", "unitCost");
        assertThat(MOCK.requests()).isEmpty();
    }

    @Test
    void modelPropertiesDefaultToDocumentedTencentCloudSettings() {
        TokenHubModelProperties properties = new TokenHubModelProperties();
        assertThat(properties.getRegion()).isEqualTo("ap-guangzhou");
        assertThat(properties.getSecretIdEnv()).isEqualTo("TENCENTCLOUD_SECRET_ID");
        assertThat(properties.getSecretKeyEnv()).isEqualTo("TENCENTCLOUD_SECRET_KEY");
        assertThat(properties.getSessionTokenEnv()).isEqualTo("TENCENTCLOUD_SESSION_TOKEN");
        assertThat(properties.getEndpoint()).isNull();
        assertThat(properties.getRequestTimeoutMs()).isEqualTo(30_000);
        assertThat(properties.getConnectTimeoutMs()).isEqualTo(5_000);
    }

    private void expectSyncValidationFailure(long providerId, String body, String field) throws Exception {
        String response = mockMvc.perform(post(modelsUrl(providerId) + "/sync")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        List<String> fields = JsonPath.read(response, "$.fieldErrors[*].field");
        assertThat(fields).contains(field);
    }

    private long createProvider(String protocol) {
        String code = "tokenhub-provider-" + uniqueSuffix();
        return modelMgtService
                .createProvider(new SaveModelProviderCommand(
                        code,
                        "TokenHub " + code,
                        protocol,
                        "https://tokenhub.example.test",
                        null,
                        true))
                .id();
    }

    private long createModel(
            long providerId, String code, String displayName, String capability, String unitCost, boolean enabled) {
        return modelMgtService
                .createModel(new SaveModelCommand(
                        providerId,
                        code,
                        displayName,
                        capability,
                        new BigDecimal(unitCost),
                        enabled))
                .id();
    }

    private static String modelsUrl(long providerId) {
        return API_PATH + "/model-providers/" + providerId + "/tokenhub/models";
    }

    private static String endpointsUrl(long providerId) {
        return API_PATH + "/model-providers/" + providerId + "/tokenhub/endpoints";
    }

    private static RequestPostProcessor manager() {
        return auth("tokenhub-mgt-" + uniqueSuffix(), MANAGE);
    }

    private static String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static Map<String, Object> model(
            String modelId, String modelName, String displayName, String modelType, String status) {
        Map<String, Object> model = new LinkedHashMap<>();
        model.put("ModelId", modelId);
        model.put("ModelName", modelName);
        model.put("DisplayName", displayName);
        model.put("ModelType", modelType);
        model.put("Status", status);
        model.put("Brand", "Tencent Cloud");
        model.put("Provider", "Tencent");
        model.put("Description", "Description for " + modelId);
        return model;
    }

    private static Map<String, Object> endpoint(
            String endpointId,
            String endpointName,
            String modelId,
            String modelName,
            String status,
            String modelStatus,
            boolean paymentEnabled) {
        Map<String, Object> endpoint = new LinkedHashMap<>();
        endpoint.put("EndpointId", endpointId);
        endpoint.put("EndpointName", endpointName);
        endpoint.put("ModelId", modelId);
        endpoint.put("ModelName", modelName);
        endpoint.put("Status", status);
        endpoint.put("ModelStatus", modelStatus);
        endpoint.put("ServiceType", "TEXT_GENERATION");
        endpoint.put("ChargeType", "TOKEN");
        endpoint.put("PaymentEnabled", paymentEnabled);
        endpoint.put("ModelChargeUnit", "TOKEN");
        endpoint.put("RPM", 60L);
        endpoint.put("TPM", 120000L);
        return endpoint;
    }
}
