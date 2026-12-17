package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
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
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ModelOperationsV2IntegrationTest {
    private static final String[] ALL_PERMISSIONS = {
            "model:read", "model:manage", "model:capability:manage", "model:provider:operate",
            "model:balance:manage", "model:error-rule:manage", "model:request-log:read",
            "model:request-log:manage", "model:monitor:read", "model:monitor:write",
            "model:func-config:manage", "model:user-config:manage", "model:orchestration:manage",
            "model:channel:manage", "model:library:read", "model:library:manage", "model:library:use"};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void providerOperationsOfficialRelayAndNewApiPersistTheirState() throws Exception {
        long providerId = createProvider();
        String modelCode = "model-" + uniqueSuffix();
        long modelId = createModel(providerId, modelCode, "TEXT");

        MvcResult summary = mockMvc.perform(get(API_PATH + "/model-providers/management-summary").with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProviders").isNumber())
                .andReturn();
        List<Integer> providerIds = JsonPath.read(summary.getResponse().getContentAsString(), "$.providers[*].providerId");
        assertThat(providerIds).contains((int) providerId);

        mockMvc.perform(put(API_PATH + "/model-providers/" + providerId + "/status")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false));
        mockMvc.perform(put(API_PATH + "/model-providers/" + providerId + "/status")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(true));

        mockMvc.perform(get(API_PATH + "/model-providers/" + providerId + "/operations/capabilities").with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balanceSupported").value(true))
                .andExpect(jsonPath("$.localSnapshotOnly").value(true));
        mockMvc.perform(get(API_PATH + "/model-providers/" + providerId + "/operations/balance").with(mgt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.available").value(false));
        String taskId = "task-" + uniqueSuffix();
        Map<String, Object> snapshotTask = new LinkedHashMap<>();
        snapshotTask.put("taskId", taskId);
        snapshotTask.put("modelCode", modelCode);
        snapshotTask.put("status", "SUCCEEDED");
        snapshotTask.put("payloadJson", "{\"ok\":true}");
        mockMvc.perform(post(API_PATH + "/model-providers/" + providerId + "/operations/tasks/snapshot")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(snapshotTask)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.taskId").value(taskId));
        mockMvc.perform(post(API_PATH + "/model-providers/" + providerId + "/operations/tasks")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("taskId", taskId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].taskId").value(taskId));

        mockMvc.perform(put(API_PATH + "/model-providers/" + providerId + "/official-relay/credential")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"apiKey\":\"sk-relay-secret-1234\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.credentialHint").value("****1234"))
                .andExpect(jsonPath("$.credentialFingerprint").isNotEmpty());
        mockMvc.perform(post(API_PATH + "/model-providers/" + providerId + "/official-relay/sync").with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.credentialConfigured").value(true))
                .andExpect(jsonPath("$.models[0].modelId").value((int) modelId));
        Map<String, Object> selection = new LinkedHashMap<>();
        selection.put("modelId", modelId);
        selection.put("expectedVersion", 0);
        selection.put("selected", true);
        selection.put("activate", true);
        mockMvc.perform(put(API_PATH + "/model-providers/" + providerId + "/official-relay/selection")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(selection)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.selected").value(true))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.enabled").value(true));
        mockMvc.perform(put(API_PATH + "/model-providers/" + providerId + "/official-relay/selection")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(selection)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RELAY_SELECTION_VERSION_CONFLICT"));
        mockMvc.perform(put(API_PATH + "/model-providers/" + providerId + "/official-relay/display")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"changes\":[{\"modelId\":" + modelId
                                + ",\"expectedVersion\":1,\"displayed\":false}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].displayed").value(false));
        mockMvc.perform(get(API_PATH + "/model-providers/" + providerId + "/official-relay/usage").with(mgt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalRequests").isNumber());

        MvcResult providerResult = mockMvc.perform(get(API_PATH + "/model-providers/" + providerId).with(mgt()))
                .andExpect(status().isOk()).andReturn();
        String currentBaseUrl = JsonPath.read(providerResult.getResponse().getContentAsString(), "$.baseUrl");
        Map<String, Object> connection = new LinkedHashMap<>();
        connection.put("expectedBaseUrl", currentBaseUrl);
        connection.put("baseUrl", "https://relay-updated.example.test/v1");
        mockMvc.perform(put(API_PATH + "/model-providers/" + providerId + "/official-relay/connection")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(connection)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baseUrl").value("https://relay-updated.example.test/v1"));
        mockMvc.perform(put(API_PATH + "/model-providers/" + providerId + "/official-relay/connection")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(connection)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RELAY_CONNECTION_VERSION_CONFLICT"));

        Map<String, Object> tokenSnapshot = new LinkedHashMap<>();
        tokenSnapshot.put("upstreamTokenId", 5);
        tokenSnapshot.put("name", "local token");
        tokenSnapshot.put("groupName", "default");
        tokenSnapshot.put("status", "ENABLED");
        tokenSnapshot.put("remainQuota", 1000);
        mockMvc.perform(post(API_PATH + "/model-providers/" + providerId + "/newapi/tokens/snapshot")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(tokenSnapshot)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.upstreamTokenId").value(5));
        mockMvc.perform(post(API_PATH + "/model-providers/" + providerId + "/newapi/bind-token")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tokenId\":5,\"group\":\"default\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(true))
                .andExpect(jsonPath("$.tokenId").value(5));
        String importedModelCode = "newapi-model-" + uniqueSuffix();
        Map<String, Object> catalogSnapshot = new LinkedHashMap<>();
        catalogSnapshot.put("groupName", "default");
        catalogSnapshot.put("externalModel", importedModelCode);
        catalogSnapshot.put("displayName", "NewAPI Model");
        catalogSnapshot.put("capability", "TEXT");
        mockMvc.perform(post(API_PATH + "/model-providers/" + providerId + "/newapi/catalog/snapshot")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(catalogSnapshot)))
                .andExpect(status().isOk());
        mockMvc.perform(get(API_PATH + "/model-providers/" + providerId + "/newapi/catalog")
                        .param("group", "default").with(mgt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(post(API_PATH + "/model-providers/" + providerId + "/newapi/import")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"group\":\"default\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdCount").value(1));
        mockMvc.perform(post(API_PATH + "/model-providers/" + providerId + "/newapi/create-token")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"group\":\"default\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.upstreamTokenId").value(6));
        mockMvc.perform(get(API_PATH + "/model-providers/" + providerId + "/newapi/tokens").with(mgt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(2));

        mockMvc.perform(get(API_PATH + "/model-providers/" + providerId + "/operations/capabilities")
                        .with(auth("model-ops-nobody-" + uniqueSuffix(), "model:read")))
                .andExpect(status().isForbidden());
    }

    @Test
    void tokenDanceAuthorizationCredentialCatalogAndPaymentsPersist() throws Exception {
        RequestPostProcessor owner = mgt();
        long providerId = createProvider();
        String externalModel = "td-model-" + uniqueSuffix();
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("externalModelId", externalModel);
        entry.put("displayName", "TokenDance Model");
        entry.put("capability", "TEXT");
        entry.put("pricingJson", "{\"unitCost\":5}");
        mockMvc.perform(post(API_PATH + "/tokendance/catalog/snapshot")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("entries", List.of(entry)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].externalModelId").value(externalModel));
        mockMvc.perform(post(API_PATH + "/tokendance/catalog/refresh").with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"));
        MvcResult statusResult = mockMvc.perform(get(API_PATH + "/tokendance/catalog/status").with(mgt()))
                .andExpect(status().isOk()).andReturn();
        String catalogVersion = JsonPath.read(statusResult.getResponse().getContentAsString(), "$.catalogVersion");
        assertThat(catalogVersion).startsWith("local-");
        mockMvc.perform(get(API_PATH + "/tokendance/catalog").param("keyword", externalModel).with(mgt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get(API_PATH + "/tokendance/catalog/" + externalModel + "/preview")
                        .param("providerId", String.valueOf(providerId)).with(mgt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.canImport").value(true));
        Map<String, Object> importRequest = new LinkedHashMap<>();
        importRequest.put("providerId", providerId);
        importRequest.put("catalogVersion", catalogVersion);
        importRequest.put("selections", List.of(Map.of("externalModelId", externalModel)));
        mockMvc.perform(post(API_PATH + "/tokendance/catalog/import")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(importRequest)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.createdCount").value(1));
        mockMvc.perform(post(API_PATH + "/tokendance/catalog/import")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(importRequest)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.skippedCount").value(1));

        MvcResult authorization = mockMvc.perform(post(API_PATH + "/tokendance/providers/" + providerId + "/oauth/authorizations")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        String authorizationRef = JsonPath.read(authorization.getResponse().getContentAsString(), "$.authorizationRef");
        mockMvc.perform(get(API_PATH + "/tokendance/providers/" + providerId + "/oauth/authorizations/" + authorizationRef)
                        .with(mgt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"));
        Map<String, Object> complete = new LinkedHashMap<>();
        complete.put("authorizationRef", authorizationRef);
        complete.put("authorizationCode", "td-code-1234");
        mockMvc.perform(post(API_PATH + "/tokendance/providers/" + providerId + "/oauth/authorizations/complete")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(complete)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(true))
                .andExpect(jsonPath("$.credentialVersion").value(1));
        mockMvc.perform(post(API_PATH + "/tokendance/providers/" + providerId + "/oauth/authorizations/complete")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(complete)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TOKENDANCE_AUTHORIZATION_NOT_PENDING"));
        mockMvc.perform(get(API_PATH + "/tokendance/providers/" + providerId + "/credential").with(mgt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.configured").value(true));
        mockMvc.perform(post(API_PATH + "/tokendance/providers/" + providerId + "/credential/revoke").with(mgt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REVOKED"));
        Map<String, Object> payment = new LinkedHashMap<>();
        payment.put("amount", 100);
        payment.put("requestHash", "req-" + uniqueSuffix());
        MvcResult paymentResult = mockMvc.perform(post(API_PATH + "/tokendance/providers/" + providerId + "/payments")
                        .with(owner).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payment)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AWAITING_CONFIRMATION"))
                .andReturn();
        long paymentId = readLong(paymentResult, "$.id");
        mockMvc.perform(post(API_PATH + "/tokendance/providers/" + providerId + "/payments/" + paymentId + "/status")
                        .with(mgt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.amount").value(100));
        mockMvc.perform(post(API_PATH + "/tokendance/providers/" + providerId + "/payments")
                        .with(owner).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payment)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value((int) paymentId));
        mockMvc.perform(get(API_PATH + "/tokendance/providers/" + providerId + "/balance").with(mgt()))
                .andExpect(status().isOk());
    }

    @Test
    void balanceMonitoringDetectsThresholdsAndRecordsDeliveries() throws Exception {
        long providerId = createProvider();
        mockMvc.perform(put(API_PATH + "/provider-balance/settings")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"monitoringEnabled\":true,\"defaultQueryIntervalMinutes\":10,\"defaultForecastDays\":3,\"defaultRepeatIntervalMinutes\":360,\"notificationsEnabled\":true,\"defaultCurrency\":\"CNY\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(put(API_PATH + "/provider-balance/providers/" + providerId)
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"simulatedEnabled\":true,\"simulatedBalance\":10,\"currency\":\"CNY\",\"warningThreshold\":100,\"criticalThreshold\":20,\"confirmCount\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(true));
        Map<String, Object> recipient = new LinkedHashMap<>();
        recipient.put("recipientName", "Ops");
        recipient.put("channel", "EMAIL");
        recipient.put("targetValue", "ops@example.test");
        recipient.put("providerIds", List.of(providerId));
        MvcResult recipientResult = mockMvc.perform(post(API_PATH + "/provider-balance/recipients")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(recipient)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayValue").value("o***@example.test"))
                .andReturn();
        long recipientId = readLong(recipientResult, "$.id");
        mockMvc.perform(post(API_PATH + "/provider-balance/recipients")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(recipient)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BALANCE_RECIPIENT_CONFLICT"));
        mockMvc.perform(post(API_PATH + "/provider-balance/providers/" + providerId + "/check").with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CRITICAL"));
        MvcResult incidents = mockMvc.perform(get(API_PATH + "/provider-balance/incidents")
                        .param("providerId", String.valueOf(providerId)).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].status").value("OPEN"))
                .andReturn();
        long incidentId = readLong(incidents, "$.items[0].id");
        mockMvc.perform(get(API_PATH + "/provider-balance/deliveries")
                        .param("incidentId", String.valueOf(incidentId)).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].deliveryType").value("ALERT"));
        mockMvc.perform(post(API_PATH + "/provider-balance/incidents/" + incidentId + "/acknowledge")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON).content("{\"silenceMinutes\":30}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACKED"));
        mockMvc.perform(post(API_PATH + "/provider-balance/recipients/" + recipientId + "/test").with(mgt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.deliveryType").value("TEST"));
        Map<String, Object> rule = new LinkedHashMap<>();
        rule.put("ruleName", "Balance keyword " + uniqueSuffix());
        rule.put("matchType", "KEYWORD");
        rule.put("matchPattern", "insufficient balance");
        MvcResult ruleResult = mockMvc.perform(post(API_PATH + "/provider-balance/balance-rules")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rule)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errorCode").value("PROVIDER_BALANCE_INSUFFICIENT"))
                .andReturn();
        long ruleId = readLong(ruleResult, "$.id");
        mockMvc.perform(get(API_PATH + "/provider-balance/balance-rules").with(mgt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").isNumber());
        mockMvc.perform(post(API_PATH + "/provider-balance/balance-rules/" + ruleId + "/toggle")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false));
        mockMvc.perform(get(API_PATH + "/provider-balance/settings").with(mgt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.defaultCurrency").value("CNY"));
    }

    @Test
    void migrationRollbackAndRetirementRestoreAndProtectReferences() throws Exception {
        long providerId = createProvider();
        String sourceCode = "migrate-src-" + uniqueSuffix();
        long sourceId = createModel(providerId, sourceCode, "TEXT");
        String targetCode = "migrate-dst-" + uniqueSuffix();
        long targetId = createModel(providerId, targetCode, "TEXT");
        Map<String, Object> capability = new LinkedHashMap<>();
        capability.put("capabilityCode", "chat");
        capability.put("generateMode", "text_to_text");
        capability.put("definitionJson", "{\"required\":[\"prompt\"]}");
        mockMvc.perform(post(API_PATH + "/models/" + sourceId + "/capabilities")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(capability)))
                .andExpect(status().isCreated());
        mockMvc.perform(get(API_PATH + "/model-migrations/preview").with(mgt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalModels").isNumber());
        String requestKey = "migration-" + uniqueSuffix();
        Map<String, Object> migration = new LinkedHashMap<>();
        migration.put("requestKey", requestKey);
        migration.put("sourceModelId", sourceId);
        migration.put("targetModelId", targetId);
        MvcResult migrationResult = mockMvc.perform(post(API_PATH + "/model-migrations")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(migration)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("APPLIED"))
                .andReturn();
        long migrationId = readLong(migrationResult, "$.id");
        mockMvc.perform(get(API_PATH + "/models/" + targetId + "/capabilities").with(mgt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].capabilityCode").value("chat"));
        mockMvc.perform(get(API_PATH + "/model-orchestration/models/" + sourceId + "/impact").with(mgt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.retired").value(true));
        mockMvc.perform(post(API_PATH + "/model-migrations/" + migrationId + "/rollback").with(mgt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ROLLED_BACK"));
        mockMvc.perform(get(API_PATH + "/models/" + targetId + "/capabilities").with(mgt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get(API_PATH + "/model-orchestration/models/" + sourceId + "/impact").with(mgt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.retired").value(false));
        mockMvc.perform(post(API_PATH + "/model-migrations/" + migrationId + "/rollback").with(mgt()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MIGRATION_NOT_ROLLBACKABLE"));

        String retireCode = "retire-" + uniqueSuffix();
        long retireId = createModel(providerId, retireCode, "TEXT");
        mockMvc.perform(get(API_PATH + "/model-orchestration/models/" + retireId + "/impact").with(mgt()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.referenced").value(false));
        mockMvc.perform(post(API_PATH + "/model-orchestration/models/" + retireId + "/retire")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"cleanup\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.retired").value(true));
        mockMvc.perform(post(API_PATH + "/model-orchestration/models/" + retireId + "/retire")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"again\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MODEL_ALREADY_RETIRED"));
        mockMvc.perform(post(API_PATH + "/model-migrations")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestKey\":\"bad\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(get(API_PATH + "/model-migrations/" + Long.MAX_VALUE).with(mgt()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MODEL_MIGRATION_NOT_FOUND"));
    }

    private long createProvider() throws Exception {
        String code = "provider-" + uniqueSuffix();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("displayName", "Provider " + code);
        body.put("protocol", "openai");
        body.put("baseUrl", "https://provider.example.test");
        body.put("apiKeyEnv", "PROVIDER_KEY");
        body.put("enabled", true);
        MvcResult result = mockMvc.perform(post(API_PATH + "/model-providers")
                        .with(mgt()).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn();
        return readLong(result, "$.id");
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
        return auth("model-ops-" + uniqueSuffix(), ALL_PERMISSIONS);
    }

    private static String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static long readLong(MvcResult result, String path) throws Exception {
        Number value = JsonPath.read(result.getResponse().getContentAsString(), path);
        return value.longValue();
    }
}
