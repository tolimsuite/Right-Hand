package com.righthand.apps;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.apps.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.model.service.model.ModelCatalogService;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ModelV2IntegrationTest {
    private static final String[] ALL_PERMISSIONS = {
            "model:read", "model:manage", "model:capability:manage", "model:channel:manage",
            "model:library:read", "model:library:manage", "model:library:use",
            "model:func-config:manage", "model:user-config:manage", "model:request-log:read",
            "model:request-log:manage", "model:monitor:read", "model:monitor:write",
            "model:error-rule:manage", "model:balance:manage", "model:provider:operate",
            "model:orchestration:manage"};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ModelCatalogService modelCatalogService;

    @Test
    void capabilityDefinitionsDriveProtocolPreviewSkuAndRealModelOverview() throws Exception {
        long providerId = createProvider("openai", "https://provider.example.test", true);
        String modelCode = "model-" + uniqueSuffix();
        long modelId = createModel(providerId, modelCode, "TEXT");

        Map<String, Object> capability = new LinkedHashMap<>();
        capability.put("capabilityCode", "chat");
        capability.put("generateMode", "text_to_text");
        capability.put("definitionJson", "{\"billing\":{\"unit\":\"token\"}}");
        capability.put("sortOrder", 1);
        MvcResult capabilityResult = mockMvc.perform(post(API_PATH + "/models/" + modelId + "/capabilities")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(capability)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.capabilityCode").value("chat"))
                .andExpect(jsonPath("$.definitionJson").value("{\"billing\":{\"unit\":\"token\"}}"))
                .andReturn();
        long capabilityId = readLong(capabilityResult, "$.id");
        mockMvc.perform(post(API_PATH + "/models/" + modelId + "/capabilities")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(capability)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MODEL_CAPABILITY_CONFLICT"));
        mockMvc.perform(put(API_PATH + "/models/" + modelId + "/capabilities/" + capabilityId)
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(capability)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capabilityCode").value("chat"));

        Map<String, Object> binding = new LinkedHashMap<>();
        binding.put("capabilityCode", "chat");
        binding.put("bindingCode", "default");
        binding.put("protocol", "openai-chat");
        binding.put("definitionJson", "{\"path\":\"/chat/completions\"}");
        mockMvc.perform(post(API_PATH + "/models/" + modelId + "/protocol-bindings")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(binding)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.protocol").value("openai-chat"));
        mockMvc.perform(get(API_PATH + "/models/" + modelId + "/protocol-bindings").with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        Map<String, Object> alias = new LinkedHashMap<>();
        alias.put("legacyModelCode", "legacy-" + uniqueSuffix());
        alias.put("modelId", modelId);
        alias.put("capabilityCode", "chat");
        alias.put("bindingCode", "default");
        mockMvc.perform(post(API_PATH + "/model-aliases")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(alias)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.legacyModelCode").isNotEmpty());

        Map<String, Object> connection = new LinkedHashMap<>();
        connection.put("baseUrl", "https://model.example.test/v1");
        connection.put("credentialHint", "****1234");
        connection.put("credentialRef", "env:MODEL_KEY");
        mockMvc.perform(post(API_PATH + "/models/" + modelId + "/connections")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(connection)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.revision").value(1));
        mockMvc.perform(post(API_PATH + "/models/" + modelId + "/connections")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(connection)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.revision").value(2));
        mockMvc.perform(get(API_PATH + "/models/" + modelId + "/connections/current").with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(2));

        Map<String, Object> template = new LinkedHashMap<>();
        template.put("templateCode", "tpl-" + uniqueSuffix());
        template.put("name", "Chat parameters");
        template.put("schemaJson", "{\"required\":[\"prompt\"],\"properties\":{\"prompt\":{\"type\":\"string\"},\"temperature\":{\"type\":\"number\",\"minimum\":0,\"maximum\":2}}}");
        template.put("enabled", true);
        MvcResult templateResult = mockMvc.perform(post(API_PATH + "/model-parameter-templates")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(template)))
                .andExpect(status().isCreated())
                .andReturn();
        long templateId = readLong(templateResult, "$.id");
        Map<String, Object> previewMissing = new LinkedHashMap<>();
        previewMissing.put("templateId", templateId);
        previewMissing.put("parametersJson", "{\"temperature\":3}");
        mockMvc.perform(post(API_PATH + "/models/parameter-preview")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(previewMissing)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.issues[0].field").isNotEmpty());
        Map<String, Object> previewValid = new LinkedHashMap<>();
        previewValid.put("templateId", templateId);
        previewValid.put("parametersJson", "{\"prompt\":\"hi\",\"temperature\":1}");
        mockMvc.perform(post(API_PATH + "/models/parameter-preview")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(previewValid)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));

        Map<String, Object> coverage = new LinkedHashMap<>();
        coverage.put("modelId", modelId);
        coverage.put("capabilityCodes", List.of("chat", "missing"));
        mockMvc.perform(post(API_PATH + "/models/sku-coverage")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(coverage)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkedCombinations").value(2))
                .andExpect(jsonPath("$.covered[0]").value("chat"))
                .andExpect(jsonPath("$.missing").isArray());

        mockMvc.perform(get(API_PATH + "/models/real-model-overview").param("keyword", modelCode).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].realModelCode").value(modelCode))
                .andExpect(jsonPath("$.items[0].models[0].providerCode").value(readProviderCode(providerId, true)));
        mockMvc.perform(get(API_PATH + "/models/protocol-options").param("modelType", "TEXT").with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].protocol").isNotEmpty());

        mockMvc.perform(get(API_PATH + "/models/" + modelId).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modelCode").value(modelCode));
    }

    @Test
    void channelRoutingOverridesCatalogProviderAndPoolsBindingsWork() throws Exception {
        long firstProvider = createProvider("openai", "https://first.example.test", true);
        String modelCode = "model-" + uniqueSuffix();
        long modelId = createModel(firstProvider, modelCode, "TEXT");
        assertThat(modelCatalogService.requireTextModel(modelCode).providerId()).isEqualTo(firstProvider);

        long secondProvider = createProvider("anthropic", "https://second.example.test", true);
        Map<String, Object> channel = new LinkedHashMap<>();
        channel.put("name", "channel-" + uniqueSuffix());
        channel.put("providerId", secondProvider);
        channel.put("modelId", modelId);
        channel.put("priority", 10);
        channel.put("weight", 3);
        channel.put("enabled", true);
        channel.put("strategy", "PRIORITY");
        MvcResult channelResult = mockMvc.perform(post(API_PATH + "/model-channels")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(channel)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.enabled").value(true))
                .andReturn();
        long channelId = readLong(channelResult, "$.id");
        assertThat(modelCatalogService.requireTextModel(modelCode).providerId()).isEqualTo(secondProvider);
        mockMvc.perform(get(API_PATH + "/model-routing/resolve").param("modelCode", modelCode).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.providerId").value((int) secondProvider))
                .andExpect(jsonPath("$.channelId").value((int) channelId));
        mockMvc.perform(put(API_PATH + "/model-channels/" + channelId + "/status")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));
        assertThat(modelCatalogService.requireTextModel(modelCode).providerId()).isEqualTo(firstProvider);
        mockMvc.perform(put(API_PATH + "/model-routing/settings")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"defaultStrategy\":\"WEIGHTED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.defaultStrategy").value("WEIGHTED"));
        mockMvc.perform(put(API_PATH + "/model-routing/settings")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"defaultStrategy\":\"BOGUS\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ROUTING_STRATEGY"));

        Map<String, Object> pool = new LinkedHashMap<>();
        pool.put("code", "pool-" + uniqueSuffix());
        pool.put("name", "Text pool");
        pool.put("enabled", true);
        MvcResult poolResult = mockMvc.perform(post(API_PATH + "/model-pools")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pool)))
                .andExpect(status().isCreated()).andReturn();
        long poolId = readLong(poolResult, "$.id");
        Map<String, Object> change = Map.of("modelIds", List.of(modelId), "poolIds", List.of(poolId));
        mockMvc.perform(post(API_PATH + "/model-pool-bindings/bind")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(change)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.changedRelationCount").value(1));
        MvcResult bound = mockMvc.perform(post(API_PATH + "/model-pool-bindings/query")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andReturn();
        List<Map<String, Object>> boundModels = JsonPath.read(bound.getResponse().getContentAsString(), "$.models");
        Map<String, Object> boundModel = boundModels.stream()
                .filter(item -> ((Number) item.get("modelId")).longValue() == modelId)
                .findFirst().orElseThrow();
        List<Number> boundPoolIds = JsonPath.read(objectMapper.writeValueAsString(boundModel), "$.poolIds");
        assertThat(boundPoolIds.stream().map(Number::longValue).toList()).contains(poolId);
        mockMvc.perform(post(API_PATH + "/model-pool-bindings/unbind")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(change)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MODEL_POOL_CANNOT_BE_EMPTY"));
        mockMvc.perform(post(API_PATH + "/model-pool-bindings/removal-preview")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(change)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].modelId").value((int) modelId));
    }

    @Test
    void modelLibraryFunctionConfigAndUserAiConfigPersistAndEnforceBoundaries() throws Exception {
        Map<String, Object> category = Map.of("name", "Props " + uniqueSuffix(), "status", "ACTIVE", "sortOrder", 1);
        MvcResult categoryResult = mockMvc.perform(post(API_PATH + "/model-library/categories")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(category)))
                .andExpect(status().isCreated()).andReturn();
        long categoryId = readLong(categoryResult, "$.id");

        Map<String, Object> item = new LinkedHashMap<>();
        item.put("modelId", "library-model-" + uniqueSuffix());
        item.put("name", "Chair model");
        item.put("categoryId", categoryId);
        item.put("tags", "furniture");
        item.put("status", "DRAFT");
        item.put("storagePath", "library/chair.glb");
        item.put("thumbnailPath", "library/chair.png");
        item.put("fileSize", 2048);
        item.put("contentHash", "a".repeat(64));
        MvcResult itemResult = mockMvc.perform(post(API_PATH + "/model-library/items")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(item)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.revision").value(1))
                .andReturn();
        long itemId = readLong(itemResult, "$.id");

        RequestPostProcessor libraryUser = auth("model-library-user-" + uniqueSuffix(),
                "model:library:read", "model:library:use");
        mockMvc.perform(post(API_PATH + "/user/model-library/list")
                        .with(libraryUser).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        Map<String, Object> publish = new LinkedHashMap<>(item);
        publish.put("tags", "furniture");
        publish.put("thumbnailPath", "library/chair.png");
        publish.put("fileSize", 2048);
        publish.put("status", "PUBLISHED");
        publish.put("revision", 1);
        mockMvc.perform(put(API_PATH + "/model-library/items/" + itemId)
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(publish)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.revision").value(2));
        mockMvc.perform(put(API_PATH + "/model-library/items/" + itemId)
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(publish)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MODEL_LIBRARY_REVISION_CONFLICT"));
        mockMvc.perform(post(API_PATH + "/user/model-library/list")
                        .with(libraryUser).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(post(API_PATH + "/user/model-library/preview")
                        .with(libraryUser).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":" + itemId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Chair model"));

        Map<String, Object> use = new LinkedHashMap<>();
        use.put("id", itemId);
        use.put("workspaceId", 42);
        use.put("operationId", "op-" + uniqueSuffix());
        mockMvc.perform(post(API_PATH + "/user/model-library/use")
                        .with(libraryUser).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(use)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alreadyUsed").value(false));
        mockMvc.perform(post(API_PATH + "/user/model-library/use")
                        .with(libraryUser).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(use)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alreadyUsed").value(true));
        mockMvc.perform(post(API_PATH + "/user/model-library/resources/read")
                        .with(libraryUser).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workspaceId\":42,\"resourceIds\":[" + itemId + "]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].storagePath").value("library/chair.glb"));
        mockMvc.perform(post(API_PATH + "/user/model-library/resources/read")
                        .with(libraryUser).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workspaceId\":99,\"resourceIds\":[" + itemId + "]}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MODEL_LIBRARY_RESOURCE_NOT_USED"));
        mockMvc.perform(post(API_PATH + "/model-library/categories")
                        .with(auth("model-library-reader-" + uniqueSuffix(), "model:library:read"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(category)))
                .andExpect(status().isForbidden());

        long providerId = createProvider("openai", "https://config.example.test", true);
        String modelCode = "model-" + uniqueSuffix();
        long modelId = createModel(providerId, modelCode, "TEXT");
        Map<String, Object> funcConfig = new LinkedHashMap<>();
        funcConfig.put("funcName", "Image generation");
        funcConfig.put("funcCode", "func-" + uniqueSuffix());
        funcConfig.put("modelType", "TEXT");
        funcConfig.put("modelIds", List.of(modelId));
        funcConfig.put("status", "ENABLED");
        MvcResult funcResult = mockMvc.perform(post(API_PATH + "/model-func-configs")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(funcConfig)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.modelIds[0]").value((int) modelId))
                .andReturn();
        String funcCode = (String) JsonPath.read(funcResult.getResponse().getContentAsString(), "$.funcCode");
        mockMvc.perform(get(API_PATH + "/model-catalog/list-by-func").param("funcCode", funcCode)
                        .with(auth("catalog-reader-" + uniqueSuffix(), "model:read")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].modelCode").value(modelCode));

        Map<String, Object> binding = new LinkedHashMap<>();
        binding.put("funcCode", funcCode);
        binding.put("modelId", modelId);
        binding.put("capabilityCode", "chat");
        binding.put("defaultCapability", true);
        mockMvc.perform(post(API_PATH + "/model-business-bindings")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(binding)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.defaultCapability").value(true));
        mockMvc.perform(post(API_PATH + "/model-business-bindings")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(binding)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BUSINESS_BINDING_CONFLICT"));

        Map<String, Object> userConfig = new LinkedHashMap<>();
        userConfig.put("userId", 7);
        userConfig.put("providerId", providerId);
        userConfig.put("customBaseUrl", "https://user.example.test");
        userConfig.put("customApiKey", "sk-user-secret-9999");
        userConfig.put("enabled", true);
        mockMvc.perform(post(API_PATH + "/user-ai-configs")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(userConfig)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customApiKeyHint").value("****9999"))
                .andExpect(jsonPath("$.customApiKey").doesNotExist());
    }

    @Test
    void requestLogsHealthQueueMonitorAndErrorRulesArePersisted() throws Exception {
        long providerId = createProvider("openai", "https://logs.example.test", true);
        String modelCode = "model-" + uniqueSuffix();
        createModel(providerId, modelCode, "TEXT");
        Map<String, Object> log = new LinkedHashMap<>();
        log.put("modelCode", modelCode);
        log.put("providerCode", "provider-test");
        log.put("modelType", "TEXT");
        log.put("operation", "chat");
        log.put("elapsedMs", 120);
        log.put("status", "SUCCESS");
        log.put("httpStatus", 200);
        log.put("requestJson", "{\"prompt\":\"hi\"}");
        log.put("responseJson", "{\"text\":\"hello\"}");
        MvcResult logResult = mockMvc.perform(post(API_PATH + "/model-request-logs")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(log)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andReturn();
        long logId = readLong(logResult, "$.id");
        mockMvc.perform(get(API_PATH + "/model-request-logs/" + logId).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestJson").value("{\"prompt\":\"hi\"}"));
        mockMvc.perform(get(API_PATH + "/model-request-logs").param("model", modelCode).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get(API_PATH + "/model-request-logs/settings").with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true));
        mockMvc.perform(put(API_PATH + "/model-request-logs/settings")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"retentionDays\":14,\"maxBodyChars\":4096,\"captureRequest\":true,\"captureResponse\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.retentionDays").value(14));
        mockMvc.perform(get(API_PATH + "/model-request-logs/settings").with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.retentionDays").value(14));
        mockMvc.perform(get(API_PATH + "/model-monitor/health-stats").param("modelCode", modelCode).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].successCount").value(1));
        mockMvc.perform(get(API_PATH + "/model-monitor/route-health").param("modelCode", modelCode).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.successCount").value(1))
                .andExpect(jsonPath("$.status").value("HEALTHY"));

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("totalRunning", 3);
        snapshot.put("totalQueued", 1);
        snapshot.put("totalCapacity", 10);
        snapshot.put("groups", List.of(Map.of("modelCode", modelCode, "running", 3, "queued", 1, "capacity", 4)));
        mockMvc.perform(post(API_PATH + "/model-monitor/snapshot")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(snapshot)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRunning").value(3));
        mockMvc.perform(get(API_PATH + "/model-monitor/snapshot").with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.groups[0].modelCode").value(modelCode));

        String ruleProvider = "provider-" + uniqueSuffix();
        Map<String, Object> rule = new LinkedHashMap<>();
        rule.put("providerCode", ruleProvider);
        rule.put("ruleName", "Quota keyword");
        rule.put("matchType", "KEYWORD");
        rule.put("matchPattern", "quota exceeded");
        rule.put("errorCode", "PROVIDER_RATE_LIMITED");
        rule.put("enabled", true);
        MvcResult ruleResult = mockMvc.perform(post(API_PATH + "/provider-error-rules")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rule)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.errorCode").value("PROVIDER_RATE_LIMITED"))
                .andReturn();
        long ruleId = readLong(ruleResult, "$.id");
        Map<String, Object> test = new LinkedHashMap<>();
        test.put("providerCode", ruleProvider);
        test.put("httpStatus", 429);
        test.put("rawMessage", "Your quota exceeded, try later");
        mockMvc.perform(post(API_PATH + "/provider-error-rules/test")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(test)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matched").value(true))
                .andExpect(jsonPath("$.ruleId").value((int) ruleId))
                .andExpect(jsonPath("$.errorCode").value("PROVIDER_RATE_LIMITED"));
        mockMvc.perform(post(API_PATH + "/provider-error-rules/" + ruleId + "/toggle")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));
        mockMvc.perform(post(API_PATH + "/provider-error-rules/cache/rebuild").with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rebuilt").value(true));
        mockMvc.perform(get(API_PATH + "/provider-error-rules/error-codes").with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/model-request-logs")
                        .with(auth("no-log-reader-" + uniqueSuffix(), "model:read")))
                .andExpect(status().isForbidden());
    }

    private long createProvider(String protocol, String baseUrl, boolean enabled) throws Exception {
        String code = "provider-" + uniqueSuffix();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("displayName", "Provider " + code);
        body.put("protocol", protocol);
        body.put("baseUrl", baseUrl);
        body.put("apiKeyEnv", "PROVIDER_KEY");
        body.put("enabled", enabled);
        MvcResult result = mockMvc.perform(post(API_PATH + "/model-providers")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn();
        return readLong(result, "$.id");
    }

    private String readProviderCode(long providerId, boolean unused) throws Exception {
        MvcResult result = mockMvc.perform(get(API_PATH + "/model-providers/" + providerId).with(mgt()))
                .andExpect(status().isOk()).andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.code");
    }

    private long createModel(long providerId, String modelCode, String capability) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("providerId", providerId);
        body.put("modelCode", modelCode);
        body.put("displayName", "Model " + modelCode);
        body.put("capability", capability);
        body.put("unitCost", new BigDecimal("1.0000"));
        body.put("enabled", true);
        MvcResult result = mockMvc.perform(post(API_PATH + "/models")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn();
        return readLong(result, "$.id");
    }

    private static RequestPostProcessor mgt() {
        return auth("model-v2-" + uniqueSuffix(), ALL_PERMISSIONS);
    }

    private static String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static long readLong(MvcResult result, String path) throws Exception {
        Number value = JsonPath.read(result.getResponse().getContentAsString(), path);
        return value.longValue();
    }
}
