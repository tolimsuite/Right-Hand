package com.righthand.server;

import static com.righthand.server.TestJwt.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.communal.event.ImageGenerationFailedEvent;
import com.righthand.generation.service.ImageGenerationDispatcher;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.provider.core.image.ImageProviderClient;
import com.righthand.provider.core.image.ImageProviderException;
import com.righthand.provider.core.image.ImageProviderRequest;
import com.righthand.provider.core.image.ImageProviderResult;
import com.righthand.provider.core.media.MediaProviderClient;
import com.righthand.provider.core.media.MediaProviderException;
import com.righthand.provider.core.media.MediaProviderRequest;
import com.righthand.provider.core.media.MediaProviderResult;
import com.righthand.provider.core.text.TextProviderClient;
import com.righthand.provider.core.text.TextProviderException;
import com.righthand.provider.core.text.TextProviderMessage;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(StudioGenerationIntegrationTest.TestProviderConfiguration.class)
class StudioGenerationIntegrationTest {
    private static final String WORK_BASE = "/api/v1/studio/works";
    private static final String EPISODE_BASE = "/api/v1/studio/episodes";
    private static final String JOB_BASE = "/api/v1/studio/generation-jobs";
    private static final String TEXT_PROTOCOL = "test-studio-text";
    private static final String FAILING_TEXT_PROTOCOL = "test-studio-text-fail";
    private static final String EXPLODING_TEXT_PROTOCOL = "test-studio-text-boom";
    private static final String IMAGE_PROTOCOL = "test-studio-image";
    private static final String FAILING_IMAGE_PROTOCOL = "test-studio-image-fail";
    private static final String MEDIA_PROTOCOL = "test-studio-media";
    private static final String SUCCESS_IMAGE_URL = "https://cdn.example.test/studio-generated.png";
    private static final String SUCCESS_VIDEO_URL = "https://cdn.example.test/studio-generated.mp4";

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
    private ImageGenerationDispatcher imageGenerationDispatcher;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private RecordingTextProviderClient recordingTextProviderClient;

    @Autowired
    private FailingTextProviderClient failingTextProviderClient;

    @Autowired
    private ExplodingTextProviderClient explodingTextProviderClient;

    @Autowired
    private RecordingImageProviderClient recordingImageProviderClient;

    @Autowired
    private FailingImageProviderClient failingImageProviderClient;

    @Autowired
    private RecordingMediaProviderClient recordingMediaProviderClient;

