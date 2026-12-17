package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static com.righthand.server.TestAuth.mgtAuth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.provider.core.text.TextProviderClient;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(RuntimeExecutionIntegrationTest.TestTextProviderConfiguration.class)
class RuntimeExecutionIntegrationTest {
    private static final String TEST_PROTOCOL = "test-runtime-execution-text";
    private static final String MGT = "mgt-subject";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private ModelProviderRepository providerRepository;
    @Autowired
    private AiModelRepository modelRepository;

    @Test
    void genericRuntimeCatalogInvokeWaitsRespondsCancelsAndDelegatedEndpoints() throws Exception {
        String modelCode = createModel();
        Fixture fixture = createPublishedAgent(modelCode, true, "PUBLIC");
        RequestPostProcessor mgt = mgt();

        mockMvc.perform(get(API_PATH + "/runtime/catalog/groups").with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.code == 'agents')]").exists());
        mockMvc.perform(get(API_PATH + "/runtime/catalog/groups/agents/members")
                        .param("size", "100")
                        .with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.memberCode == '" + fixture.code() + "')]").exists());
        mockMvc.perform(get(API_PATH + "/runtime/catalog/groups/agents/models")
                        .param("size", "100")
                        .with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.modelCode == '" + modelCode + "')]").exists());
        mockMvc.perform(get(API_PATH + "/runtime/catalog/groups/unknown/members").with(mgt))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RUNTIME_CATALOG_GROUP_NOT_FOUND"));

        String clientRequestId = "runtime-" + uniqueSuffix();
        MvcResult waiting = mockMvc.perform(post(API_PATH + "/runtime/invoke")
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(runtimeInvoke(
                                "AGENT", fixture.code(), clientRequestId, modelCode, "hello runtime", null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberType").value("AGENT"))
                .andExpect(jsonPath("$.status").value("WAITING_INPUT"))
                .andExpect(jsonPath("$.missingInputs[0]").value("topic"))
                .andReturn();
        long runId = readLong(waiting, "$.id");
        MvcResult replay = mockMvc.perform(post(API_PATH + "/runtime/invoke")
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(runtimeInvoke(
                                "AGENT", fixture.code(), clientRequestId, modelCode, "hello runtime", null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) runId))
                .andReturn();
        mockMvc.perform(post(API_PATH + "/runtime/invoke")
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(runtimeInvoke(
                                "AGENT", fixture.code(), clientRequestId, modelCode, "different", null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RUNTIME_RUN_IDEMPOTENCY_CONFLICT"));
        assertThat(replay.getResponse().getStatus()).isEqualTo(200);

        mockMvc.perform(get(API_PATH + "/runtime/runs/{runId}/events", runId).with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].eventType").value("run.started"))
                .andExpect(jsonPath("$.items[*].eventType")
                        .value(org.hamcrest.Matchers.hasItem("input.required")));
        mockMvc.perform(get(API_PATH + "/runtime/delegated/runs/{runId}", runId).with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) runId))
                .andExpect(jsonPath("$.status").value("WAITING_INPUT"));
        mockMvc.perform(post(API_PATH + "/runtime/delegated/runs/{runId}/input", runId)
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("answer", "space"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.outputText").value(org.hamcrest.Matchers.containsString("Echo")))
                .andExpect(jsonPath("$.input.topic").value("space"));

        MvcResult direct = mockMvc.perform(post(API_PATH + "/runtime/invoke")
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(runtimeInvoke(
                                "AGENT", fixture.code(), "direct-" + uniqueSuffix(), modelCode,
                                "with input", Map.of("topic", "dogs")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andReturn();
        long directRunId = readLong(direct, "$.id");

        MvcResult cancelTarget = mockMvc.perform(post(API_PATH + "/runtime/invoke")
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(runtimeInvoke(
                                "AGENT", fixture.code(), "cancel-" + uniqueSuffix(), modelCode,
                                "cancel", null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITING_INPUT"))
                .andReturn();
        long cancelRunId = readLong(cancelTarget, "$.id");
        mockMvc.perform(post(API_PATH + "/runtime/runs/{runId}/cancel", cancelRunId).with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mockMvc.perform(get(API_PATH + "/runtime/delegated/runs/{runId}/events", cancelRunId).with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].eventType")
                        .value(org.hamcrest.Matchers.hasItem("run.cancelled")));

        mockMvc.perform(get(API_PATH + "/runtime/runs")
                        .param("memberCode", fixture.code())
                        .with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(3)));
        mockMvc.perform(get(API_PATH + "/runtime/runs/{runId}", directRunId).with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) directRunId));
        mockMvc.perform(get(API_PATH + "/runtime/runs/{runId}/events", directRunId)
                        .param("afterSeq", "-1")
                        .with(mgt))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_AFTER_SEQ"));
        mockMvc.perform(post(API_PATH + "/runtime/delegated/runs/{runId}/cancel", directRunId).with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));

        MvcResult stream = mockMvc.perform(
                        get(API_PATH + "/runtime/runs/{runId}/events/stream", directRunId)
                                .param("afterSeq", "0")
                                .with(mgt)
                                .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andReturn();
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            String content = new String(stream.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
            assertThat(content).contains("event:run.succeeded");
            assertThat(content).contains("id:1");
        });
        completeAsync(stream);
        mockMvc.perform(get(API_PATH + "/runtime/delegated/runs/{runId}/events/stream", directRunId)
                        .header("Last-Event-ID", "oops")
                        .with(mgt))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LAST_EVENT_ID"));
    }

    @Test
    void testGrantInvokeConsumeAndRuntimePermissionsAreEnforced() throws Exception {
        String modelCode = createModel();
        Fixture fixture = createPublishedAgent(modelCode, true, "PRIVATE");
        RequestPostProcessor mgt = mgt();
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(mgt))
                .andExpect(status().isOk())
                .andReturn();
        long mgtUserId = readLong(me, "$.id");

        MvcResult grant = mockMvc.perform(post(API_PATH + "/runtime/test-grants")
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "mgtUserId", mgtUserId,
                                "memberType", "AGENT",
                                "memberId", fixture.id(),
                                "draftDigest", "a".repeat(64)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ISSUED"))
                .andExpect(jsonPath("$.expiresAt").isNotEmpty())
                .andReturn();
        long grantId = readLong(grant, "$.id");
        mockMvc.perform(post(API_PATH + "/runtime/invoke")
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(runtimeInvokeWithGrant(
                                fixture.code(), "grant-" + uniqueSuffix(), modelCode, grantId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));
        mockMvc.perform(post(API_PATH + "/runtime/invoke")
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(runtimeInvokeWithGrant(
                                fixture.code(), "grant-" + uniqueSuffix(), modelCode, grantId))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TEST_GRANT_CONSUMED"));

        RequestPostProcessor outsider = auth(
                "runtime-execution-outsider-" + uniqueSuffix(), "runtime:read", "runtime:execute");
        MvcResult mgtRun = mockMvc.perform(post(API_PATH + "/runtime/invoke")
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(runtimeInvoke(
                                "AGENT", fixture.code(), "mgt-" + uniqueSuffix(), modelCode,
                                "hello", Map.of("topic", "x")))))
                .andExpect(status().isOk())
                .andReturn();
        long mgtRunId = readLong(mgtRun, "$.id");
        mockMvc.perform(get(API_PATH + "/runtime/runs/{runId}", mgtRunId).with(outsider))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RUNTIME_RUN_ACCESS_DENIED"));
        mockMvc.perform(get(API_PATH + "/runtime/delegated/runs/{runId}", mgtRunId).with(outsider))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(API_PATH + "/runtime/runs/{runId}/cancel", mgtRunId).with(outsider))
                .andExpect(status().isForbidden());

        mockMvc.perform(post(API_PATH + "/runtime/invoke")
                        .with(outsider)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(runtimeInvoke(
                                "AGENT", fixture.code(), "hidden-" + uniqueSuffix(), modelCode,
                                "hidden", Map.of("topic", "x")))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RUNTIME_AGENT_NOT_FOUND"));
        RequestPostProcessor reader = auth("runtime-reader-only-" + uniqueSuffix(), "runtime:read");
        mockMvc.perform(post(API_PATH + "/runtime/invoke")
                        .with(reader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(runtimeInvoke(
                                "AGENT", fixture.code(), "reader-" + uniqueSuffix(), modelCode,
                                "reader", Map.of("topic", "x")))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(API_PATH + "/runtime/test-grants")
                        .with(reader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "mgtUserId", mgtUserId,
                                "memberType", "AGENT",
                                "memberId", fixture.id(),
                                "draftDigest", "b".repeat(64)))))
                .andExpect(status().isForbidden());
    }

    @Test
    void runtimeInvokeDelegatesPublishedSkillRuns() throws Exception {
        String modelCode = createModel();
        PublishedSkill skill = createPublishedSkill(modelCode);
        RequestPostProcessor mgt = mgt();
        MvcResult invoked = mockMvc.perform(post(API_PATH + "/runtime/invoke")
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(runtimeInvoke(
                                "SKILL", skill.code(), "delegate-" + uniqueSuffix(), modelCode,
                                "hello delegated skill", null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberType").value("SKILL"))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.delegatedRunId").isNumber())
                .andReturn();
        long delegatedRunId = readLong(invoked, "$.delegatedRunId");
        mockMvc.perform(get(API_PATH + "/skill-runtime/runs/{runId}", delegatedRunId).with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.id").value((int) delegatedRunId))
                .andExpect(jsonPath("$.run.status").value("SUCCEEDED"));
        mockMvc.perform(get(API_PATH + "/runtime/runs/{runId}/events", readLong(invoked, "$.id")).with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].eventType")
                        .value(org.hamcrest.Matchers.hasItem("run.succeeded")));
    }

    private Map<String, Object> runtimeInvoke(
            String memberType, String memberCode, String clientRequestId, String modelCode,
            String prompt, Map<String, String> input) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("memberType", memberType);
        body.put("memberCode", memberCode);
        body.put("clientRequestId", clientRequestId);
        body.put("modelCode", modelCode);
        body.put("prompt", prompt);
        if (input != null) {
            body.put("input", input);
        }
        return body;
    }

    private Map<String, Object> runtimeInvokeWithGrant(
            String memberCode, String clientRequestId, String modelCode, long grantId) {
        Map<String, Object> body = runtimeInvoke(
                "AGENT", memberCode, clientRequestId, modelCode, "grant run",
                Map.of("topic", "grant"));
        body.put("grantId", grantId);
        return body;
    }

    private Fixture createPublishedAgent(
            String modelCode, boolean requireTopic, String visibility) throws Exception {
        RequestPostProcessor mgt = mgt();
        String code = "exec_agent_" + uniqueSuffix();
        MvcResult created = mockMvc.perform(post(API_PATH + "/runtime-agents")
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "agentCode", code,
                                "name", "Execution agent",
                                "visibility", visibility))))
                .andExpect(status().isCreated())
                .andReturn();
        long agentId = readLong(created, "$.id");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("systemPrompt", "You are an execution test agent.");
        payload.put("executorType", "ASSISTANT_LOOP");
        payload.put("protocolVersion", "assistant-loop/v1");
        payload.put("modelCapabilityCode", "text.chat");
        payload.put("defaultModelCode", modelCode);
        payload.put("selectableModelCodes", List.of(modelCode));
        payload.put("temperatureBasisPoints", 70);
        payload.put("maxTurns", 12);
        payload.put("maxToolCalls", 12);
        payload.put("checkpointPolicy", "TOOL_BOUNDARY");
        payload.put("inputSchemaJson", requireTopic
                ? "{\"type\":\"object\",\"required\":[\"topic\"]}"
                : "{\"type\":\"object\"}");
        payload.put("outputSchemaJson", "{\"type\":\"object\"}");
        payload.put("responsePolicyMode", "NATIVE_TOOL_STREAM");
        payload.put("maxRepairAttempts", 0);
        payload.put("skillBindings", List.of());
        payload.put("toolBindings", List.of());
        payload.put("resources", List.of());
        MvcResult saved = mockMvc.perform(put(API_PATH + "/runtime-agents/{agentId}/draft", agentId)
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(payload)))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult published = mockMvc.perform(
                        post(API_PATH + "/runtime-agents/{agentId}/draft/publish", agentId)
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "version", "1.0.0",
                                "expectedDigest", readString(saved, "$.digest")))))
                .andExpect(status().isOk())
                .andReturn();
        long versionId = readLong(published, "$.id");
        mockMvc.perform(post(API_PATH + "/runtime-agents/{agentId}/versions/{versionId}/activate",
                        agentId, versionId).with(mgt))
                .andExpect(status().isOk());
        return new Fixture(agentId, versionId, code);
    }

    private PublishedSkill createPublishedSkill(String modelCode) throws Exception {
        RequestPostProcessor mgt = mgt();
        String code = "exec_skill_" + uniqueSuffix();
        MvcResult created = mockMvc.perform(post(API_PATH + "/skill-mgt/skills")
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", code,
                                "name", "Delegated skill",
                                "visibility", "PRIVATE",
                                "invocationScope", "ENTRYPOINT"))))
                .andExpect(status().isCreated())
                .andReturn();
        long skillId = readLong(created, "$.id");
        Map<String, Object> draft = new LinkedHashMap<>();
        draft.put("systemPrompt", "Delegated skill prompt");
        draft.put("inputSchemaJson", "{\"type\":\"object\"}");
        draft.put("outputSchemaJson", "{\"type\":\"object\"}");
        draft.put("defaultModelCode", modelCode);
        draft.put("selectableModelCodes", List.of(modelCode));
        draft.put("maxOutputTokens", 4096);
        draft.put("contextWindowTokens", 8192);
        draft.put("safetyMarginTokens", 1024);
        draft.put("resources", List.of());
        draft.put("dependencies", List.of());
        MvcResult saved = mockMvc.perform(put(API_PATH + "/skills/{skillId}/draft", skillId)
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(draft)))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult published = mockMvc.perform(post(API_PATH + "/skills/{skillId}/draft/publish", skillId)
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "version", "1.0.0",
                                "expectedDigest", readString(saved, "$.digest")))))
                .andExpect(status().isOk())
                .andReturn();
        long versionId = readLong(published, "$.id");
        mockMvc.perform(post(API_PATH + "/skills/{skillId}/versions/{versionId}/activate", skillId, versionId)
                        .with(mgt))
                .andExpect(status().isOk());
        return new PublishedSkill(skillId, versionId, code);
    }

    private String createModel() {
        String suffix = uniqueSuffix();
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix, "Execution provider", TEST_PROTOCOL,
                "http://provider.invalid", null, true, Instant.now()));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(), "execution-model-" + suffix, "Execution model", "TEXT",
                new BigDecimal("0.0000"), true, Instant.now()));
        return model.getModelCode();
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private static void completeAsync(MvcResult result) {
        if (result != null && result.getRequest().isAsyncStarted()) {
            result.getRequest().getAsyncContext().complete();
        }
    }

    private static RequestPostProcessor mgt() {
        return mgtAuth(
                MGT,
                "skill:read", "skill:manage", "skill:execute",
                "skill:run:read", "skill:moderate",
                "runtime:read", "runtime:manage", "runtime:execute");
    }

    private static String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static long readLong(MvcResult result, String path) throws Exception {
        Number value = JsonPath.read(result.getResponse().getContentAsString(), path);
        return value.longValue();
    }

    private static String readString(MvcResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }

    private record Fixture(long id, long versionId, String code) {
    }

    private record PublishedSkill(long skillId, long versionId, String code) {
    }

    @TestConfiguration
    static class TestTextProviderConfiguration {
        @Bean
        TextProviderClient executionTextProviderClient() {
            return new TextProviderClient() {
                @Override
                public String protocol() {
                    return TEST_PROTOCOL;
                }

                @Override
                public TextProviderResult complete(TextProviderRequest request) {
                    return new TextProviderResult(
                            "Echo " + request.messages().getLast().content());
                }
            };
        }
    }
}
