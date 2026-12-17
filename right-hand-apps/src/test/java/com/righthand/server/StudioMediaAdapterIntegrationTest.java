package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.model.service.MediaModelSpec;
import com.righthand.model.service.ModelCatalogService;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = "test.studio.media.api-key=studio-media-test-secret")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StudioMediaAdapterIntegrationTest {
    private static final String WORK_BASE = API_PATH + "/studio/works";
    private static final String EPISODE_BASE = API_PATH + "/studio/episodes";
    private static final String JOB_BASE = API_PATH + "/studio/generation-jobs";
    private static final String MEDIA_PROTOCOL = "http-media-generation";
    private static final String API_KEY_ENV = "test.studio.media.api-key";
    private static final String API_KEY = "studio-media-test-secret";
    private static final Map<String, List<RecordedRequest>> REQUESTS = new ConcurrentHashMap<>();
    private static HttpServer mediaServer;
    private static String mediaBaseUrl;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ModelProviderRepository providerRepository;

    @Autowired
    private AiModelRepository modelRepository;

    @Autowired
    private ModelCatalogService modelCatalogService;

    @BeforeAll
    static void startMediaServer() throws IOException {
        mediaServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        register("/video", 200,
                "{\"url\":\"https://cdn.example.test/video.mp4\",\"text\":\"Video ready\","
                        + "\"metadata\":{\"durationSeconds\":5}}");
        register("/audio", 200, "{\"url\":\"https://cdn.example.test/audio.mp3\"}");
        register("/composite", 200,
                "{\"url\":\"https://cdn.example.test/composite.json\",\"text\":\"Composite ready\"}");
        register("/rejected", 400, "{\"error\":\"upstream secret detail\"}");
        register("/unavailable", 503, "{\"error\":\"upstream secret detail\"}");
        register("/empty-url", 200, "{\"url\":\"\"}");
        register("/invalid-url", 200, "{\"url\":\"file:///tmp/private.txt\"}");
        mediaServer.start();
        mediaBaseUrl = "http://127.0.0.1:" + mediaServer.getAddress().getPort();
    }

    @AfterAll
    static void stopMediaServer() {
        if (mediaServer != null) {
            mediaServer.stop(0);
        }
    }

    @BeforeEach
    void clearRequests() {
        REQUESTS.clear();
    }

    @Test
    void videoAudioAndCompositeJobsCallHttpMediaProviderAndSettle() throws Exception {
        TestActor actor = createActor("studio-media-success");
        fundAccount(actor, "100.0000");
        long workId = createWork(actor.caller(), "Media work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");
        List<SuccessScenario> scenarios = List.of(
                new SuccessScenario(
                        "VIDEO", "STORYBOARD_VIDEO", "video", "1280x720",
                        "Storyboard the opening", "Video ready",
                        "https://cdn.example.test/video.mp4"),
                new SuccessScenario(
                        "AUDIO", "DUBBING", "audio", "320k",
                        "Dub the episode", null,
                        "https://cdn.example.test/audio.mp3"),
                new SuccessScenario(
                        "COMPOSITE", "PREVIEW", "composite", "1920x1080",
                        "Compose the preview", "Composite ready",
                        "https://cdn.example.test/composite.json"));
        Map<String, Long> createdJobIds = new LinkedHashMap<>();
        Map<String, String> requestBodies = new LinkedHashMap<>();
        for (SuccessScenario scenario : scenarios) {
            ModelDefinition model = createModel(
                    scenario.artifactType(),
                    MEDIA_PROTOCOL,
                    mediaBaseUrl + "/" + scenario.path(),
                    API_KEY_ENV,
                    "10.0000",
                    true,
                    true);
            String body = jobBody(
                    scenario.stage(),
                    scenario.artifactType(),
                    model.modelCode(),
                    scenario.input(),
                    scenario.size(),
                    null,
                    null,
                    scenario.artifactType().toLowerCase() + "-" + uniqueSuffix());
            ResultActions result = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                            .with(actor.caller())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.artifactType").value(scenario.artifactType()))
                    .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                    .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                    .andExpect(jsonPath("$.errorCode").doesNotExist())
                    .andExpect(jsonPath("$.resultAssetId").doesNotExist())
                    .andExpect(jsonPath("$.completedAt").isNotEmpty());
            if (scenario.expectedText() != null) {
                result.andExpect(jsonPath("$.resultText").value(scenario.expectedText()));
            } else {
                result.andExpect(jsonPath("$.resultText").doesNotExist());
            }
            MvcResult created = result.andReturn();
            String createdBody = created.getResponse().getContentAsString();
            assertThat(createdBody).doesNotContain(API_KEY);
            long jobId = readLong(createdBody, "$.id");
            assertThat(readDecimal(createdBody, "$.unitCost")).isEqualByComparingTo("10.0000");
            assertThat(readDecimal(createdBody, "$.actualCost")).isEqualByComparingTo("10.0000");
            createdJobIds.put(scenario.artifactType(), jobId);
            requestBodies.put(scenario.artifactType(), body);
            String resultJson = JsonPath.read(createdBody, "$.resultJson");
            assertThat((String) JsonPath.read(resultJson, "$.url")).isEqualTo(scenario.expectedUrl());
            assertThat((String) JsonPath.read(resultJson, "$.artifactType"))
                    .isEqualTo(scenario.artifactType());
            if (scenario.expectedMetadataSeconds() != null) {
                Number seconds = JsonPath.read(resultJson, "$.metadata.durationSeconds");
                assertThat(seconds.intValue()).isEqualTo(scenario.expectedMetadataSeconds());
            }
            List<RecordedRequest> calls = requestsFor(scenario.path());
            assertThat(calls).hasSize(1);
            RecordedRequest call = calls.getFirst();
            assertThat(call.method()).isEqualTo("POST");
            assertThat(call.authorization()).isEqualTo("Bearer " + API_KEY);
            assertThat(call.contentType()).startsWith("application/json");
            assertThat((String) JsonPath.read(call.body(), "$.model")).isEqualTo(model.modelCode());
            assertThat((String) JsonPath.read(call.body(), "$.capability"))
                    .isEqualTo(scenario.artifactType());
            assertThat((String) JsonPath.read(call.body(), "$.prompt")).isEqualTo(scenario.input());
            assertThat((String) JsonPath.read(call.body(), "$.size")).isEqualTo(scenario.size());
        }

        assertAccount(actor, "70.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(6);
        assertThat(countLedgerEntries(actor, "STUDIO_GENERATION")).isEqualTo(6);

        long videoJobId = createdJobIds.get("VIDEO");
        MvcResult replay = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBodies.get("VIDEO")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value((int) videoJobId))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andReturn();
        assertThat(readLong(replay.getResponse().getContentAsString(), "$.id")).isEqualTo(videoJobId);
        assertThat(requestsFor("video")).hasSize(1);
        assertThat(requestsFor("audio")).hasSize(1);
        assertThat(requestsFor("composite")).hasSize(1);
        assertAccount(actor, "70.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(6);
    }

    @Test
    void mediaProviderFailuresRefundAndExposeOnlySafeErrors() throws Exception {
        TestActor actor = createActor("studio-media-failure");
        fundAccount(actor, "50.0000");
        long workId = createWork(actor.caller(), "Failing media work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");
        List<FailureScenario> scenarios = List.of(
                new FailureScenario(
                        "VIDEO", "STORYBOARD_VIDEO", "rejected", MEDIA_PROTOCOL,
                        "PROVIDER_REQUEST_REJECTED", "Media provider rejected the request (HTTP 400)."),
                new FailureScenario(
                        "AUDIO", "DUBBING", "unavailable", MEDIA_PROTOCOL,
                        "PROVIDER_UNAVAILABLE", "Media provider is unavailable (HTTP 503)."),
                new FailureScenario(
                        "COMPOSITE", "DUBBING", "empty-url", MEDIA_PROTOCOL,
                        "PROVIDER_EMPTY_RESULT", "Media provider returned no result URL."),
                new FailureScenario(
                        "VIDEO", "STORYBOARD_VIDEO", "invalid-url", MEDIA_PROTOCOL,
                        "PROVIDER_RESPONSE_INVALID", "Media provider returned an invalid result URL."),
                new FailureScenario(
                        "VIDEO", "STORYBOARD_VIDEO", "unused", "unsupported-media-protocol",
                        "STUDIO_MEDIA_PROVIDER_UNAVAILABLE", "Video provider is unavailable."));
        String firstFailureBody = null;
        long firstFailureJobId = 0;
        for (FailureScenario scenario : scenarios) {
            ModelDefinition model = createModel(
                    scenario.artifactType(),
                    scenario.protocol(),
                    mediaBaseUrl + "/" + scenario.path(),
                    API_KEY_ENV,
                    "10.0000",
                    true,
                    true);
            String body = jobBody(
                    scenario.stage(),
                    scenario.artifactType(),
                    model.modelCode(),
                    "Fail this media request",
                    "1280x720",
                    null,
                    null,
                    scenario.artifactType().toLowerCase() + "-" + uniqueSuffix());
            MvcResult created = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                            .with(actor.caller())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isCreated())
                    .andExpect(header().exists("Location"))
                    .andExpect(jsonPath("$.artifactType").value(scenario.artifactType()))
                    .andExpect(jsonPath("$.status").value("FAILED"))
                    .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                    .andExpect(jsonPath("$.errorCode").value(scenario.errorCode()))
                    .andExpect(jsonPath("$.errorMessage").value(scenario.errorMessage()))
                    .andExpect(jsonPath("$.resultJson").doesNotExist())
                    .andExpect(jsonPath("$.resultText").doesNotExist())
                    .andExpect(jsonPath("$.resultAssetId").doesNotExist())
                    .andExpect(jsonPath("$.completedAt").isNotEmpty())
                    .andReturn();
            String createdBody = created.getResponse().getContentAsString();
            assertThat(createdBody)
                    .doesNotContain("upstream secret detail")
                    .doesNotContain(API_KEY);
            long jobId = readLong(createdBody, "$.id");
            assertThat(readDecimal(createdBody, "$.actualCost")).isEqualByComparingTo("0");
            if (firstFailureBody == null) {
                firstFailureBody = body;
                firstFailureJobId = jobId;
            }
            if (MEDIA_PROTOCOL.equals(scenario.protocol())) {
                List<RecordedRequest> calls = requestsFor(scenario.path());
                assertThat(calls).hasSize(1);
                assertThat(calls.getFirst().authorization()).isEqualTo("Bearer " + API_KEY);
            }
            MvcResult fetched = mockMvc.perform(get(JOB_BASE + "/" + jobId).with(actor.caller()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.errorCode").value(scenario.errorCode()))
                    .andReturn();
            assertThat(fetched.getResponse().getContentAsString())
                    .doesNotContain("upstream secret detail")
                    .doesNotContain(API_KEY);
        }
        assertThat(REQUESTS).doesNotContainKey("/unused/media/generations");
        assertAccount(actor, "50.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(10);
        assertThat(countLedgerEntries(actor, "STUDIO_GENERATION")).isEqualTo(10);

        mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstFailureBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value((int) firstFailureJobId))
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorCode").value("PROVIDER_REQUEST_REJECTED"));
        assertThat(requestsFor("rejected")).hasSize(1);
        assertAccount(actor, "50.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(10);
    }

    @Test
    void mediaModelQueryRequiresEnabledMatchingModelAndProvider() {
        ModelDefinition model = createModel(
                "VIDEO", MEDIA_PROTOCOL, mediaBaseUrl + "/video", API_KEY_ENV, "6.5000", true, true);

        MediaModelSpec spec = modelCatalogService.requireMediaModel("VIDEO", model.modelCode());

        assertThat(spec.modelCode()).isEqualTo(model.modelCode());
        assertThat(spec.capability()).isEqualTo("VIDEO");
        assertThat(spec.protocol()).isEqualTo(MEDIA_PROTOCOL);
        assertThat(spec.unitCost()).isEqualByComparingTo("6.5000");
        assertThat(spec.providerCode()).isEqualTo(model.providerCode());
        assertThat(spec.baseUrl()).isEqualTo(mediaBaseUrl + "/video");
        assertThat(spec.apiKeyEnv()).isEqualTo(API_KEY_ENV);

        assertMediaModelNotFound("AUDIO", model.modelCode(), "MODEL_NOT_FOUND");
        ModelDefinition disabledModel = createModel(
                "VIDEO", MEDIA_PROTOCOL, mediaBaseUrl + "/video", API_KEY_ENV, "1.0000", false, true);
        assertMediaModelNotFound("VIDEO", disabledModel.modelCode(), "MODEL_NOT_FOUND");
        ModelDefinition disabledProviderModel = createModel(
                "VIDEO", MEDIA_PROTOCOL, mediaBaseUrl + "/video", API_KEY_ENV, "1.0000", true, false);
        assertMediaModelNotFound("VIDEO", disabledProviderModel.modelCode(), "MODEL_PROVIDER_NOT_FOUND");
        Throwable thrown = catchThrowable(() -> modelCatalogService.requireMediaModel("VIDEO", "  "));
        assertThat(thrown).isInstanceOfSatisfying(
                ValidationException.class, exception -> assertThat(exception.code()).isEqualTo("INVALID_MODEL_CODE"));
    }

    private void assertMediaModelNotFound(String capability, String modelCode, String expectedCode) {
        Throwable thrown = catchThrowable(() -> modelCatalogService.requireMediaModel(capability, modelCode));
        assertThat(thrown).isInstanceOfSatisfying(
                NotFoundException.class, exception -> assertThat(exception.code()).isEqualTo(expectedCode));
    }

    private static void register(String prefix, int status, String responseBody) {
        mediaServer.createContext(prefix + "/media/generations", exchange -> {
            String path = exchange.getRequestURI().getPath();
            RecordedRequest recorded = new RecordedRequest(
                    exchange.getRequestMethod(),
                    exchange.getRequestHeaders().getFirst("Authorization"),
                    exchange.getRequestHeaders().getFirst("Content-Type"),
                    new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            REQUESTS.computeIfAbsent(path, ignored -> new CopyOnWriteArrayList<>()).add(recorded);
            byte[] response = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, response.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
    }

    private static List<RecordedRequest> requestsFor(String pathPrefix) {
        return REQUESTS.getOrDefault("/" + pathPrefix + "/media/generations", List.of());
    }

    private TestActor createActor(String prefix) throws Exception {
        String subject = prefix + "-" + UUID.randomUUID();
        RequestPostProcessor caller = auth(
                subject, "studio:read", "studio:write", "billing:read", "generation:read", "generation:submit");
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        long userId = readLong(me.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(get(API_PATH + "/billing/account").with(caller)).andExpect(status().isOk());
        return new TestActor(subject, userId, caller);
    }

    private void fundAccount(TestActor actor, String amount) {
        int updated = jdbcTemplate.update(
                "update rh_billing_account set available_balance = ?, frozen_balance = 0 where user_id = ?",
                new BigDecimal(amount),
                actor.userId());
        assertThat(updated).isEqualTo(1);
    }

    private void assertAccount(TestActor actor, String available, String frozen) throws Exception {
        MvcResult result = mockMvc.perform(get(API_PATH + "/billing/account").with(actor.caller()))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        assertThat(readDecimal(body, "$.availableBalance")).isEqualByComparingTo(available);
        assertThat(readDecimal(body, "$.frozenBalance")).isEqualByComparingTo(frozen);
    }

    private String ledgerBody(TestActor actor) throws Exception {
        MvcResult result = mockMvc.perform(get(API_PATH + "/billing/ledger")
                        .with(actor.caller())
                        .param("page", "0")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andReturn();
        return result.getResponse().getContentAsString();
    }

    private int countLedgerEntries(TestActor actor, String bizType) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from rh_balance_log where user_id = ? and biz_type = ?",
                Integer.class,
                actor.userId(),
                bizType);
        assertThat(count).isNotNull();
        return count;
    }

    private long createWork(RequestPostProcessor caller, String title) throws Exception {
        MvcResult result = mockMvc.perform(post(WORK_BASE)
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("title", title))))
                .andExpect(status().isCreated())
                .andReturn();
        return readLong(result.getResponse().getContentAsString(), "$.id");
    }

    private long createEpisode(RequestPostProcessor caller, long workId, String body) throws Exception {
        MvcResult result = mockMvc.perform(post(WORK_BASE + "/" + workId + "/episodes")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return readLong(result.getResponse().getContentAsString(), "$.id");
    }

    private ModelDefinition createModel(
            String capability,
            String protocol,
            String baseUrl,
            String apiKeyEnv,
            String unitCost,
            boolean modelEnabled,
            boolean providerEnabled) {
        Instant now = Instant.now();
        String suffix = UUID.randomUUID().toString().replace("-", "");
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix,
                "Test media provider",
                protocol,
                baseUrl,
                apiKeyEnv,
                providerEnabled,
                now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "media-model-" + suffix,
                "Test media model",
                capability,
                new BigDecimal(unitCost),
                modelEnabled,
                now));
        return new ModelDefinition(model.getModelCode(), provider.getCode());
    }

    private String jobBody(
            String stage,
            String artifactType,
            String modelCode,
            String input,
            String size,
            Long workspaceId,
            String nodeId,
            String clientRequestId)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("stage", stage);
        body.put("artifactType", artifactType);
        body.put("modelCode", modelCode);
        body.put("input", input);
        if (size != null) {
            body.put("size", size);
        }
        if (workspaceId != null) {
            body.put("workspaceId", workspaceId);
        }
        if (nodeId != null) {
            body.put("nodeId", nodeId);
        }
        body.put("clientRequestId", clientRequestId);
        return objectMapper.writeValueAsString(body);
    }

    private static String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private static BigDecimal readDecimal(String body, String path) {
        Object value = JsonPath.read(body, path);
        return new BigDecimal(value.toString());
    }

    private static int jsonInt(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.intValue();
    }

    private record TestActor(String subject, long userId, RequestPostProcessor caller) {
    }

    private record ModelDefinition(String modelCode, String providerCode) {
    }

    private record SuccessScenario(
            String artifactType,
            String stage,
            String path,
            String size,
            String input,
            String expectedText,
            String expectedUrl) {
        Integer expectedMetadataSeconds() {
            return "VIDEO".equals(artifactType) ? 5 : null;
        }
    }

    private record FailureScenario(
            String artifactType,
            String stage,
            String path,
            String protocol,
            String errorCode,
            String errorMessage) {
    }

    private record RecordedRequest(String method, String authorization, String contentType, String body) {
    }
}
