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
@Import(SkillRuntimeIntegrationTest.TestTextProviderConfiguration.class)
class SkillRuntimeIntegrationTest {
    private static final String TEST_PROTOCOL = "test-skill-runtime-text";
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
    void skillRuntimeInvokeWaitsRespondsCancelsAndEmitsEvents() throws Exception {
        Fixture fixture = publishSkill("PRIVATE", true);
        RequestPostProcessor mgt = mgt();

        mockMvc.perform(get(API_PATH + "/skill-runtime/catalog").with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.skillCode == '" + fixture.code() + "')]").exists());

        MvcResult waiting = mockMvc.perform(post(API_PATH + "/skill-runtime/invoke")
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(invokeBody(fixture, "hello runtime", "invoke-" + uniqueSuffix(), null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.status").value("WAITING_INPUT"))
                .andExpect(jsonPath("$.run.missingInputs[0]").value("topic"))
                .andExpect(jsonPath("$.pendingInput.status").value("PENDING"))
                .andExpect(jsonPath("$.pendingInput.questions[0].name").value("topic"))
                .andReturn();
        long waitingRunId = readLong(waiting, "$.run.id");
        long pendingInputId = readLong(waiting, "$.pendingInput.id");
        String contextVersion = readString(waiting, "$.pendingInput.contextVersion");
        String schemaDigest = readString(waiting, "$.pendingInput.schemaDigest");

        MvcResult events = mockMvc.perform(
                        get(API_PATH + "/skill-runtime/runs/{runId}/events", waitingRunId)
                                .param("afterSeq", "0")
                                .with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].seq").value(1))
                .andExpect(jsonPath("$.items[0].eventType").value("run.started"))
                .andReturn();
        List<String> eventTypes = JsonPath.read(
                events.getResponse().getContentAsString(), "$.items[*].eventType");
        assertThat(eventTypes).contains("run.started", "input.required");
        long lastSeq = readLong(events, "$.nextAfterSeq");

        mockMvc.perform(post(API_PATH + "/skill-runtime/runs/{runId}/input", waitingRunId)
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "requestId", pendingInputId,
                                "contextVersion", contextVersion,
                                "schemaDigest", schemaDigest,
                                "values", List.of(Map.of("name", "topic", "value", "cats"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.run.output").value(org.hamcrest.Matchers.containsString("Echo")))
                .andExpect(jsonPath("$.pendingInput").doesNotExist());
        mockMvc.perform(get(API_PATH + "/skill-runtime/runs/{runId}/events", waitingRunId)
                        .param("afterSeq", Long.toString(lastSeq))
                        .with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].eventType").value("run.succeeded"));

        mockMvc.perform(post(API_PATH + "/skill-runtime/invoke")
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(invokeBody(
                                fixture, "hello with input", "invoke-" + uniqueSuffix(),
                                List.of(Map.of("name", "topic", "value", "dogs"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.status").value("SUCCEEDED"));

        MvcResult cancelTarget = mockMvc.perform(post(API_PATH + "/skill-runtime/invoke")
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(invokeBody(fixture, "cancel me", "invoke-" + uniqueSuffix(), null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.status").value("WAITING_INPUT"))
                .andReturn();
        long cancelRunId = readLong(cancelTarget, "$.run.id");
        mockMvc.perform(post(API_PATH + "/skill-runtime/runs/{runId}/cancel", cancelRunId).with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.status").value("CANCELLED"));
        mockMvc.perform(get(API_PATH + "/skill-runtime/runs/{runId}/events", cancelRunId).with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].eventType")
                        .value(org.hamcrest.Matchers.hasItem("run.cancelled")));

        mockMvc.perform(get(API_PATH + "/skill-runtime/runs")
                        .param("skillId", Long.toString(fixture.skillId()))
                        .with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(3)));
        mockMvc.perform(get(API_PATH + "/skill-runtime/runs/{runId}", waitingRunId).with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.id").value((int) waitingRunId))
                .andExpect(jsonPath("$.run.status").value("SUCCEEDED"));
        mockMvc.perform(get(API_PATH + "/skill-mgt/runs/{runId}", waitingRunId).with(mgt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) waitingRunId));
    }

    @Test
    void skillRuntimeEventsStreamReplaysPersistedSequenceAndLastEventId() throws Exception {
        Fixture fixture = publishSkill("PRIVATE", true);
        RequestPostProcessor mgt = mgt();
        MvcResult waiting = mockMvc.perform(post(API_PATH + "/skill-runtime/invoke")
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(invokeBody(fixture, "stream test", "stream-" + uniqueSuffix(), null))))
                .andExpect(status().isOk())
                .andReturn();
        long runId = readLong(waiting, "$.run.id");
        mockMvc.perform(post(API_PATH + "/skill-runtime/runs/{runId}/input", runId)
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "values", List.of(Map.of("name", "topic", "value", "stars"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.status").value("SUCCEEDED"));

        MvcResult stream = mockMvc.perform(
                        get(API_PATH + "/skill-runtime/runs/{runId}/events/stream", runId)
                                .param("afterSeq", "0")
                                .with(mgt)
                                .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andReturn();
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            String content = new String(
                    stream.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
            assertThat(content).contains("event:run.succeeded");
            assertThat(content).contains("id:1");
        });
        completeAsync(stream);

        MvcResult resumeStream = mockMvc.perform(
                        get(API_PATH + "/skill-runtime/runs/{runId}/events/stream", runId)
                                .header("Last-Event-ID", "1")
                                .with(mgt)
                                .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andReturn();
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            String content = new String(
                    resumeStream.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
            assertThat(content).contains("event:run.succeeded");
            assertThat(content).doesNotContain("event:run.started");
        });
        completeAsync(resumeStream);

        mockMvc.perform(get(API_PATH + "/skill-runtime/runs/{runId}/events/stream", runId)
                        .header("Last-Event-ID", "not-a-number")
                        .with(mgt))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LAST_EVENT_ID"));
        mockMvc.perform(get(API_PATH + "/skill-runtime/runs/{runId}/events", runId)
                        .param("afterSeq", "-1")
                        .with(mgt))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_AFTER_SEQ"));
    }

    @Test
    void skillRuntimeAccessVisibilityAndPermissionsAreEnforced() throws Exception {
        Fixture publicFixture = publishSkill("PUBLIC", false);
        Fixture privateFixture = publishSkill("PRIVATE", false);
        RequestPostProcessor mgt = mgt();
        RequestPostProcessor outsider = auth(
                "runtime-outsider-" + uniqueSuffix(), "skill:read", "skill:execute");
        RequestPostProcessor reader = auth("runtime-reader-" + uniqueSuffix(), "skill:read");

        mockMvc.perform(get(API_PATH + "/skill-runtime/catalog"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(API_PATH + "/skill-runtime/invoke")
                        .with(reader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(invokeBody(publicFixture, "denied", "denied-" + uniqueSuffix(), null))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(API_PATH + "/skill-runtime/catalog")
                        .param("size", "100")
                        .with(outsider))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.skillCode == '" + publicFixture.code() + "')]").exists())
                .andExpect(jsonPath("$.items[?(@.skillCode == '" + privateFixture.code() + "')]").doesNotExist());

        MvcResult mgtRun = mockMvc.perform(post(API_PATH + "/skill-runtime/invoke")
                        .with(mgt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(invokeBody(publicFixture, "mgt run", "mgt-" + uniqueSuffix(), null))))
                .andExpect(status().isOk())
                .andReturn();
        long mgtRunId = readLong(mgtRun, "$.run.id");
        mockMvc.perform(get(API_PATH + "/skill-runtime/runs/{runId}", mgtRunId).with(outsider))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SKILL_RUN_ACCESS_DENIED"));
        mockMvc.perform(post(API_PATH + "/skill-runtime/runs/{runId}/cancel", mgtRunId).with(outsider))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(API_PATH + "/skill-runtime/runs/{runId}", mgtRunId).with(mgt))
                .andExpect(status().isOk());

        mockMvc.perform(post(API_PATH + "/skill-runtime/invoke")
                        .with(outsider)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(invokeBody(privateFixture, "hidden", "hidden-" + uniqueSuffix(), null))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SKILL_NOT_FOUND"));
        mockMvc.perform(post(API_PATH + "/skill-runtime/invoke")
                        .with(outsider)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(invokeBody(publicFixture, "allowed", "allowed-" + uniqueSuffix(), null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.status").value("SUCCEEDED"));
    }

    private Fixture publishSkillFlow(String visibility, boolean requireTopic) throws Exception {
        String modelCode = createModel();
        String code = "runtime_skill_" + uniqueSuffix();
        Map<String, Object> create = new LinkedHashMap<>();
        create.put("code", code);
        create.put("name", "Runtime skill " + code);
        create.put("description", "Runtime test skill");
        create.put("visibility", visibility);
        create.put("invocationScope", "ENTRYPOINT");
        MvcResult created = mockMvc.perform(post(API_PATH + "/skill-mgt/skills")
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(create)))
                .andExpect(status().isCreated())
                .andReturn();
        long skillId = readLong(created, "$.id");
        Map<String, Object> draft = new LinkedHashMap<>();
        draft.put("systemPrompt", "You are a runtime test skill.");
        draft.put("skillMarkdown", "Runtime test");
        draft.put("inputSchemaJson", requireTopic
                ? "{\"type\":\"object\",\"required\":[\"topic\"]}"
                : "{\"type\":\"object\"}");
        draft.put("outputSchemaJson", "{\"type\":\"object\"}");
        draft.put("defaultModelCode", modelCode);
        draft.put("selectableModelCodes", List.of(modelCode));
        draft.put("maxOutputTokens", 4096);
        draft.put("contextWindowTokens", 8192);
        draft.put("safetyMarginTokens", 1024);
        draft.put("resources", List.of());
        draft.put("dependencies", List.of());
        MvcResult saved = mockMvc.perform(put(API_PATH + "/skills/{skillId}/draft", skillId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(draft)))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult published = mockMvc.perform(post(API_PATH + "/skills/{skillId}/draft/publish", skillId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "version", "1.0.0",
                                "expectedDigest", readString(saved, "$.digest")))))
                .andExpect(status().isOk())
                .andReturn();
        long versionId = readLong(published, "$.id");
        mockMvc.perform(post(API_PATH + "/skills/{skillId}/versions/{versionId}/activate", skillId, versionId)
                        .with(mgt()))
                .andExpect(status().isOk());
        return new Fixture(skillId, versionId, modelCode, code);
    }

    private Fixture publishSkill(String visibility, boolean requireTopic) throws Exception {
        return publishSkillFlow(visibility, requireTopic);
    }

    private Map<String, Object> invokeBody(
            Fixture fixture, String input, String clientRequestId, List<Map<String, String>> inputValues) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("skillCode", fixture.code());
        body.put("modelCode", fixture.modelCode());
        body.put("clientRequestId", clientRequestId);
        body.put("input", input);
        if (inputValues != null) {
            body.put("inputValues", inputValues);
        }
        return body;
    }

    private String createModel() {
        String suffix = uniqueSuffix();
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix,
                "Runtime provider",
                TEST_PROTOCOL,
                "http://provider.invalid",
                null,
                true,
                Instant.now()));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "runtime-model-" + suffix,
                "Runtime test model",
                "TEXT",
                new BigDecimal("0.0000"),
                true,
                Instant.now()));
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

    private record Fixture(long skillId, long versionId, String modelCode, String code) {
    }

    @TestConfiguration
    static class TestTextProviderConfiguration {
        @Bean
        TextProviderClient runtimeTextProviderClient() {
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
