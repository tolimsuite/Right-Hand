package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ModelMgtIntegrationTest {
    private static final String MANAGE = "model:manage";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void createProviderReturnsCreatedRepresentationAndLocation() throws Exception {
        String code = "provider-" + uniqueSuffix();
        String body = providerBody(
                code, "Provider " + code, "openai", "https://api.example.test/v1", "OPENAI_API_KEY", true);

        MvcResult created = mockMvc.perform(post(API_PATH + "/model-providers")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.displayName").value("Provider " + code))
                .andExpect(jsonPath("$.protocol").value("openai"))
                .andExpect(jsonPath("$.baseUrl").value("https://api.example.test/v1"))
                .andExpect(jsonPath("$.apiKeyEnv").value("OPENAI_API_KEY"))
                .andExpect(jsonPath("$.apiKey").doesNotExist())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andExpect(jsonPath("$.data").doesNotExist())
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long providerId = readLong(createdBody, "$.id");
        assertThat(created.getResponse().getHeader("Location"))
                .endsWith(API_PATH + "/model-providers/" + providerId);

        MvcResult fetched = mockMvc.perform(get(API_PATH + "/model-providers/" + providerId).with(manager()))
                .andExpect(status().isOk())
                .andReturn();
        String fetchedBody = fetched.getResponse().getContentAsString();
        assertThat(readLong(fetchedBody, "$.id")).isEqualTo(providerId);
        assertThat((String) JsonPath.read(fetchedBody, "$.code")).isEqualTo(code);
        assertThat((String) JsonPath.read(fetchedBody, "$.apiKeyEnv")).isEqualTo("OPENAI_API_KEY");
    }

    @Test
    void updateProviderReplacesEditableFieldsAndKeepsCreationTime() throws Exception {
        String code = "provider-" + uniqueSuffix();
        long providerId = createProvider(code);
        MvcResult before = mockMvc.perform(get(API_PATH + "/model-providers/" + providerId).with(manager()))
                .andExpect(status().isOk())
                .andReturn();
        String createdAt = JsonPath.read(before.getResponse().getContentAsString(), "$.createdAt");

        String updatedCode = "provider-updated-" + uniqueSuffix();
        MvcResult updated = mockMvc.perform(put(API_PATH + "/model-providers/" + providerId)
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(providerBody(
                                updatedCode,
                                "Updated provider",
                                "anthropic",
                                "https://updated.example.test",
                                "UPDATED_PROVIDER_KEY",
                                false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(updatedCode))
                .andExpect(jsonPath("$.displayName").value("Updated provider"))
                .andExpect(jsonPath("$.protocol").value("anthropic"))
                .andExpect(jsonPath("$.baseUrl").value("https://updated.example.test"))
                .andExpect(jsonPath("$.apiKeyEnv").value("UPDATED_PROVIDER_KEY"))
                .andExpect(jsonPath("$.enabled").value(false))
                .andReturn();
        String updatedBody = updated.getResponse().getContentAsString();
        assertThat(readLong(updatedBody, "$.id")).isEqualTo(providerId);
        assertThat((String) JsonPath.read(updatedBody, "$.createdAt")).isEqualTo(createdAt);

        mockMvc.perform(get(API_PATH + "/model-providers/" + providerId).with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(updatedCode))
                .andExpect(jsonPath("$.displayName").value("Updated provider"))
                .andExpect(jsonPath("$.enabled").value(false));
    }

    @Test
    void listProvidersReturnsPagedResponse() throws Exception {
        String firstCode = "provider-" + uniqueSuffix();
        String secondCode = "provider-" + uniqueSuffix();
        createProvider(firstCode);
        createProvider(secondCode);

        MvcResult result = mockMvc.perform(get(API_PATH + "/model-providers")
                        .param("page", "0")
                        .param("size", "100")
                        .with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(100))
                .andExpect(jsonPath("$.total").isNumber())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.data").doesNotExist())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        List<String> codes = JsonPath.read(body, "$.items[*].code");
        assertThat(codes).contains(firstCode, secondCode);
        assertThat(readLong(body, "$.total")).isGreaterThanOrEqualTo(2);

        mockMvc.perform(get(API_PATH + "/model-providers")
                        .param("page", "1")
                        .param("size", "1")
                        .with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.items.length()").value(1));
    }

    @Test
    void createModelReturnsCreatedRepresentationAndLocation() throws Exception {
        long providerId = createProvider("provider-" + uniqueSuffix());
        String modelCode = "model-" + uniqueSuffix();
        String capability = uniqueCapability();

        MvcResult created = mockMvc.perform(post(API_PATH + "/models")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(modelBody(
                                providerId, modelCode, "Model " + modelCode, capability, "12.5000", true)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.providerId").value((int) providerId))
                .andExpect(jsonPath("$.modelCode").value(modelCode))
                .andExpect(jsonPath("$.displayName").value("Model " + modelCode))
                .andExpect(jsonPath("$.capability").value(capability))
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andExpect(jsonPath("$.data").doesNotExist())
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long modelId = readLong(createdBody, "$.id");
        assertThat(created.getResponse().getHeader("Location"))
                .endsWith(API_PATH + "/models/" + modelId);
        assertThat(new BigDecimal(JsonPath.read(createdBody, "$.unitCost").toString()))
                .isEqualByComparingTo("12.5000");

        MvcResult fetched = mockMvc.perform(get(API_PATH + "/models/" + modelId).with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modelCode").value(modelCode))
                .andReturn();
        assertThat(readLong(fetched.getResponse().getContentAsString(), "$.providerId"))
                .isEqualTo(providerId);
    }

    @Test
    void updateModelReplacesEditableFieldsAndKeepsCreationTime() throws Exception {
        long originalProviderId = createProvider("provider-" + uniqueSuffix());
        long updatedProviderId = createProvider("provider-" + uniqueSuffix());
        String modelCode = "model-" + uniqueSuffix();
        long modelId = createModel(originalProviderId, modelCode, uniqueCapability());
        MvcResult before = mockMvc.perform(get(API_PATH + "/models/" + modelId).with(manager()))
                .andExpect(status().isOk())
                .andReturn();
        String createdAt = JsonPath.read(before.getResponse().getContentAsString(), "$.createdAt");

        String updatedCode = "model-updated-" + uniqueSuffix();
        String updatedCapability = uniqueCapability();
        MvcResult updated = mockMvc.perform(put(API_PATH + "/models/" + modelId)
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(modelBody(
                                updatedProviderId,
                                updatedCode,
                                "Updated model",
                                updatedCapability,
                                "33.7500",
                                false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) modelId))
                .andExpect(jsonPath("$.providerId").value((int) updatedProviderId))
                .andExpect(jsonPath("$.modelCode").value(updatedCode))
                .andExpect(jsonPath("$.displayName").value("Updated model"))
                .andExpect(jsonPath("$.capability").value(updatedCapability))
                .andExpect(jsonPath("$.enabled").value(false))
                .andReturn();
        String updatedBody = updated.getResponse().getContentAsString();
        assertThat(new BigDecimal(JsonPath.read(updatedBody, "$.unitCost").toString()))
                .isEqualByComparingTo("33.7500");
        assertThat((String) JsonPath.read(updatedBody, "$.createdAt")).isEqualTo(createdAt);

        mockMvc.perform(get(API_PATH + "/models/" + modelId).with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.providerId").value((int) updatedProviderId))
                .andExpect(jsonPath("$.modelCode").value(updatedCode))
                .andExpect(jsonPath("$.displayName").value("Updated model"))
                .andExpect(jsonPath("$.capability").value(updatedCapability))
                .andExpect(jsonPath("$.enabled").value(false));
    }

    @Test
    void listModelsFiltersByCapabilityAndReturnsPagedResponse() throws Exception {
        long providerId = createProvider("provider-" + uniqueSuffix());
        String capability = uniqueCapability();
        String firstCode = "model-" + uniqueSuffix();
        String secondCode = "model-" + uniqueSuffix();
        String otherCode = "model-" + uniqueSuffix();
        createModel(providerId, firstCode, capability);
        createModel(providerId, secondCode, capability);
        createModel(providerId, otherCode, uniqueCapability());

        MvcResult filtered = mockMvc.perform(get(API_PATH + "/models")
                        .param("capability", capability)
                        .param("page", "0")
                        .param("size", "10")
                        .with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andReturn();
        List<String> filteredCodes = JsonPath.read(
                filtered.getResponse().getContentAsString(), "$.items[*].modelCode");
        assertThat(filteredCodes).containsExactlyInAnyOrder(firstCode, secondCode);

        MvcResult unfiltered = mockMvc.perform(get(API_PATH + "/models")
                        .param("page", "0")
                        .param("size", "100")
                        .with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andReturn();
        List<String> allCodes = JsonPath.read(
                unfiltered.getResponse().getContentAsString(), "$.items[*].modelCode");
        assertThat(allCodes).contains(firstCode, secondCode, otherCode);

        mockMvc.perform(get(API_PATH + "/models")
                        .param("capability", capability)
                        .param("page", "1")
                        .param("size", "1")
                        .with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items.length()").value(1));
    }

    @Test
    void duplicateProviderCodeReturnsConflict() throws Exception {
        String firstCode = "provider-" + uniqueSuffix();
        String secondCode = "provider-" + uniqueSuffix();
        createProvider(firstCode);
        long secondId = createProvider(secondCode);

        mockMvc.perform(post(API_PATH + "/model-providers")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(providerBody(
                                firstCode, "Duplicate provider", "openai", "https://api.example.test", null, true)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MODEL_PROVIDER_CODE_CONFLICT"))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors").isArray());

        mockMvc.perform(put(API_PATH + "/model-providers/" + secondId)
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(providerBody(
                                firstCode, "Conflicting update", "openai", "https://api.example.test", null, true)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MODEL_PROVIDER_CODE_CONFLICT"));

        mockMvc.perform(get(API_PATH + "/model-providers/" + secondId).with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(secondCode));
    }

    @Test
    void duplicateModelCodeReturnsConflict() throws Exception {
        long providerId = createProvider("provider-" + uniqueSuffix());
        String firstCode = "model-" + uniqueSuffix();
        String secondCode = "model-" + uniqueSuffix();
        createModel(providerId, firstCode, uniqueCapability());
        long secondId = createModel(providerId, secondCode, uniqueCapability());

        mockMvc.perform(post(API_PATH + "/models")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(modelBody(
                                providerId, firstCode, "Duplicate model", uniqueCapability(), "1.0000", true)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MODEL_CODE_CONFLICT"))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors").isArray());

        mockMvc.perform(put(API_PATH + "/models/" + secondId)
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(modelBody(
                                providerId, firstCode, "Conflicting update", uniqueCapability(), "1.0000", true)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MODEL_CODE_CONFLICT"));

        mockMvc.perform(get(API_PATH + "/models/" + secondId).with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modelCode").value(secondCode));
    }

    @Test
    void modelWritesRequireExistingProvider() throws Exception {
        mockMvc.perform(post(API_PATH + "/models")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(modelBody(
                                Long.MAX_VALUE,
                                "model-" + uniqueSuffix(),
                                "Orphan model",
                                uniqueCapability(),
                                "1.0000",
                                true)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MODEL_PROVIDER_NOT_FOUND"));

        long providerId = createProvider("provider-" + uniqueSuffix());
        long modelId = createModel(providerId, "model-" + uniqueSuffix(), uniqueCapability());
        mockMvc.perform(put(API_PATH + "/models/" + modelId)
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(modelBody(
                                Long.MAX_VALUE,
                                "model-" + uniqueSuffix(),
                                "Reassigned model",
                                uniqueCapability(),
                                "1.0000",
                                true)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MODEL_PROVIDER_NOT_FOUND"));
    }

    @Test
    void unknownProviderAndModelReturnNotFound() throws Exception {
        mockMvc.perform(get(API_PATH + "/model-providers/" + Long.MAX_VALUE).with(manager()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MODEL_PROVIDER_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/models/" + Long.MAX_VALUE).with(manager()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MODEL_NOT_FOUND"));
    }

    @Test
    void managementEndpointsRequireModelManageAuthority() throws Exception {
        RequestPostProcessor caller = auth("reader-" + uniqueSuffix());
        String providerRequest = providerBody(
                "provider-" + uniqueSuffix(), "Denied provider", "openai", "https://api.example.test", null, true);
        String modelRequest = modelBody(
                1, "model-" + uniqueSuffix(), "Denied model", uniqueCapability(), "1.0000", true);

        expectForbidden(post(API_PATH + "/model-providers")
                .with(caller).contentType(MediaType.APPLICATION_JSON).content(providerRequest));
        expectForbidden(get(API_PATH + "/model-providers").with(caller));
        expectForbidden(get(API_PATH + "/model-providers/1").with(caller));
        expectForbidden(put(API_PATH + "/model-providers/1")
                .with(caller).contentType(MediaType.APPLICATION_JSON).content(providerRequest));
        expectForbidden(post(API_PATH + "/models")
                .with(caller).contentType(MediaType.APPLICATION_JSON).content(modelRequest));
        expectForbidden(get(API_PATH + "/models").with(caller));
        expectForbidden(get(API_PATH + "/models/1").with(caller));
        expectForbidden(put(API_PATH + "/models/1")
                .with(caller).contentType(MediaType.APPLICATION_JSON).content(modelRequest));
    }

    @Test
    void invalidProviderRequestReturnsValidationFailure() throws Exception {
        String invalidBody = "{\"code\":\" \",\"displayName\":\"\",\"protocol\":\"\","
                + "\"baseUrl\":\"\",\"apiKeyEnv\":\"\",\"enabled\":null}";

        MvcResult result = mockMvc.perform(post(API_PATH + "/model-providers")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value("Request validation failed."))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors").isArray())
                .andReturn();
        List<String> fields = JsonPath.read(
                result.getResponse().getContentAsString(), "$.fieldErrors[*].field");
        assertThat(fields).contains("code", "displayName", "protocol", "baseUrl", "enabled");

        mockMvc.perform(put(API_PATH + "/model-providers/1")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void invalidModelRequestReturnsValidationFailure() throws Exception {
        String invalidBody = "{\"providerId\":0,\"modelCode\":\"\",\"displayName\":\"\","
                + "\"capability\":\"\",\"unitCost\":1.12345,\"enabled\":null}";

        MvcResult result = mockMvc.perform(post(API_PATH + "/models")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors").isArray())
                .andReturn();
        List<String> fields = JsonPath.read(
                result.getResponse().getContentAsString(), "$.fieldErrors[*].field");
        assertThat(fields)
                .contains("providerId", "modelCode", "displayName", "capability", "unitCost", "enabled");

        mockMvc.perform(put(API_PATH + "/models/1")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void invalidPageParametersReturnValidationFailure() throws Exception {
        mockMvc.perform(get(API_PATH + "/models").param("page", "-1").param("size", "20").with(manager()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));
        mockMvc.perform(get(API_PATH + "/model-providers").param("page", "0").param("size", "101").with(manager()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
    }

    private void expectForbidden(MockHttpServletRequestBuilder request) throws Exception {
        mockMvc.perform(request)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    private long createProvider(String code) throws Exception {
        MvcResult result = mockMvc.perform(post(API_PATH + "/model-providers")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(providerBody(
                                code,
                                "Provider " + code,
                                "openai",
                                "https://provider.example.test",
                                "PROVIDER_API_KEY",
                                true)))
                .andExpect(status().isCreated())
                .andReturn();
        return readLong(result.getResponse().getContentAsString(), "$.id");
    }

    private long createModel(long providerId, String modelCode, String capability) throws Exception {
        MvcResult result = mockMvc.perform(post(API_PATH + "/models")
                        .with(manager())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(modelBody(
                                providerId, modelCode, "Model " + modelCode, capability, "8.0000", true)))
                .andExpect(status().isCreated())
                .andReturn();
        return readLong(result.getResponse().getContentAsString(), "$.id");
    }

    private static RequestPostProcessor manager() {
        return auth("model-mgt-" + uniqueSuffix(), MANAGE);
    }

    private static String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static String uniqueCapability() {
        return "CAP" + uniqueSuffix().substring(0, 10);
    }

    private static String providerBody(
            String code,
            String displayName,
            String protocol,
            String baseUrl,
            String apiKeyEnv,
            boolean enabled) {
        String apiKeyEnvJson = apiKeyEnv == null ? "null" : "\"" + apiKeyEnv + "\"";
        return "{\"code\":\"" + code + "\",\"displayName\":\"" + displayName + "\","
                + "\"protocol\":\"" + protocol + "\",\"baseUrl\":\"" + baseUrl + "\","
                + "\"apiKeyEnv\":" + apiKeyEnvJson + ",\"enabled\":" + enabled + "}";
    }

    private static String modelBody(
            long providerId,
            String modelCode,
            String displayName,
            String capability,
            String unitCost,
            boolean enabled) {
        return "{\"providerId\":" + providerId + ",\"modelCode\":\"" + modelCode + "\","
                + "\"displayName\":\"" + displayName + "\",\"capability\":\"" + capability + "\","
                + "\"unitCost\":" + unitCost + ",\"enabled\":" + enabled + "}";
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }
}