    @Test
    void textGenerationSettlesFixedCostAndReplaysIdempotently() throws Exception {
        TestActor actor = createActor("studio-text-success");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "25.0000", true, true);
        long workId = createWork(actor.caller(), "Text work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode 1\"}");
        long otherEpisodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode 2\"}");
        String clientRequestId = "text-" + uniqueSuffix();
        String body = jobBody(
                "STORY_SCRIPT", "TEXT", model.modelCode(), "Write a scene", null, null, null, clientRequestId);

        MvcResult created = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.episodeId").value((int) episodeId))
                .andExpect(jsonPath("$.stage").value("STORY_SCRIPT"))
                .andExpect(jsonPath("$.artifactType").value("TEXT"))
                .andExpect(jsonPath("$.modelCode").value(model.modelCode()))
                .andExpect(jsonPath("$.clientRequestId").value(clientRequestId))
                .andExpect(jsonPath("$.input").value("Write a scene"))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                .andExpect(jsonPath("$.resultText").value("Echo Write a scene"))
                .andExpect(jsonPath("$.generationTaskId").doesNotExist())
                .andExpect(jsonPath("$.resultAssetId").doesNotExist())
                .andExpect(jsonPath("$.errorCode").doesNotExist())
                .andExpect(jsonPath("$.errorMessage").doesNotExist())
                .andExpect(jsonPath("$.completedAt").isNotEmpty())
                .andExpect(jsonPath("$.ownerUserId").doesNotExist())
                .andExpect(jsonPath("$.billingTraceId").doesNotExist())
                .andExpect(jsonPath("$.protocol").doesNotExist())
                .andExpect(jsonPath("$.baseUrl").doesNotExist())
                .andExpect(jsonPath("$.apiKeyEnv").doesNotExist())
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long jobId = readLong(createdBody, "$.id");
        assertThat(created.getResponse().getHeader("Location"))
                .endsWith("/api/v1/studio/generation-jobs/" + jobId);
        assertThat(readDecimal(createdBody, "$.unitCost")).isEqualByComparingTo("25.0000");
        assertThat(readDecimal(createdBody, "$.actualCost")).isEqualByComparingTo("25.0000");
        String resultJson = JsonPath.read(createdBody, "$.resultJson");
        assertThat((String) JsonPath.read(resultJson, "$.text")).isEqualTo("Echo Write a scene");

        List<RecordedTextCall> calls = recordingTextProviderClient.callsFor(model.modelCode());
        assertThat(calls).hasSize(1);
        RecordedTextCall call = calls.getFirst();
        assertThat(call.transactionActive()).isFalse();
        assertThat(call.jobStateAtCall()).isEqualTo("PROCESSING/FROZEN");
        assertThat(call.request().modelCode()).isEqualTo(model.modelCode());
        assertThat(call.request().baseUrl()).isEqualTo("http://provider.invalid");
        assertThat(call.request().messages())
                .containsExactly(new TextProviderMessage("user", "Write a scene"));

        assertAccount(actor, "75.0000", "0.0000");
        String ledgerBody = ledgerBody(actor);
        assertThat(jsonInt(ledgerBody, "$.total")).isEqualTo(2);
        assertThat((String) JsonPath.read(ledgerBody, "$.items[0].changeType")).isEqualTo("SETTLE");
        assertThat((String) JsonPath.read(ledgerBody, "$.items[0].bizType")).isEqualTo("STUDIO_GENERATION");
        assertThat(((Number) JsonPath.read(ledgerBody, "$.items[0].bizId")).longValue()).isEqualTo(jobId);
        assertThat((String) JsonPath.read(ledgerBody, "$.items[1].changeType")).isEqualTo("FREEZE");
        assertThat((String) JsonPath.read(ledgerBody, "$.items[1].bizType")).isEqualTo("STUDIO_GENERATION");

        mockMvc.perform(get(JOB_BASE + "/" + jobId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) jobId))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                .andExpect(jsonPath("$.resultText").value("Echo Write a scene"))
                .andExpect(jsonPath("$.resultJson").isString())
                .andExpect(jsonPath("$.ownerUserId").doesNotExist());
        mockMvc.perform(get(EPISODE_BASE + "/" + episodeId + "/generation-jobs").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) jobId));

        mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value((int) jobId))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));
        assertThat(recordingTextProviderClient.callsFor(model.modelCode())).hasSize(1);
        assertAccount(actor, "75.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(2);

        ModelDefinition otherModel = createModel("TEXT", TEXT_PROTOCOL, "5.0000", true, true);
        List<String> conflictingBodies = List.of(
                jobBody("STORY_SCRIPT", "TEXT", model.modelCode(), "Different input", null, null, null, clientRequestId),
                jobBody("STORY_SCRIPT", "TEXT", otherModel.modelCode(), "Write a scene", null, null, null, clientRequestId),
                jobBody("STORY_SCRIPT", "IMAGE", model.modelCode(), "Write a scene", null, null, null, clientRequestId),
                jobBody("PREVIEW", "TEXT", model.modelCode(), "Write a scene", null, null, null, clientRequestId));
        for (String conflictingBody : conflictingBodies) {
            expectError(
                    post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                            .with(actor.caller())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(conflictingBody),
                    409,
                    "STUDIO_GENERATION_IDEMPOTENCY_CONFLICT");
        }
        expectError(
                post(EPISODE_BASE + "/" + otherEpisodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body),
                409,
                "STUDIO_GENERATION_IDEMPOTENCY_CONFLICT");
        assertThat(recordingTextProviderClient.callsFor(model.modelCode())).hasSize(1);
        assertAccount(actor, "75.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(2);
        assertThat(countStudioJobs(actor)).isEqualTo(1);

        TestActor otherOwner = createActor("studio-text-other-owner");
        fundAccount(otherOwner, "100.0000");
        long otherWorkId = createWork(otherOwner.caller(), "Other text work");
        long otherOwnerEpisodeId = createEpisode(
                otherOwner.caller(), otherWorkId, "{\"title\":\"Other episode\"}");
        MvcResult otherOwnerCreated = mockMvc.perform(post(EPISODE_BASE + "/" + otherOwnerEpisodeId + "/generation-jobs")
                        .with(otherOwner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andReturn();
        assertThat(readLong(otherOwnerCreated.getResponse().getContentAsString(), "$.id")).isNotEqualTo(jobId);
        assertThat(recordingTextProviderClient.callsFor(model.modelCode())).hasSize(2);
        assertAccount(otherOwner, "75.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(otherOwner), "$.total")).isEqualTo(2);
    }

    @Test
    void textGenerationFailureRefundsAndRecordsOnlySafeErrors() throws Exception {
        TestActor actor = createActor("studio-text-failure");
        fundAccount(actor, "40.0000");
        ModelDefinition failingModel = createModel("TEXT", FAILING_TEXT_PROTOCOL, "10.0000", true, true);
        long workId = createWork(actor.caller(), "Failing text work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");
        String clientRequestId = "text-fail-" + uniqueSuffix();
        String body = jobBody(
                "STORY_SCRIPT", "TEXT", failingModel.modelCode(), "Fail this", null, null, null, clientRequestId);

        MvcResult created = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.errorCode").value("TEST_STUDIO_TEXT_FAILED"))
                .andExpect(jsonPath("$.errorMessage").value("Test studio text provider failed."))
                .andExpect(jsonPath("$.resultText").doesNotExist())
                .andExpect(jsonPath("$.resultJson").doesNotExist())
                .andExpect(jsonPath("$.completedAt").isNotEmpty())
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long jobId = readLong(createdBody, "$.id");
        assertThat(readDecimal(createdBody, "$.actualCost")).isEqualByComparingTo("0");
        assertThat(failingTextProviderClient.callCount(failingModel.modelCode())).isEqualTo(1);
        assertAccount(actor, "40.0000", "0.0000");
        String ledgerBody = ledgerBody(actor);
        assertThat(jsonInt(ledgerBody, "$.total")).isEqualTo(2);
        assertThat((String) JsonPath.read(ledgerBody, "$.items[0].changeType")).isEqualTo("REFUND");
        assertThat((String) JsonPath.read(ledgerBody, "$.items[0].bizType")).isEqualTo("STUDIO_GENERATION");
        assertThat(((Number) JsonPath.read(ledgerBody, "$.items[0].bizId")).longValue()).isEqualTo(jobId);
        assertThat((String) JsonPath.read(ledgerBody, "$.items[1].changeType")).isEqualTo("FREEZE");

        mockMvc.perform(get(JOB_BASE + "/" + jobId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.errorCode").value("TEST_STUDIO_TEXT_FAILED"));

        mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value((int) jobId))
                .andExpect(jsonPath("$.status").value("FAILED"));
        assertThat(failingTextProviderClient.callCount(failingModel.modelCode())).isEqualTo(1);
        assertAccount(actor, "40.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(2);

        ModelDefinition explodingModel = createModel("TEXT", EXPLODING_TEXT_PROTOCOL, "5.0000", true, true);
        String explodingBody = jobBody(
                "STORY_SCRIPT",
                "TEXT",
                explodingModel.modelCode(),
                "Trigger a bug",
                null,
                null,
                null,
                "text-boom-" + uniqueSuffix());
        MvcResult exploded = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(explodingBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.errorCode").value("STUDIO_GENERATION_FAILED"))
                .andExpect(jsonPath("$.errorMessage").value("Studio text generation failed."))
                .andReturn();
        assertThat(exploded.getResponse().getContentAsString())
                .doesNotContain("secret provider detail");
        assertThat(explodingTextProviderClient.callCount(explodingModel.modelCode())).isEqualTo(1);
        assertAccount(actor, "40.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(4);
    }

    @Test
    void textGenerationRequiresEnabledMatchingModelAndSufficientBalance() throws Exception {
        TestActor actor = createActor("studio-text-models");
        fundAccount(actor, "5.0000");
        long workId = createWork(actor.caller(), "Model checks");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");
        String stage = "STORY_SCRIPT";

        expectError(
                post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody(stage, "TEXT", "missing-" + uniqueSuffix(), "Text", null, null, null, "missing-" + uniqueSuffix())),
                404,
                "MODEL_NOT_FOUND");

        ModelDefinition imageModel = createModel("IMAGE", IMAGE_PROTOCOL, "25.0000", true, true);
        expectError(
                post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody(stage, "TEXT", imageModel.modelCode(), "Text", null, null, null, "wrong-capability-" + uniqueSuffix())),
                404,
                "MODEL_NOT_FOUND");

        ModelDefinition disabledModel = createModel("TEXT", TEXT_PROTOCOL, "25.0000", false, true);
        expectError(
                post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody(stage, "TEXT", disabledModel.modelCode(), "Text", null, null, null, "disabled-" + uniqueSuffix())),
                404,
                "MODEL_NOT_FOUND");

        ModelDefinition disabledProviderModel = createModel("TEXT", TEXT_PROTOCOL, "25.0000", true, false);
        expectError(
                post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody(stage, "TEXT", disabledProviderModel.modelCode(), "Text", null, null, null, "provider-" + uniqueSuffix())),
                404,
                "MODEL_PROVIDER_NOT_FOUND");
        assertThat(countStudioJobs(actor)).isZero();

        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "25.0000", true, true);
        String clientRequestId = "insufficient-" + uniqueSuffix();
        String body = jobBody(stage, "TEXT", model.modelCode(), "Too expensive", null, null, null, clientRequestId);
        expectError(
                post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body),
                409,
                "INSUFFICIENT_BALANCE");
        assertThat(countStudioJobs(actor)).isZero();
        assertAccount(actor, "5.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isZero();
        assertThat(recordingTextProviderClient.callsFor(model.modelCode())).isEmpty();

        fundAccount(actor, "100.0000");
        mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"));
        assertThat(recordingTextProviderClient.callsFor(model.modelCode())).hasSize(1);
        assertAccount(actor, "75.0000", "0.0000");
    }

    @Test
    void generationJobsRequireStudioAuthoritiesAndOwnershipWithAdminOverride() throws Exception {
        TestActor owner = createActor("studio-access-owner");
        fundAccount(owner, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "25.0000", true, true);
        long workId = createWork(owner.caller(), "Access work");
        long episodeId = createEpisode(owner.caller(), workId, "{\"title\":\"Episode\"}");
        String clientRequestId = "owner-" + uniqueSuffix();
        String ownerBody = jobBody(
                "STORY_SCRIPT", "TEXT", model.modelCode(), "Write a scene", null, null, null, clientRequestId);
        MvcResult created = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ownerBody))
                .andExpect(status().isCreated())
                .andReturn();
        long jobId = readLong(created.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(get(JOB_BASE + "/" + jobId))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        String readerSubject = "studio-reader-" + uniqueSuffix();
        JwtRequestPostProcessor reader = auth(readerSubject, "studio:read");
        expectError(get(JOB_BASE + "/" + jobId).with(reader), 403, "STUDIO_GENERATION_JOB_ACCESS_DENIED");
        expectError(
                get(EPISODE_BASE + "/" + episodeId + "/generation-jobs").with(reader),
                403,
                "STUDIO_EPISODE_ACCESS_DENIED");
        expectError(
                post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(reader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ownerBody),
                403,
                "FORBIDDEN");

        JwtRequestPostProcessor writerOnly = auth("studio-writer-" + uniqueSuffix(), "studio:write");
        expectError(get(JOB_BASE + "/" + jobId).with(writerOnly), 403, "FORBIDDEN");
        expectError(
                get(EPISODE_BASE + "/" + episodeId + "/generation-jobs").with(writerOnly),
                403,
                "FORBIDDEN");

        TestActor outsider = createActor("studio-access-outsider");
        expectError(get(JOB_BASE + "/" + jobId).with(outsider.caller()), 403, "STUDIO_GENERATION_JOB_ACCESS_DENIED");
        expectError(
                get(EPISODE_BASE + "/" + episodeId + "/generation-jobs").with(outsider.caller()),
                403,
                "STUDIO_EPISODE_ACCESS_DENIED");
        expectError(
                post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(outsider.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ownerBody),
                403,
                "STUDIO_EPISODE_ACCESS_DENIED");

        expectError(get(JOB_BASE + "/999999999").with(owner.caller()), 404, "STUDIO_GENERATION_JOB_NOT_FOUND");
        expectError(
                get(EPISODE_BASE + "/999999999/generation-jobs").with(owner.caller()),
                404,
                "STUDIO_EPISODE_NOT_FOUND");
        expectError(
                post(EPISODE_BASE + "/999999999/generation-jobs")
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ownerBody),
                404,
                "STUDIO_EPISODE_NOT_FOUND");

        TestActor admin = adminActor();
        mockMvc.perform(get(JOB_BASE + "/" + jobId).with(admin.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) jobId));
        mockMvc.perform(get(EPISODE_BASE + "/" + episodeId + "/generation-jobs").with(admin.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));

        String adminBody = jobBody(
                "PREVIEW", "TEXT", model.modelCode(), "Admin authored", null, null, null, "admin-" + uniqueSuffix());
        MvcResult adminCreated = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(admin.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adminBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andReturn();
        long adminJobId = readLong(adminCreated.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(get(JOB_BASE + "/" + adminJobId).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultText").value("Echo Admin authored"));
        assertAccount(owner, "50.0000", "0.0000");
        assertAccount(admin, "0.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(owner), "$.total")).isEqualTo(4);

        mockMvc.perform(get(EPISODE_BASE + "/" + episodeId + "/generation-jobs").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].id").value((int) adminJobId));

        TestActor secondOwner = createActor("studio-access-second");
        fundAccount(secondOwner, "100.0000");
        long secondWorkId = createWork(secondOwner.caller(), "Second access work");
        long secondEpisodeId = createEpisode(
                secondOwner.caller(), secondWorkId, "{\"title\":\"Second episode\"}");
        mockMvc.perform(post(EPISODE_BASE + "/" + secondEpisodeId + "/generation-jobs")
                        .with(secondOwner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ownerBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));
        assertAccount(secondOwner, "75.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(secondOwner), "$.total")).isEqualTo(2);
        assertThat(recordingTextProviderClient.callsFor(model.modelCode())).hasSize(3);
    }

    @Test
    void imageGenerationJobDelegatesBillingAndCompletesFromImageEvents() throws Exception {
        TestActor actor = createActor("studio-image-success");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("IMAGE", IMAGE_PROTOCOL, "25.0000", true, true);
        long workId = createWork(actor.caller(), "Image work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");
        String clientRequestId = "image-" + uniqueSuffix();
        String body = jobBody(
                "STORYBOARD_SCRIPT",
                "IMAGE",
                model.modelCode(),
                "A cinematic lighthouse",
                "1024x1024",
                null,
                null,
                clientRequestId);

        MvcResult created = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.billingStatus").value("DELEGATED"))
                .andExpect(jsonPath("$.size").value("1024x1024"))
                .andExpect(jsonPath("$.generationTaskId").isNumber())
                .andExpect(jsonPath("$.resultAssetId").doesNotExist())
                .andExpect(jsonPath("$.resultJson").doesNotExist())
                .andExpect(jsonPath("$.completedAt").doesNotExist())
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long jobId = readLong(createdBody, "$.id");
        long taskId = readLong(createdBody, "$.generationTaskId");
        assertThat(readDecimal(createdBody, "$.unitCost")).isEqualByComparingTo("25.0000");
        assertThat(readDecimal(createdBody, "$.actualCost")).isEqualByComparingTo("0");

        Map<String, Object> jobRow = jdbcTemplate.queryForMap(
                "select generation_task_id, status, billing_status from rh_studio_generation_job where id = ?",
                jobId);
        assertThat(((Number) jobRow.get("generation_task_id")).longValue()).isEqualTo(taskId);
        assertThat(jobRow.get("status")).isEqualTo("PENDING");
        assertThat(jobRow.get("billing_status")).isEqualTo("DELEGATED");
        Map<String, Object> taskRow = jdbcTemplate.queryForMap(
                "select owner_user_id, model_code, prompt, size, idempotency_key, status, billing_status "
                        + "from rh_image_generation_task where id = ?",
                taskId);
        assertThat(((Number) taskRow.get("owner_user_id")).longValue()).isEqualTo(actor.userId());
        assertThat(taskRow.get("model_code")).isEqualTo(model.modelCode());
        assertThat(taskRow.get("prompt")).isEqualTo("A cinematic lighthouse");
        assertThat(taskRow.get("size")).isEqualTo("1024x1024");
        assertThat(taskRow.get("idempotency_key")).isEqualTo("studio-generation-job-" + jobId);
        assertThat(taskRow.get("status")).isEqualTo("PENDING");
        assertThat(taskRow.get("billing_status")).isEqualTo("FROZEN");

        assertAccount(actor, "75.0000", "25.0000");
        String ledgerBeforeDispatch = ledgerBody(actor);
        assertThat(jsonInt(ledgerBeforeDispatch, "$.total")).isEqualTo(1);
        assertThat((String) JsonPath.read(ledgerBeforeDispatch, "$.items[0].changeType")).isEqualTo("FREEZE");
        assertThat((String) JsonPath.read(ledgerBeforeDispatch, "$.items[0].bizType")).isEqualTo("IMAGE_GENERATION");
        assertThat(countLedgerEntries(actor, "STUDIO_GENERATION")).isZero();

        mockMvc.perform(get("/api/v1/image-generations/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.billingStatus").value("FROZEN"));

        assertThat(imageGenerationDispatcher.dispatchTask(taskId)).isTrue();
        assertThat(recordingImageProviderClient.callCount(model.modelCode())).isEqualTo(1);
        mockMvc.perform(get("/api/v1/image-generations/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                .andExpect(jsonPath("$.resultUrl").value(SUCCESS_IMAGE_URL));

        MvcResult completed = mockMvc.perform(get(JOB_BASE + "/" + jobId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("DELEGATED"))
                .andExpect(jsonPath("$.generationTaskId").value((int) taskId))
                .andExpect(jsonPath("$.resultAssetId").isNumber())
                .andExpect(jsonPath("$.errorCode").doesNotExist())
                .andExpect(jsonPath("$.completedAt").isNotEmpty())
                .andReturn();
        String completedBody = completed.getResponse().getContentAsString();
        long assetId = readLong(completedBody, "$.resultAssetId");
        assertThat(readDecimal(completedBody, "$.actualCost")).isEqualByComparingTo("25.0000");
        String imageResultJson = JsonPath.read(completedBody, "$.resultJson");
        assertThat(((Number) JsonPath.read(imageResultJson, "$.assetId")).longValue()).isEqualTo(assetId);
        assertThat((String) JsonPath.read(imageResultJson, "$.imageUrl")).isEqualTo(SUCCESS_IMAGE_URL);

        assertAccount(actor, "75.0000", "0.0000");
        String ledgerAfterDispatch = ledgerBody(actor);
        assertThat(jsonInt(ledgerAfterDispatch, "$.total")).isEqualTo(2);
        assertThat((String) JsonPath.read(ledgerAfterDispatch, "$.items[0].changeType")).isEqualTo("SETTLE");
        assertThat((String) JsonPath.read(ledgerAfterDispatch, "$.items[0].bizType")).isEqualTo("IMAGE_GENERATION");
        assertThat((String) JsonPath.read(ledgerAfterDispatch, "$.items[1].changeType")).isEqualTo("FREEZE");
        assertThat(countLedgerEntries(actor, "STUDIO_GENERATION")).isZero();

        mockMvc.perform(get("/api/v1/image-generations/" + taskId + "/events")
                        .with(actor.caller())
                        .param("afterSeq", "0")
                        .param("limit", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].eventType").value("CREATED"))
                .andExpect(jsonPath("$.items[1].eventType").value("PROCESSING"))
                .andExpect(jsonPath("$.items[2].eventType").value("SUCCEEDED"));

        mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value((int) jobId))
                .andExpect(jsonPath("$.generationTaskId").value((int) taskId))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));
        assertThat(imageGenerationDispatcher.dispatchTask(taskId)).isFalse();
        assertThat(recordingImageProviderClient.callCount(model.modelCode())).isEqualTo(1);
        assertAccount(actor, "75.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(2);
        Integer taskCount = jdbcTemplate.queryForObject(
                "select count(*) from rh_image_generation_task where owner_user_id = ?",
                Integer.class,
                actor.userId());
        assertThat(taskCount).isEqualTo(1);

        String conflictingBody = jobBody(
                "STORYBOARD_SCRIPT",
                "IMAGE",
                model.modelCode(),
                "A different lighthouse prompt",
                "1024x1024",
                null,
                null,
                clientRequestId);
        expectError(
                post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(conflictingBody),
                409,
                "STUDIO_GENERATION_IDEMPOTENCY_CONFLICT");
        Integer taskCountAfterConflict = jdbcTemplate.queryForObject(
                "select count(*) from rh_image_generation_task where owner_user_id = ?",
                Integer.class,
                actor.userId());
        assertThat(taskCountAfterConflict).isEqualTo(1);
    }

    @Test
    void imageGenerationJobFailureIsReflectedAfterTaskRefund() throws Exception {
        TestActor actor = createActor("studio-image-failure");
        fundAccount(actor, "40.0000");
        ModelDefinition model = createModel("IMAGE", FAILING_IMAGE_PROTOCOL, "10.0000", true, true);
        long workId = createWork(actor.caller(), "Failing image work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");
        String body = jobBody(
                "STORYBOARD_SCRIPT",
                "IMAGE",
                model.modelCode(),
                "A failed prompt",
                "1024x1024",
                null,
                null,
                "image-fail-" + uniqueSuffix());
        MvcResult created = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.billingStatus").value("DELEGATED"))
                .andReturn();
        long jobId = readLong(created.getResponse().getContentAsString(), "$.id");
        long taskId = readLong(created.getResponse().getContentAsString(), "$.generationTaskId");
        assertAccount(actor, "30.0000", "10.0000");

        assertThat(imageGenerationDispatcher.dispatchTask(taskId)).isTrue();
        assertThat(failingImageProviderClient.callCount(model.modelCode())).isEqualTo(1);
        mockMvc.perform(get("/api/v1/image-generations/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"));
        mockMvc.perform(get(JOB_BASE + "/" + jobId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("DELEGATED"))
                .andExpect(jsonPath("$.errorCode").value("TEST_STUDIO_IMAGE_FAILED"))
                .andExpect(jsonPath("$.errorMessage").value("Test studio image provider failed."))
                .andExpect(jsonPath("$.resultAssetId").doesNotExist())
                .andExpect(jsonPath("$.resultJson").doesNotExist())
                .andExpect(jsonPath("$.completedAt").isNotEmpty());
        assertAccount(actor, "40.0000", "0.0000");
        String ledgerBody = ledgerBody(actor);
        assertThat(jsonInt(ledgerBody, "$.total")).isEqualTo(2);
        assertThat((String) JsonPath.read(ledgerBody, "$.items[0].changeType")).isEqualTo("REFUND");
        assertThat((String) JsonPath.read(ledgerBody, "$.items[0].bizType")).isEqualTo("IMAGE_GENERATION");
        assertThat(countLedgerEntries(actor, "STUDIO_GENERATION")).isZero();

        mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value((int) jobId))
                .andExpect(jsonPath("$.status").value("FAILED"));
        assertThat(imageGenerationDispatcher.dispatchTask(taskId)).isFalse();
        eventPublisher.publishEvent(
                new ImageGenerationFailedEvent(taskId, actor.userId(), "REPLAYED_FAILURE", "Replayed", Instant.now()));
        mockMvc.perform(get(JOB_BASE + "/" + jobId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errorCode").value("TEST_STUDIO_IMAGE_FAILED"))
                .andExpect(jsonPath("$.status").value("FAILED"));
        assertThat(failingImageProviderClient.callCount(model.modelCode())).isEqualTo(1);
        assertAccount(actor, "40.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(2);
    }

    @Test
    void mediaArtifactTypesWithoutConfiguredModelsAndInvalidRequestsAreRejected() throws Exception {
        TestActor actor = createActor("studio-media-model-required");
        fundAccount(actor, "50.0000");
        long workId = createWork(actor.caller(), "Media model required work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");
        String missingModelBody = null;
        for (String artifactType : List.of("AUDIO", "COMPOSITE")) {
            String body = jobBody(
                    "DUBBING",
                    artifactType,
                    "unavailable-" + artifactType.toLowerCase() + "-" + uniqueSuffix(),
                    "Generate an artifact",
                    "1024x1024",
                    null,
                    null,
                    "missing-model-" + uniqueSuffix());
            if (missingModelBody == null) {
                missingModelBody = body;
            }
            expectError(
                    post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                            .with(actor.caller())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body),
                    404,
                    "MODEL_NOT_FOUND");
        }
        assertAccount(actor, "50.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isZero();
        assertThat(countLedgerEntries(actor, "STUDIO_GENERATION")).isZero();
        assertThat(countStudioJobs(actor)).isZero();

        expectError(
                post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(missingModelBody),
                404,
                "MODEL_NOT_FOUND");
        expectError(
                post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody("DUBBING", "UNKNOWN", "some-model", "Input", null, null, null, "invalid-type-" + uniqueSuffix())),
                400,
                "INVALID_STUDIO_ARTIFACT_TYPE");
        expectError(
                post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody("FINISHED", "COMPOSITE", "some-model", "Input", null, null, null, "invalid-stage-" + uniqueSuffix())),
                400,
                "INVALID_STUDIO_STAGE");
        expectError(
                post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody("DUBBING", "COMPOSITE", "some-model", "   ", null, null, null, "blank-input-" + uniqueSuffix())),
                400,
                "VALIDATION_FAILED");
        expectError(
                post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody("DUBBING", "COMPOSITE", "some-model", "Input", null, 123L, null, "target-" + uniqueSuffix())),
                400,
                "INVALID_GENERATION_TARGET");
        assertThat(countStudioJobs(actor)).isZero();
        assertAccount(actor, "50.0000", "0.0000");
    }

    @Test
    void videoGenerationUsesMediaProviderAndSettlesOrRefunds() throws Exception {
        TestActor actor = createActor("studio-video-generator");
        fundAccount(actor, "50.0000");
        ModelDefinition model = createModel("VIDEO", MEDIA_PROTOCOL, "5.0000", true, true);
        long workId = createWork(actor.caller(), "Video work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");
        String successBody = jobBody(
                "STORYBOARD_VIDEO",
                "VIDEO",
                model.modelCode(),
                "Storyboard the opening",
                "1920x1080",
                null,
                null,
                "video-" + uniqueSuffix());
        MvcResult created = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(successBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                .andExpect(jsonPath("$.resultText").value("Video plan: Storyboard the opening"))
                .andExpect(jsonPath("$.errorCode").doesNotExist())
                .andExpect(jsonPath("$.completedAt").isNotEmpty())
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long jobId = readLong(createdBody, "$.id");
        String resultJson = JsonPath.read(createdBody, "$.resultJson");
        assertThat((String) JsonPath.read(resultJson, "$.url")).isEqualTo(SUCCESS_VIDEO_URL);
        assertThat((String) JsonPath.read(resultJson, "$.artifactType")).isEqualTo("VIDEO");
        List<RecordedMediaCall> calls = recordingMediaProviderClient.callsFor(model.modelCode());
        assertThat(calls).hasSize(1);
        RecordedMediaCall call = calls.getFirst();
        assertThat(call.transactionActive()).isFalse();
        assertThat(call.jobStateAtCall()).isEqualTo("PROCESSING/FROZEN");
        MediaProviderRequest request = call.request();
        assertThat(request.providerCode()).startsWith("provider-");
        assertThat(request.baseUrl()).isEqualTo("http://provider.invalid");
        assertThat(request.apiKey()).isNull();
        assertThat(request.modelCode()).isEqualTo(model.modelCode());
        assertThat(request.capability()).isEqualTo("VIDEO");
        assertThat(request.prompt()).isEqualTo("Storyboard the opening");
        assertThat(request.size()).isEqualTo("1920x1080");
        assertAccount(actor, "45.0000", "0.0000");
        String ledgerAfterSuccess = ledgerBody(actor);
        assertThat(jsonInt(ledgerAfterSuccess, "$.total")).isEqualTo(2);
        assertThat((String) JsonPath.read(ledgerAfterSuccess, "$.items[0].changeType")).isEqualTo("SETTLE");
        assertThat((String) JsonPath.read(ledgerAfterSuccess, "$.items[0].bizType")).isEqualTo("STUDIO_GENERATION");
        assertThat(((Number) JsonPath.read(ledgerAfterSuccess, "$.items[0].bizId")).longValue()).isEqualTo(jobId);

        String failureBody = jobBody(
                "STORYBOARD_VIDEO",
                "VIDEO",
                model.modelCode(),
                "FAIL this video",
                "1920x1080",
                null,
                null,
                "video-fail-" + uniqueSuffix());
        MvcResult failed = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(failureBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.errorCode").value("TEST_STUDIO_MEDIA_FAILED"))
                .andExpect(jsonPath("$.errorMessage").value("Test studio media provider failed."))
                .andReturn();
        long failedJobId = readLong(failed.getResponse().getContentAsString(), "$.id");
        assertThat(recordingMediaProviderClient.callsFor(model.modelCode())).hasSize(2);
        assertAccount(actor, "45.0000", "0.0000");
        String ledgerAfterFailure = ledgerBody(actor);
        assertThat(jsonInt(ledgerAfterFailure, "$.total")).isEqualTo(4);
        assertThat((String) JsonPath.read(ledgerAfterFailure, "$.items[0].changeType")).isEqualTo("REFUND");
        assertThat((String) JsonPath.read(ledgerAfterFailure, "$.items[0].bizType")).isEqualTo("STUDIO_GENERATION");
        assertThat(((Number) JsonPath.read(ledgerAfterFailure, "$.items[0].bizId")).longValue())
                .isEqualTo(failedJobId);

        expectError(
                post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody("STORYBOARD_VIDEO", "VIDEO", "missing-video-" + uniqueSuffix(), "Input", "1920x1080", null, null, "video-missing-" + uniqueSuffix())),
                404,
                "MODEL_NOT_FOUND");
        assertThat(countStudioJobs(actor)).isEqualTo(2);
    }

    @Test
    void generationJobListIsPaginatedAndScopedToEpisode() throws Exception {
        TestActor actor = createActor("studio-job-list");
        ModelDefinition model = createModel("COMPOSITE", MEDIA_PROTOCOL, "0.0000", true, true);
        long workId = createWork(actor.caller(), "List work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode one\"}");
        long otherEpisodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode two\"}");
        long emptyEpisodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode three\"}");
        long firstJobId = 0;
        long secondJobId = 0;
        long thirdJobId = 0;
        for (int index = 0; index < 3; index++) {
            MvcResult created = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                            .with(actor.caller())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(jobBody(
                                    "DUBBING",
                                    "COMPOSITE",
                                    model.modelCode(),
                                    "Input " + index,
                                    null,
                                    null,
                                    null,
                                    "list-" + uniqueSuffix())))
                    .andExpect(status().isCreated())
                    .andReturn();
            long jobId = readLong(created.getResponse().getContentAsString(), "$.id");
            if (index == 0) {
                firstJobId = jobId;
            } else if (index == 1) {
                secondJobId = jobId;
            } else {
                thirdJobId = jobId;
            }
        }
        mockMvc.perform(post(EPISODE_BASE + "/" + otherEpisodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody(
                                "DUBBING", "COMPOSITE", model.modelCode(), "Other input", null, null, null,
                                "list-other-" + uniqueSuffix())))
                .andExpect(status().isCreated());

        String listUrl = EPISODE_BASE + "/" + episodeId + "/generation-jobs";
        mockMvc.perform(get(listUrl).with(actor.caller()).param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value((int) thirdJobId))
                .andExpect(jsonPath("$.items[1].id").value((int) secondJobId))
                .andExpect(jsonPath("$.items[0].ownerUserId").doesNotExist());
        mockMvc.perform(get(listUrl).with(actor.caller()).param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) firstJobId));
        mockMvc.perform(get(listUrl).with(actor.caller()).param("page", "5").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.total").value(3));
        mockMvc.perform(get(listUrl).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.total").value(3));
        expectError(
                get(listUrl).with(actor.caller()).param("page", "-1"), 400, "INVALID_PAGE");
        expectError(
                get(listUrl).with(actor.caller()).param("size", "0"), 400, "INVALID_PAGE_SIZE");
        expectError(
                get(listUrl).with(actor.caller()).param("size", "101"), 400, "INVALID_PAGE_SIZE");
        mockMvc.perform(get(EPISODE_BASE + "/" + otherEpisodeId + "/generation-jobs").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get(EPISODE_BASE + "/" + emptyEpisodeId + "/generation-jobs").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void workUpdateAndEpisodeMutationsHonorOptionalExpectedVersion() throws Exception {
        TestActor actor = createActor("studio-version");
        long workId = createWork(actor.caller(), "Versioned work");
        String workUrl = WORK_BASE + "/" + workId;

        mockMvc.perform(put(workUrl).with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workBody("Versioned work one", 1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Versioned work one"))
                .andExpect(jsonPath("$.version").value(2));
        expectError(
                put(workUrl).with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workBody("Stale update", 1L)),
                409,
                "STUDIO_WORK_VERSION_CONFLICT");
        mockMvc.perform(get(workUrl).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Versioned work one"))
                .andExpect(jsonPath("$.version").value(2));
        mockMvc.perform(put(workUrl).with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Legacy update\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Legacy update"))
                .andExpect(jsonPath("$.version").value(3));

        MvcResult firstEpisode = mockMvc.perform(post(workUrl + "/episodes")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Episode one\",\"expectedWorkVersion\":3}"))
                .andExpect(status().isCreated())
                .andReturn();
        long firstEpisodeId = readLong(firstEpisode.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(get(workUrl).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(4))
                .andExpect(jsonPath("$.episodes.length()").value(1));
        expectError(
                post(workUrl + "/episodes")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Stale episode\",\"expectedWorkVersion\":3}"),
                409,
                "STUDIO_WORK_VERSION_CONFLICT");
        mockMvc.perform(get(workUrl).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(4))
                .andExpect(jsonPath("$.episodes.length()").value(1));
        mockMvc.perform(post(workUrl + "/episodes")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Legacy episode\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(get(workUrl).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(5))
                .andExpect(jsonPath("$.episodes.length()").value(2));

        String advanceUrl = EPISODE_BASE + "/" + firstEpisodeId + "/advance";
        expectError(
                post(advanceUrl)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stage\":\"STORY_SCRIPT\",\"expectedWorkVersion\":4}"),
                409,
                "STUDIO_WORK_VERSION_CONFLICT");
        mockMvc.perform(get(EPISODE_BASE + "/" + firstEpisodeId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentStep").value("GLOBAL_SETTING"))
                .andExpect(jsonPath("$.version").value(1));
        mockMvc.perform(post(advanceUrl)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stage\":\"STORY_SCRIPT\",\"expectedWorkVersion\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentStep").value("STORY_SCRIPT"))
                .andExpect(jsonPath("$.version").value(2));
        mockMvc.perform(get(workUrl).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(6));
        mockMvc.perform(post(advanceUrl)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stage\":\"PREVIEW\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentStep").value("PREVIEW"));
        mockMvc.perform(get(workUrl).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(7));
        mockMvc.perform(put(workUrl).with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(workBody("Final version", 7L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Final version"))
                .andExpect(jsonPath("$.version").value(8));
    }

    private TestActor createActor(String prefix) throws Exception {
        String subject = prefix + "-" + UUID.randomUUID();
        JwtRequestPostProcessor caller = auth(
                subject, "studio:read", "studio:write", "billing:read", "generation:read", "generation:submit");
        MvcResult me = mockMvc.perform(get("/api/v1/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        long userId = readLong(me.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(get("/api/v1/billing/account").with(caller)).andExpect(status().isOk());
        return new TestActor(subject, userId, caller);
    }

    private TestActor adminActor() throws Exception {
        JwtRequestPostProcessor caller = auth(
                "admin-subject", "studio:read", "studio:write", "billing:read", "generation:read");
        MvcResult me = mockMvc.perform(get("/api/v1/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        return new TestActor("admin-subject", readLong(me.getResponse().getContentAsString(), "$.id"), caller);
    }

    private void fundAccount(TestActor actor, String amount) {
        int updated = jdbcTemplate.update(
                "update rh_billing_account set available_balance = ?, frozen_balance = 0 where user_id = ?",
                new BigDecimal(amount),
                actor.userId());
        assertThat(updated).isEqualTo(1);
    }

    private void assertAccount(TestActor actor, String available, String frozen) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/billing/account").with(actor.caller()))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        assertThat(readDecimal(body, "$.availableBalance")).isEqualByComparingTo(available);
        assertThat(readDecimal(body, "$.frozenBalance")).isEqualByComparingTo(frozen);
    }

    private String ledgerBody(TestActor actor) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/billing/ledger")
                        .with(actor.caller())
                        .param("page", "0")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andReturn();
        return result.getResponse().getContentAsString();
    }

    private int countStudioJobs(TestActor actor) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from rh_studio_generation_job where owner_user_id = ?",
                Integer.class,
                actor.userId());
        assertThat(count).isNotNull();
        return count;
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

    private long createWork(JwtRequestPostProcessor caller, String title) throws Exception {
        MvcResult result = mockMvc.perform(post(WORK_BASE)
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("title", title))))
                .andExpect(status().isCreated())
                .andReturn();
        return readLong(result.getResponse().getContentAsString(), "$.id");
    }

    private long createEpisode(JwtRequestPostProcessor caller, long workId, String body) throws Exception {
        MvcResult result = mockMvc.perform(post(WORK_BASE + "/" + workId + "/episodes")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return readLong(result.getResponse().getContentAsString(), "$.id");
    }

    private ModelDefinition createModel(
            String capability, String protocol, String unitCost, boolean modelEnabled, boolean providerEnabled) {
        Instant now = Instant.now();
        String suffix = UUID.randomUUID().toString().replace("-", "");
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix,
                "Test provider",
                protocol,
                "http://provider.invalid",
                null,
                providerEnabled,
                now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "studio-model-" + suffix,
                "Test studio model",
                capability,
                new BigDecimal(unitCost),
                modelEnabled,
                now));
        return new ModelDefinition(model.getModelCode());
    }

    private String jobBody(
            String stage,
            String artifactType,
            String modelCode,
            String input,
            String size,
            Long workspaceId,
            String nodeId,
            String clientRequestId) throws Exception {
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

    private String workBody(String title, Long expectedVersion) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        if (expectedVersion != null) {
            body.put("expectedVersion", expectedVersion);
        }
        return objectMapper.writeValueAsString(body);
    }

    private void expectError(
            MockHttpServletRequestBuilder request, int expectedStatus, String expectedCode)
            throws Exception {
        mockMvc.perform(request)
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.code").value(expectedCode))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors").isArray());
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

    private record TestActor(String subject, long userId, JwtRequestPostProcessor caller) {
    }

    private record ModelDefinition(String modelCode) {
    }

    private record RecordedTextCall(TextProviderRequest request, boolean transactionActive, String jobStateAtCall) {
    }

    private record RecordedMediaCall(
            MediaProviderRequest request, boolean transactionActive, String jobStateAtCall) {
    }

    @TestConfiguration
    static class TestProviderConfiguration {
        @Bean
        RecordingTextProviderClient recordingStudioTextProviderClient(JdbcTemplate jdbcTemplate) {
            return new RecordingTextProviderClient(jdbcTemplate);
        }

        @Bean
        FailingTextProviderClient failingStudioTextProviderClient() {
            return new FailingTextProviderClient();
        }

        @Bean
        ExplodingTextProviderClient explodingStudioTextProviderClient() {
            return new ExplodingTextProviderClient();
        }

        @Bean
        RecordingImageProviderClient recordingStudioImageProviderClient() {
            return new RecordingImageProviderClient();
        }

        @Bean
        FailingImageProviderClient failingStudioImageProviderClient() {
            return new FailingImageProviderClient();
        }

        @Bean
        RecordingMediaProviderClient recordingStudioMediaProviderClient(JdbcTemplate jdbcTemplate) {
            return new RecordingMediaProviderClient(jdbcTemplate);
        }
    }

    static final class RecordingTextProviderClient implements TextProviderClient {
        private final JdbcTemplate jdbcTemplate;
        private final List<RecordedTextCall> calls = new CopyOnWriteArrayList<>();

        RecordingTextProviderClient(JdbcTemplate jdbcTemplate) {
            this.jdbcTemplate = jdbcTemplate;
        }

        @Override
        public String protocol() {
            return TEXT_PROTOCOL;
        }

        @Override
        public TextProviderResult complete(TextProviderRequest request) {
            String jobState = jdbcTemplate.queryForObject(
                    "select concat(status, '/', billing_status) from rh_studio_generation_job "
                            + "where model_code = ? order by id desc limit 1",
                    String.class,
                    request.modelCode());
            calls.add(new RecordedTextCall(
                    request, TransactionSynchronizationManager.isActualTransactionActive(), jobState));
            return new TextProviderResult("Echo " + request.messages().getLast().content());
        }

        List<RecordedTextCall> callsFor(String modelCode) {
            return calls.stream()
                    .filter(call -> call.request().modelCode().equals(modelCode))
                    .toList();
        }
    }

    static final class FailingTextProviderClient implements TextProviderClient {
        private final List<String> calledModels = new CopyOnWriteArrayList<>();

        @Override
        public String protocol() {
            return FAILING_TEXT_PROTOCOL;
        }

        @Override
        public TextProviderResult complete(TextProviderRequest request) {
            calledModels.add(request.modelCode());
            throw new TextProviderException("TEST_STUDIO_TEXT_FAILED", "Test studio text provider failed.");
        }

        int callCount(String modelCode) {
            return (int) calledModels.stream().filter(modelCode::equals).count();
        }
    }

    static final class ExplodingTextProviderClient implements TextProviderClient {
        private final List<String> calledModels = new CopyOnWriteArrayList<>();

        @Override
        public String protocol() {
            return EXPLODING_TEXT_PROTOCOL;
        }

        @Override
        public TextProviderResult complete(TextProviderRequest request) {
            calledModels.add(request.modelCode());
            throw new IllegalStateException("secret provider detail");
        }

        int callCount(String modelCode) {
            return (int) calledModels.stream().filter(modelCode::equals).count();
        }
    }

    static final class RecordingImageProviderClient implements ImageProviderClient {
        private final List<String> calledModels = new CopyOnWriteArrayList<>();

        @Override
        public String protocol() {
            return IMAGE_PROTOCOL;
        }

        @Override
        public ImageProviderResult generate(ImageProviderRequest request) {
            calledModels.add(request.modelCode());
            return new ImageProviderResult(SUCCESS_IMAGE_URL);
        }

        int callCount(String modelCode) {
            return (int) calledModels.stream().filter(modelCode::equals).count();
        }
    }

    static final class FailingImageProviderClient implements ImageProviderClient {
        private final List<String> calledModels = new CopyOnWriteArrayList<>();

        @Override
        public String protocol() {
            return FAILING_IMAGE_PROTOCOL;
        }

        @Override
        public ImageProviderResult generate(ImageProviderRequest request) {
            calledModels.add(request.modelCode());
            throw new ImageProviderException("TEST_STUDIO_IMAGE_FAILED", "Test studio image provider failed.");
        }

        int callCount(String modelCode) {
            return (int) calledModels.stream().filter(modelCode::equals).count();
        }
    }

    static final class RecordingMediaProviderClient implements MediaProviderClient {
        private final JdbcTemplate jdbcTemplate;
        private final List<RecordedMediaCall> calls = new CopyOnWriteArrayList<>();

        RecordingMediaProviderClient(JdbcTemplate jdbcTemplate) {
            this.jdbcTemplate = jdbcTemplate;
        }

        @Override
        public String protocol() {
            return MEDIA_PROTOCOL;
        }

        @Override
        public MediaProviderResult generate(MediaProviderRequest request) {
            String jobState = jdbcTemplate.queryForObject(
                    "select concat(status, '/', billing_status) from rh_studio_generation_job "
                            + "where model_code = ? order by id desc limit 1",
                    String.class,
                    request.modelCode());
            calls.add(new RecordedMediaCall(
                    request, TransactionSynchronizationManager.isActualTransactionActive(), jobState));
            if (request.prompt().contains("FAIL")) {
                throw new MediaProviderException(
                        "TEST_STUDIO_MEDIA_FAILED", "Test studio media provider failed.");
            }
            return new MediaProviderResult(
                    SUCCESS_VIDEO_URL, "Video plan: " + request.prompt(), Map.of());
        }

        List<RecordedMediaCall> callsFor(String modelCode) {
            return calls.stream()
                    .filter(call -> call.request().modelCode().equals(modelCode))
                    .toList();
        }
    }
}
