package com.righthand.server;

import static com.righthand.server.TestJwt.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.communal.event.ImageGenerationCompletedEvent;
import com.righthand.communal.event.ImageGenerationFailedEvent;
import com.righthand.generation.service.ImageGenerationDispatcher;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.provider.core.image.ImageProviderClient;
import com.righthand.provider.core.image.ImageProviderException;
import com.righthand.provider.core.image.ImageProviderRequest;
import com.righthand.provider.core.image.ImageProviderResult;
import com.righthand.provider.core.text.TextProviderClient;
import com.righthand.provider.core.text.TextProviderException;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import com.righthand.studio.service.StudioGenerationJobCommand;
import com.righthand.studio.service.StudioGenerationJobEventBroker;
import com.righthand.studio.service.StudioGenerationJobView;
import com.righthand.studio.service.StudioGenerationService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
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
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(StudioGenerationLifecycleIntegrationTest.TestProviderConfiguration.class)
class StudioGenerationLifecycleIntegrationTest {
    private static final String WORK_BASE = "/api/v1/studio/works";
    private static final String EPISODE_BASE = "/api/v1/studio/episodes";
    private static final String JOB_BASE = "/api/v1/studio/generation-jobs";
    private static final String IMAGE_BASE = "/api/v1/image-generations";
    private static final String TEXT_PROTOCOL = "test-lifecycle-text";
    private static final String IMAGE_PROTOCOL = "test-lifecycle-image";
    private static final String IMAGE_URL = "https://cdn.example.test/lifecycle.png";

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
    private StudioGenerationService studioGenerationService;

    @Autowired
    private StudioGenerationJobEventBroker eventBroker;

    @Autowired
    private LifecycleTextProviderClient lifecycleTextProviderClient;

    @Autowired
    private LifecycleImageProviderClient lifecycleImageProviderClient;

    @Test
    void textSuccessWritesStageDocumentAndRecordsAppliedRevision() throws Exception {
        TestActor actor = createActor("lifecycle-text-success");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "25.0000", true, true);
        long workId = createWork(actor.caller(), "Lifecycle text work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");
        String firstBody = jobBody(
                "STORY_SCRIPT", "TEXT", model.modelCode(), "Write scene", null, null, null,
                "lifecycle-text-" + uniqueSuffix());

        MvcResult first = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                .andExpect(jsonPath("$.attemptNumber").value(1))
                .andExpect(jsonPath("$.appliedStageRevision").value(1))
                .andReturn();
        String firstResponse = first.getResponse().getContentAsString();
        long firstJobId = readLong(firstResponse, "$.id");
        String firstResultJson = JsonPath.read(firstResponse, "$.resultJson");
        assertThat(firstResultJson).isEqualTo("{\"text\":\"Echo Write scene\"}");

        mockMvc.perform(get(EPISODE_BASE + "/" + episodeId + "/stages/STORY_SCRIPT").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.contentJson").value(firstResultJson));
        assertThat(jdbcTemplate.queryForObject(
                        "select applied_stage_revision from rh_studio_generation_job where id = ?",
                        Long.class,
                        firstJobId))
                .isEqualTo(1L);
        assertThat(jdbcTemplate.queryForObject(
                        "select attempt_number from rh_studio_generation_job where id = ?",
                        Integer.class,
                        firstJobId))
                .isEqualTo(1);
        mockMvc.perform(get(EPISODE_BASE + "/" + episodeId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.stages.length()").value(1))
                .andExpect(jsonPath("$.stages[0].stage").value("STORY_SCRIPT"))
                .andExpect(jsonPath("$.stages[0].revision").value(1));
        mockMvc.perform(get(WORK_BASE + "/" + workId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(3));
        assertThat(jobEventTypes(firstJobId)).containsExactly("CREATED", "PROCESSING", "SUCCEEDED");
        assertThat(jobEventSeqs(firstJobId)).containsExactly(1L, 2L, 3L);

        MvcResult second = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody(
                                "STORY_SCRIPT", "TEXT", model.modelCode(), "Second scene", null, null, null,
                                "lifecycle-text-second-" + uniqueSuffix())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.appliedStageRevision").value(2))
                .andReturn();
        String secondResultJson = JsonPath.read(
                second.getResponse().getContentAsString(), "$.resultJson");
        mockMvc.perform(get(EPISODE_BASE + "/" + episodeId + "/stages/STORY_SCRIPT").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(2))
                .andExpect(jsonPath("$.contentJson").value(secondResultJson));

        mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value((int) firstJobId))
                .andExpect(jsonPath("$.appliedStageRevision").value(1));
        mockMvc.perform(get(EPISODE_BASE + "/" + episodeId + "/stages/STORY_SCRIPT").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(2));

        mockMvc.perform(put(EPISODE_BASE + "/" + episodeId + "/stages/STORY_SCRIPT")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "contentJson", "{\"manual\":true}",
                                "expectedRevision", 2L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(3))
                .andExpect(jsonPath("$.contentJson").value("{\"manual\":true}"));

        MvcResult third = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody(
                                "STORY_SCRIPT", "TEXT", model.modelCode(), "Third scene", null, null, null,
                                "lifecycle-text-third-" + uniqueSuffix())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.appliedStageRevision").value(4))
                .andReturn();
        long thirdJobId = readLong(third.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(get(EPISODE_BASE + "/" + episodeId + "/stages/STORY_SCRIPT").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(4))
                .andExpect(jsonPath("$.contentJson").value(
                        (String) JsonPath.read(third.getResponse().getContentAsString(), "$.resultJson")));
        assertThat(jdbcTemplate.queryForObject(
                        "select applied_stage_revision from rh_studio_generation_job where id = ?",
                        Long.class,
                        thirdJobId))
                .isEqualTo(4L);
        mockMvc.perform(get(WORK_BASE + "/" + workId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(6));
        assertAccount(actor, "25.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(6);
    }

    @Test
    void failedGenerationDoesNotWriteStageDocument() throws Exception {
        TestActor actor = createActor("lifecycle-text-failure");
        fundAccount(actor, "40.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "10.0000", true, true);
        long workId = createWork(actor.caller(), "Lifecycle failing text work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");

        MvcResult created = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody(
                                "STORY_SCRIPT", "TEXT", model.modelCode(), "always-fail scene", null, null, null,
                                "lifecycle-fail-" + uniqueSuffix())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.attemptNumber").value(1))
                .andExpect(jsonPath("$.appliedStageRevision").doesNotExist())
                .andExpect(jsonPath("$.errorCode").value("LIFECYCLE_TEXT_FAILED"))
                .andReturn();
        long jobId = readLong(created.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(get(EPISODE_BASE + "/" + episodeId + "/stages/STORY_SCRIPT").with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STUDIO_STAGE_NOT_FOUND"));
        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from rh_studio_stage_document where episode_id = ?",
                        Integer.class,
                        episodeId))
                .isZero();
        assertThat(jdbcTemplate.queryForObject(
                        "select applied_stage_revision from rh_studio_generation_job where id = ?",
                        Long.class,
                        jobId))
                .isNull();
        assertAccount(actor, "40.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(2);
        assertThat(jobEventTypes(jobId)).containsExactly("CREATED", "PROCESSING", "FAILED");
    }

    @Test
    void imageCompletionWritesStageDocumentAndRecordsJobEvents() throws Exception {
        TestActor actor = createActor("lifecycle-image-success");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("IMAGE", IMAGE_PROTOCOL, "25.0000", true, true);
        long workId = createWork(actor.caller(), "Lifecycle image work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");

        MvcResult created = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody(
                                "STORYBOARD_SCRIPT", "IMAGE", model.modelCode(), "A lighthouse", "1024x1024",
                                null, null, "lifecycle-image-" + uniqueSuffix())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.billingStatus").value("DELEGATED"))
                .andExpect(jsonPath("$.attemptNumber").value(1))
                .andExpect(jsonPath("$.appliedStageRevision").doesNotExist())
                .andExpect(jsonPath("$.generationTaskId").isNumber())
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long jobId = readLong(createdBody, "$.id");
        long taskId = readLong(createdBody, "$.generationTaskId");
        assertThat(jobEventTypes(jobId)).containsExactly("CREATED");
        assertThat(jobEventStatuses(jobId)).containsExactly("PENDING");

        assertThat(imageGenerationDispatcher.dispatchTask(taskId)).isTrue();
        MvcResult completed = mockMvc.perform(get(JOB_BASE + "/" + jobId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("DELEGATED"))
                .andExpect(jsonPath("$.attemptNumber").value(1))
                .andExpect(jsonPath("$.appliedStageRevision").value(1))
                .andExpect(jsonPath("$.resultAssetId").isNumber())
                .andReturn();
        String completedBody = completed.getResponse().getContentAsString();
        String resultJson = JsonPath.read(completedBody, "$.resultJson");
        assertThat((String) JsonPath.read(resultJson, "$.imageUrl")).isEqualTo(IMAGE_URL);

        mockMvc.perform(get(EPISODE_BASE + "/" + episodeId + "/stages/STORYBOARD_SCRIPT").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.contentJson").value(resultJson));
        assertThat(jdbcTemplate.queryForObject(
                        "select applied_stage_revision from rh_studio_generation_job where id = ?",
                        Long.class,
                        jobId))
                .isEqualTo(1L);
        assertThat(jobEventTypes(jobId)).containsExactly("CREATED", "SUCCEEDED");
        assertThat(jobEventSeqs(jobId)).containsExactly(1L, 2L);
        assertThat(jobEventStatuses(jobId)).containsExactly("PENDING", "SUCCEEDED");
        assertAccount(actor, "75.0000", "0.0000");
        assertThat(countLedgerEntries(actor, "STUDIO_GENERATION")).isZero();
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(2);

        eventPublisher.publishEvent(new ImageGenerationCompletedEvent(
                taskId,
                actor.userId(),
                null,
                null,
                readLong(completedBody, "$.resultAssetId"),
                IMAGE_URL));
        mockMvc.perform(get(EPISODE_BASE + "/" + episodeId + "/stages/STORYBOARD_SCRIPT").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.contentJson").value(resultJson));
        assertThat(jdbcTemplate.queryForObject(
                        "select applied_stage_revision from rh_studio_generation_job where id = ?",
                        Long.class,
                        jobId))
                .isEqualTo(1L);
        assertThat(jobEventTypes(jobId)).containsExactly("CREATED", "SUCCEEDED");
    }

    @Test
    void sseReplaysCommittedJobEventsFromCursorAndClosesOnTerminal() throws Exception {
        TestActor actor = createActor("lifecycle-sse-replay");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("IMAGE", IMAGE_PROTOCOL, "25.0000", true, true);
        long workId = createWork(actor.caller(), "Lifecycle sse work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");
        long jobId = readLong(
                mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                                .with(actor.caller())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(jobBody(
                                        "STORYBOARD_SCRIPT", "IMAGE", model.modelCode(), "SSE lighthouse",
                                        "1024x1024", null, null, "lifecycle-sse-" + uniqueSuffix())))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.id");
        long taskId = jdbcTemplate.queryForObject(
                "select generation_task_id from rh_studio_generation_job where id = ?",
                Long.class,
                jobId);
        assertThat(imageGenerationDispatcher.dispatchTask(taskId)).isTrue();

        MvcResult full = openStream(jobId, actor.caller(), "0", null);
        List<SseFrame> frames = awaitJobFrames(full, 2);
        assertThat(frames).extracting(SseFrame::event).containsExactly("job", "job");
        assertThat(frames).extracting(SseFrame::id).containsExactly("1", "2");
        assertThat((String) JsonPath.read(frames.get(0).data(), "$.eventType")).isEqualTo("CREATED");
        assertThat((String) JsonPath.read(frames.get(0).data(), "$.jobStatus")).isEqualTo("PENDING");
        assertThat((String) JsonPath.read(frames.get(1).data(), "$.eventType")).isEqualTo("SUCCEEDED");
        assertThat((String) JsonPath.read(frames.get(1).data(), "$.jobStatus")).isEqualTo("SUCCEEDED");
        assertThat(readLong(frames.get(1).data(), "$.seq")).isEqualTo(2L);
        assertThat(readLong(frames.get(1).data(), "$.job.id")).isEqualTo(jobId);
        assertThat(readLong(frames.get(1).data(), "$.job.appliedStageRevision")).isEqualTo(1L);
        assertThat((String) JsonPath.read(frames.get(1).data(), "$.job.status")).isEqualTo("SUCCEEDED");
        assertThat(frames.get(1).data()).doesNotContain("ownerUserId").doesNotContain("billingTraceId");
        awaitStreamClosed(jobId);

        List<SseFrame> afterFirst = awaitJobFrames(openStream(jobId, actor.caller(), "1", null), 1);
        assertThat(afterFirst.getFirst().id()).isEqualTo("2");
        List<SseFrame> fromHeader = awaitJobFrames(openStream(jobId, actor.caller(), "0", "1"), 1);
        assertThat(fromHeader.getFirst().id()).isEqualTo("2");
        awaitStreamClosed(jobId);

        MvcResult beyond = openStream(jobId, actor.caller(), "2", null);
        awaitStreamClosed(jobId);
        assertThat(sseFrames(beyond)).isEmpty();
        MvcResult farBeyond = openStream(jobId, actor.caller(), "99", null);
        awaitStreamClosed(jobId);
        assertThat(sseFrames(farBeyond)).isEmpty();
    }

    @Test
    void ssePreflightEnforcesPermissionsOwnershipAndCursorValidation() throws Exception {
        TestActor owner = createActor("lifecycle-sse-owner");
        fundAccount(owner, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "10.0000", true, true);
        long workId = createWork(owner.caller(), "Lifecycle sse access work");
        long episodeId = createEpisode(owner.caller(), workId, "{\"title\":\"Episode\"}");
        MvcResult created = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody(
                                "STORY_SCRIPT", "TEXT", model.modelCode(), "Access", null, null, null,
                                "lifecycle-sse-access-" + uniqueSuffix())))
                .andExpect(status().isCreated())
                .andReturn();
        long jobId = readLong(created.getResponse().getContentAsString(), "$.id");
        String streamPath = JOB_BASE + "/" + jobId + "/events/stream";
        TestActor foreign = createActor("lifecycle-sse-foreign");
        JwtRequestPostProcessor writerOnly = auth("lifecycle-sse-writer-" + uniqueSuffix(), "studio:write");

        mockMvc.perform(get(streamPath).accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(streamPath)
                        .with(writerOnly)
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(streamPath)
                        .with(foreign.caller())
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("STUDIO_GENERATION_JOB_ACCESS_DENIED"));
        mockMvc.perform(get(streamPath).with(owner.caller()).param("afterSeq", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_AFTER_SEQ"));
        mockMvc.perform(get(streamPath).with(owner.caller()).header("Last-Event-ID", "invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LAST_EVENT_ID"));
        mockMvc.perform(get(streamPath).with(owner.caller()).header("Last-Event-ID", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LAST_EVENT_ID"));
        mockMvc.perform(get(streamPath)
                        .with(owner.caller())
                        .param("afterSeq", "0")
                        .header("Last-Event-ID", "invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LAST_EVENT_ID"));
        mockMvc.perform(get(JOB_BASE + "/999999999/events/stream")
                        .with(owner.caller())
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STUDIO_GENERATION_JOB_NOT_FOUND"));
        assertThat(eventBroker.subscriberCount(jobId)).isZero();

        TestActor admin = adminActor();
        MvcResult adminStream = openStream(jobId, admin.caller(), "0", null);
        List<SseFrame> adminFrames = awaitJobFrames(adminStream, 3);
        assertThat(adminFrames).extracting(SseFrame::id).containsExactly("1", "2", "3");
        awaitStreamClosed(jobId);
    }

    @Test
    void sseFollowsLiveJobEventsUntilTerminal() throws Exception {
        TestActor actor = createActor("lifecycle-sse-live");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("IMAGE", IMAGE_PROTOCOL, "25.0000", true, true);
        long workId = createWork(actor.caller(), "Lifecycle live work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");
        MvcResult created = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody(
                                "STORYBOARD_SCRIPT", "IMAGE", model.modelCode(), "Live lighthouse",
                                "1024x1024", null, null, "lifecycle-live-" + uniqueSuffix())))
                .andExpect(status().isCreated())
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long jobId = readLong(createdBody, "$.id");
        long taskId = readLong(createdBody, "$.generationTaskId");

        MvcResult stream = openStream(jobId, actor.caller(), "0", null);
        try {
            List<SseFrame> replayed = awaitJobFrames(stream, 1);
            assertThat(replayed.getFirst().id()).isEqualTo("1");
            assertThat((String) JsonPath.read(replayed.getFirst().data(), "$.jobStatus")).isEqualTo("PENDING");
            assertThat(eventBroker.subscriberCount(jobId)).isEqualTo(1);
            assertThat(imageGenerationDispatcher.dispatchTask(taskId)).isTrue();
            List<SseFrame> frames = awaitJobFrames(stream, 2);
            assertThat(frames).extracting(SseFrame::id).containsExactly("1", "2");
            assertThat((String) JsonPath.read(frames.get(1).data(), "$.eventType")).isEqualTo("SUCCEEDED");
            assertThat((String) JsonPath.read(frames.get(1).data(), "$.jobStatus")).isEqualTo("SUCCEEDED");
            awaitStreamClosed(jobId);
        } finally {
            completeAsync(stream);
        }
    }

    @Test
    void cancelInFlightTextJobRefundsOnceIgnoresLateResultAndAllowsRetry() throws Exception {
        TestActor actor = createActor("lifecycle-text-cancel");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "25.0000", true, true);
        long workId = createWork(actor.caller(), "Lifecycle cancel text work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");
        String clientRequestId = "lifecycle-cancel-" + uniqueSuffix();
        lifecycleTextProviderClient.armBlock();
        LocalPrincipal principal = principal(actor, "studio:read", "studio:write");
        ExecutorService executor = Executors.newSingleThreadExecutor();
        Future<StudioGenerationJobView> submitFuture = executor.submit(() -> studioGenerationService.submitJob(
                episodeId,
                new StudioGenerationJobCommand(
                        "STORY_SCRIPT", "TEXT", model.modelCode(), "block cancel scene",
                        null, null, null, clientRequestId),
                principal));
        try {
            assertThat(lifecycleTextProviderClient.awaitBlockStarted()).isTrue();
            long jobId = jdbcTemplate.queryForObject(
                    "select id from rh_studio_generation_job where client_request_id = ?",
                    Long.class,
                    clientRequestId);
            assertThat(jdbcTemplate.queryForObject(
                            "select concat(status, '/', billing_status) from rh_studio_generation_job where id = ?",
                            String.class,
                            jobId))
                    .isEqualTo("PROCESSING/FROZEN");
            String traceBeforeCancel = billingTraceId(jobId);

            mockMvc.perform(post(JOB_BASE + "/" + jobId + "/cancel").with(actor.caller()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"))
                    .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                    .andExpect(jsonPath("$.attemptNumber").value(1))
                    .andExpect(jsonPath("$.appliedStageRevision").doesNotExist())
                    .andExpect(jsonPath("$.errorCode").value("STUDIO_GENERATION_CANCELLED"))
                    .andExpect(jsonPath("$.resultText").doesNotExist())
                    .andExpect(jsonPath("$.completedAt").isNotEmpty());
            assertAccount(actor, "100.0000", "0.0000");
            String ledgerAfterCancel = ledgerBody(actor);
            assertThat(jsonInt(ledgerAfterCancel, "$.total")).isEqualTo(2);
            assertThat((String) JsonPath.read(ledgerAfterCancel, "$.items[0].changeType")).isEqualTo("REFUND");
            assertThat((String) JsonPath.read(ledgerAfterCancel, "$.items[1].changeType")).isEqualTo("FREEZE");
            assertThat(jobEventTypes(jobId)).containsExactly("CREATED", "PROCESSING", "CANCELLED");

            lifecycleTextProviderClient.releaseBlock();
            StudioGenerationJobView lateView = submitFuture.get(20, TimeUnit.SECONDS);
            assertThat(lateView.id()).isEqualTo(jobId);
            assertThat(lateView.status()).isEqualTo("CANCELLED");
            assertThat(lateView.resultText()).isNull();
            assertThat(lateView.resultJson()).isNull();
            assertThat(lateView.appliedStageRevision()).isNull();

            mockMvc.perform(get(JOB_BASE + "/" + jobId).with(actor.caller()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"))
                    .andExpect(jsonPath("$.resultText").doesNotExist())
                    .andExpect(jsonPath("$.resultJson").doesNotExist());
            mockMvc.perform(get(EPISODE_BASE + "/" + episodeId + "/stages/STORY_SCRIPT").with(actor.caller()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("STUDIO_STAGE_NOT_FOUND"));
            assertAccount(actor, "100.0000", "0.0000");
            assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(2);
            assertThat(jobEventTypes(jobId)).containsExactly("CREATED", "PROCESSING", "CANCELLED");

            mockMvc.perform(post(JOB_BASE + "/" + jobId + "/cancel").with(actor.caller()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"))
                    .andExpect(jsonPath("$.errorCode").value("STUDIO_GENERATION_CANCELLED"));
            assertAccount(actor, "100.0000", "0.0000");
            assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(2);
            assertThat(jobEventTypes(jobId)).containsExactly("CREATED", "PROCESSING", "CANCELLED");

            mockMvc.perform(post(JOB_BASE + "/" + jobId + "/retry").with(actor.caller()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                    .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                    .andExpect(jsonPath("$.attemptNumber").value(2))
                    .andExpect(jsonPath("$.appliedStageRevision").value(1))
                    .andExpect(jsonPath("$.resultText").value("Blocked block cancel scene"));
            assertThat(billingTraceId(jobId)).isNotEqualTo(traceBeforeCancel);
            assertAccount(actor, "75.0000", "0.0000");
            assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(4);
            assertThat(jobEventTypes(jobId)).containsExactly(
                    "CREATED", "PROCESSING", "CANCELLED", "RETRY", "PROCESSING", "SUCCEEDED");
            assertThat(jobEventSeqs(jobId)).containsExactly(1L, 2L, 3L, 4L, 5L, 6L);
            mockMvc.perform(get(EPISODE_BASE + "/" + episodeId + "/stages/STORY_SCRIPT").with(actor.caller()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.revision").value(1))
                    .andExpect(jsonPath("$.contentJson").value("{\"text\":\"Blocked block cancel scene\"}"));
            assertThat(lifecycleTextProviderClient.callCount(model.modelCode())).isEqualTo(2);
            mockMvc.perform(post(JOB_BASE + "/" + jobId + "/retry").with(actor.caller()))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("STUDIO_GENERATION_JOB_NOT_RETRYABLE"));
        } finally {
            lifecycleTextProviderClient.releaseBlock();
            executor.shutdownNow();
        }
    }

    @Test
    void cancelTerminalJobIsIdempotentAndAuthoritiesAreEnforced() throws Exception {
        TestActor actor = createActor("lifecycle-terminal-cancel");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "25.0000", true, true);
        long workId = createWork(actor.caller(), "Lifecycle terminal cancel work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");
        long jobId = readLong(
                mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                                .with(actor.caller())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(jobBody(
                                        "STORY_SCRIPT", "TEXT", model.modelCode(), "Done", null, null, null,
                                        "lifecycle-terminal-" + uniqueSuffix())))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.id");
        assertThat(jobEventTypes(jobId)).hasSize(3);
        TestActor foreign = createActor("lifecycle-terminal-foreign");
        TestActor admin = adminActor();
        JwtRequestPostProcessor readerOnly = auth("lifecycle-terminal-reader-" + uniqueSuffix(), "studio:read");

        mockMvc.perform(post(JOB_BASE + "/" + jobId + "/cancel").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                .andExpect(jsonPath("$.appliedStageRevision").value(1));
        mockMvc.perform(post(JOB_BASE + "/" + jobId + "/cancel").with(admin.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));
        assertAccount(actor, "75.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(2);
        assertThat(jobEventTypes(jobId)).containsExactly("CREATED", "PROCESSING", "SUCCEEDED");

        mockMvc.perform(post(JOB_BASE + "/" + jobId + "/cancel").with(foreign.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("STUDIO_GENERATION_JOB_ACCESS_DENIED"));
        mockMvc.perform(post(JOB_BASE + "/" + jobId + "/cancel").with(readerOnly))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(post(JOB_BASE + "/" + jobId + "/retry").with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STUDIO_GENERATION_JOB_NOT_RETRYABLE"));
        mockMvc.perform(post(JOB_BASE + "/" + jobId + "/retry").with(foreign.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("STUDIO_GENERATION_JOB_ACCESS_DENIED"));
        mockMvc.perform(post(JOB_BASE + "/" + jobId + "/retry").with(readerOnly))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(post(JOB_BASE + "/999999999/cancel").with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STUDIO_GENERATION_JOB_NOT_FOUND"));
        mockMvc.perform(post(JOB_BASE + "/999999999/retry").with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STUDIO_GENERATION_JOB_NOT_FOUND"));
        assertAccount(actor, "75.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(2);
        assertThat(jobEventTypes(jobId)).containsExactly("CREATED", "PROCESSING", "SUCCEEDED");
    }

    @Test
    void cancelPendingImageJobCancelsTaskRefundsAndIgnoresLateEvents() throws Exception {
        TestActor actor = createActor("lifecycle-image-cancel");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("IMAGE", IMAGE_PROTOCOL, "25.0000", true, true);
        long workId = createWork(actor.caller(), "Lifecycle image cancel work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");
        MvcResult created = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody(
                                "STORYBOARD_SCRIPT", "IMAGE", model.modelCode(), "Cancel lighthouse",
                                "1024x1024", null, null, "lifecycle-image-cancel-" + uniqueSuffix())))
                .andExpect(status().isCreated())
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long jobId = readLong(createdBody, "$.id");
        long taskId = readLong(createdBody, "$.generationTaskId");
        assertAccount(actor, "75.0000", "25.0000");

        mockMvc.perform(post(JOB_BASE + "/" + jobId + "/cancel").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.billingStatus").value("DELEGATED"))
                .andExpect(jsonPath("$.attemptNumber").value(1))
                .andExpect(jsonPath("$.appliedStageRevision").doesNotExist())
                .andExpect(jsonPath("$.errorCode").value("STUDIO_GENERATION_CANCELLED"))
                .andExpect(jsonPath("$.generationTaskId").value((int) taskId))
                .andExpect(jsonPath("$.resultAssetId").doesNotExist());
        mockMvc.perform(get(IMAGE_BASE + "/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.attemptCount").value(0))
                .andExpect(jsonPath("$.errorCode").value("GENERATION_CANCELLED"));
        assertAccount(actor, "100.0000", "0.0000");
        String ledger = ledgerBody(actor);
        assertThat(jsonInt(ledger, "$.total")).isEqualTo(2);
        assertThat((String) JsonPath.read(ledger, "$.items[0].changeType")).isEqualTo("REFUND");
        assertThat((String) JsonPath.read(ledger, "$.items[0].bizType")).isEqualTo("IMAGE_GENERATION");
        assertThat(((Number) JsonPath.read(ledger, "$.items[0].bizId")).longValue()).isEqualTo(taskId);
        assertThat((String) JsonPath.read(ledger, "$.items[1].changeType")).isEqualTo("FREEZE");
        assertThat(countLedgerEntries(actor, "STUDIO_GENERATION")).isZero();
        assertThat(imageTaskEventTypes(taskId)).containsExactly("CREATED", "CANCELLED");
        assertThat(jobEventTypes(jobId)).containsExactly("CREATED", "CANCELLED");
        assertThat(imageGenerationDispatcher.dispatchTask(taskId)).isFalse();
        assertThat(lifecycleImageProviderClient.callCount(model.modelCode())).isZero();

        eventPublisher.publishEvent(new ImageGenerationCompletedEvent(
                taskId, actor.userId(), null, null, 424242L, "https://cdn.example.test/late.png"));
        eventPublisher.publishEvent(new ImageGenerationFailedEvent(
                taskId, actor.userId(), "LATE_FAILURE", "Late failure", Instant.now()));
        mockMvc.perform(get(JOB_BASE + "/" + jobId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.errorCode").value("STUDIO_GENERATION_CANCELLED"))
                .andExpect(jsonPath("$.resultAssetId").doesNotExist())
                .andExpect(jsonPath("$.appliedStageRevision").doesNotExist());
        mockMvc.perform(get(EPISODE_BASE + "/" + episodeId + "/stages/STORYBOARD_SCRIPT").with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STUDIO_STAGE_NOT_FOUND"));
        assertAccount(actor, "100.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(2);
        assertThat(jobEventTypes(jobId)).containsExactly("CREATED", "CANCELLED");

        mockMvc.perform(post(JOB_BASE + "/" + jobId + "/cancel").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(2);
        assertThat(jobEventTypes(jobId)).containsExactly("CREATED", "CANCELLED");
    }

    @Test
    void imageCancelEndpointSynchronizesStudioJobAndAdminCanCancel() throws Exception {
        TestActor actor = createActor("lifecycle-image-endpoint");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("IMAGE", IMAGE_PROTOCOL, "25.0000", true, true);
        long workId = createWork(actor.caller(), "Lifecycle image endpoint work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");
        MvcResult first = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody(
                                "STORYBOARD_SCRIPT", "IMAGE", model.modelCode(), "Endpoint cancel",
                                "1024x1024", null, null, "lifecycle-image-endpoint-" + uniqueSuffix())))
                .andExpect(status().isCreated())
                .andReturn();
        String firstBody = first.getResponse().getContentAsString();
        long jobId = readLong(firstBody, "$.id");
        long taskId = readLong(firstBody, "$.generationTaskId");
        TestActor foreign = createActor("lifecycle-image-foreign");
        JwtRequestPostProcessor readOnly =
                auth("lifecycle-image-reader-" + uniqueSuffix(), "generation:read");

        mockMvc.perform(post(IMAGE_BASE + "/" + taskId + "/cancel").with(foreign.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GENERATION_ACCESS_DENIED"));
        mockMvc.perform(post(IMAGE_BASE + "/" + taskId + "/cancel").with(readOnly))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(IMAGE_BASE + "/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
        assertAccount(actor, "75.0000", "25.0000");

        mockMvc.perform(post(IMAGE_BASE + "/" + taskId + "/cancel").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"));
        mockMvc.perform(get(JOB_BASE + "/" + jobId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.billingStatus").value("DELEGATED"))
                .andExpect(jsonPath("$.errorCode").value("STUDIO_GENERATION_CANCELLED"));
        assertAccount(actor, "100.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(2);
        assertThat(jobEventTypes(jobId)).containsExactly("CREATED", "CANCELLED");

        MvcResult second = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody(
                                "STORYBOARD_SCRIPT", "IMAGE", model.modelCode(), "Admin cancel",
                                "1024x1024", null, null, "lifecycle-image-admin-" + uniqueSuffix())))
                .andExpect(status().isCreated())
                .andReturn();
        String secondBody = second.getResponse().getContentAsString();
        long adminJobId = readLong(secondBody, "$.id");
        long adminTaskId = readLong(secondBody, "$.generationTaskId");
        TestActor admin = adminActor();
        mockMvc.perform(post(JOB_BASE + "/" + adminJobId + "/cancel").with(admin.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.errorCode").value("STUDIO_GENERATION_CANCELLED"));
        mockMvc.perform(get(IMAGE_BASE + "/" + adminTaskId).with(admin.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"));
        assertAccount(actor, "100.0000", "0.0000");
        assertThat(jobEventTypes(adminJobId)).containsExactly("CREATED", "CANCELLED");
        mockMvc.perform(post(JOB_BASE + "/" + adminJobId + "/cancel").with(admin.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertThat(jobEventTypes(adminJobId)).containsExactly("CREATED", "CANCELLED");
    }

    @Test
    void cancelSucceededImageJobIsIdempotentAndKeepsSettledTask() throws Exception {
        TestActor actor = createActor("lifecycle-image-terminal");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("IMAGE", IMAGE_PROTOCOL, "25.0000", true, true);
        long workId = createWork(actor.caller(), "Lifecycle image terminal work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");
        MvcResult created = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody(
                                "STORYBOARD_SCRIPT", "IMAGE", model.modelCode(), "Settled lighthouse",
                                "1024x1024", null, null, "lifecycle-image-settled-" + uniqueSuffix())))
                .andExpect(status().isCreated())
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long jobId = readLong(createdBody, "$.id");
        long taskId = readLong(createdBody, "$.generationTaskId");
        assertThat(imageGenerationDispatcher.dispatchTask(taskId)).isTrue();
        assertAccount(actor, "75.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(2);

        mockMvc.perform(post(JOB_BASE + "/" + jobId + "/cancel").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("DELEGATED"))
                .andExpect(jsonPath("$.appliedStageRevision").value(1));
        mockMvc.perform(get(IMAGE_BASE + "/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"));
        mockMvc.perform(get(EPISODE_BASE + "/" + episodeId + "/stages/STORYBOARD_SCRIPT").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(1));
        assertAccount(actor, "75.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(2);
        assertThat(jobEventTypes(jobId)).containsExactly("CREATED", "SUCCEEDED");
    }

    @Test
    void retryFailedTextJobSettlesNewAttemptAndRejectsRepeatedRetry() throws Exception {
        TestActor actor = createActor("lifecycle-text-retry");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "25.0000", true, true);
        long workId = createWork(actor.caller(), "Lifecycle retry text work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");
        MvcResult created = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody(
                                "STORY_SCRIPT", "TEXT", model.modelCode(), "flaky retry text",
                                null, null, null, "lifecycle-retry-" + uniqueSuffix())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.attemptNumber").value(1))
                .andExpect(jsonPath("$.appliedStageRevision").doesNotExist())
                .andReturn();
        long jobId = readLong(created.getResponse().getContentAsString(), "$.id");
        String firstTraceId = billingTraceId(jobId);
        assertThat(lifecycleTextProviderClient.callCount(model.modelCode())).isEqualTo(1);
        assertAccount(actor, "100.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(2);
        assertThat(jobEventTypes(jobId)).containsExactly("CREATED", "PROCESSING", "FAILED");

        mockMvc.perform(post(JOB_BASE + "/" + jobId + "/cancel").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"));
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(2);
        assertThat(jobEventTypes(jobId)).containsExactly("CREATED", "PROCESSING", "FAILED");

        TestActor admin = adminActor();
        mockMvc.perform(post(JOB_BASE + "/" + jobId + "/retry").with(admin.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                .andExpect(jsonPath("$.attemptNumber").value(2))
                .andExpect(jsonPath("$.appliedStageRevision").value(1))
                .andExpect(jsonPath("$.resultText").value("Echo flaky retry text"))
                .andExpect(jsonPath("$.errorCode").doesNotExist());
        String secondTraceId = billingTraceId(jobId);
        assertThat(secondTraceId).isNotEqualTo(firstTraceId);
        assertAccount(actor, "75.0000", "0.0000");
        String ledger = ledgerBody(actor);
        assertThat(jsonInt(ledger, "$.total")).isEqualTo(4);
        assertThat((String) JsonPath.read(ledger, "$.items[0].changeType")).isEqualTo("SETTLE");
        assertThat((String) JsonPath.read(ledger, "$.items[0].bizType")).isEqualTo("STUDIO_GENERATION");
        assertThat(((Number) JsonPath.read(ledger, "$.items[0].bizId")).longValue()).isEqualTo(jobId);
        assertThat((String) JsonPath.read(ledger, "$.items[1].changeType")).isEqualTo("FREEZE");
        assertThat((String) JsonPath.read(ledger, "$.items[2].changeType")).isEqualTo("REFUND");
        assertThat((String) JsonPath.read(ledger, "$.items[3].changeType")).isEqualTo("FREEZE");
        assertThat(jobEventTypes(jobId)).containsExactly(
                "CREATED", "PROCESSING", "FAILED", "RETRY", "PROCESSING", "SUCCEEDED");
        assertThat(jobEventSeqs(jobId)).containsExactly(1L, 2L, 3L, 4L, 5L, 6L);
        mockMvc.perform(get(EPISODE_BASE + "/" + episodeId + "/stages/STORY_SCRIPT").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.contentJson").value("{\"text\":\"Echo flaky retry text\"}"));
        assertThat(lifecycleTextProviderClient.callCount(model.modelCode())).isEqualTo(2);

        mockMvc.perform(post(JOB_BASE + "/" + jobId + "/retry").with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STUDIO_GENERATION_JOB_NOT_RETRYABLE"));
        assertThat(lifecycleTextProviderClient.callCount(model.modelCode())).isEqualTo(2);
        assertAccount(actor, "75.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(4);
        assertThat(jobEventTypes(jobId)).containsExactly(
                "CREATED", "PROCESSING", "FAILED", "RETRY", "PROCESSING", "SUCCEEDED");
    }

    @Test
    void retryFailedTextJobRefundsAgainWhenRetryFails() throws Exception {
        TestActor actor = createActor("lifecycle-text-retry-failure");
        fundAccount(actor, "40.0000");
        ModelDefinition model = createModel("TEXT", TEXT_PROTOCOL, "10.0000", true, true);
        long workId = createWork(actor.caller(), "Lifecycle retry failure work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");
        long jobId = readLong(
                mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                                .with(actor.caller())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(jobBody(
                                        "STORY_SCRIPT", "TEXT", model.modelCode(), "always-fail text",
                                        null, null, null, "lifecycle-retry-failure-" + uniqueSuffix())))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("FAILED"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.id");
        String firstTraceId = billingTraceId(jobId);
        assertAccount(actor, "40.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(2);

        mockMvc.perform(post(JOB_BASE + "/" + jobId + "/retry").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.attemptNumber").value(2))
                .andExpect(jsonPath("$.appliedStageRevision").doesNotExist())
                .andExpect(jsonPath("$.errorCode").value("LIFECYCLE_TEXT_FAILED"));
        assertThat(billingTraceId(jobId)).isNotEqualTo(firstTraceId);
        assertAccount(actor, "40.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(4);
        assertThat(jobEventTypes(jobId)).containsExactly(
                "CREATED", "PROCESSING", "FAILED", "RETRY", "PROCESSING", "FAILED");
        assertThat(lifecycleTextProviderClient.callCount(model.modelCode())).isEqualTo(2);
        mockMvc.perform(get(EPISODE_BASE + "/" + episodeId + "/stages/STORY_SCRIPT").with(actor.caller()))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(JOB_BASE + "/" + jobId + "/retry").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attemptNumber").value(3))
                .andExpect(jsonPath("$.status").value("FAILED"));
        assertAccount(actor, "40.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(6);
    }

    @Test
    void retryFailedImageJobCreatesNewTaskAndWritesStageAfterCompletion() throws Exception {
        TestActor actor = createActor("lifecycle-image-retry");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("IMAGE", IMAGE_PROTOCOL, "25.0000", true, true);
        long workId = createWork(actor.caller(), "Lifecycle retry image work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");
        MvcResult created = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody(
                                "STORYBOARD_SCRIPT", "IMAGE", model.modelCode(), "fail-once lighthouse",
                                "1024x1024", null, null, "lifecycle-image-retry-" + uniqueSuffix())))
                .andExpect(status().isCreated())
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long jobId = readLong(createdBody, "$.id");
        long firstTaskId = readLong(createdBody, "$.generationTaskId");
        String firstTraceId = billingTraceId(jobId);
        assertThat(imageGenerationDispatcher.dispatchTask(firstTaskId)).isTrue();
        mockMvc.perform(get(JOB_BASE + "/" + jobId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("DELEGATED"))
                .andExpect(jsonPath("$.attemptNumber").value(1))
                .andExpect(jsonPath("$.errorCode").value("TEST_LIFECYCLE_IMAGE_FAILED"))
                .andExpect(jsonPath("$.appliedStageRevision").doesNotExist());
        assertAccount(actor, "100.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(2);
        assertThat(jobEventTypes(jobId)).containsExactly("CREATED", "FAILED");

        mockMvc.perform(post(JOB_BASE + "/" + jobId + "/cancel").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorCode").value("TEST_LIFECYCLE_IMAGE_FAILED"));
        assertThat(jobEventTypes(jobId)).containsExactly("CREATED", "FAILED");

        MvcResult retried = mockMvc.perform(post(JOB_BASE + "/" + jobId + "/retry").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.billingStatus").value("DELEGATED"))
                .andExpect(jsonPath("$.attemptNumber").value(2))
                .andExpect(jsonPath("$.appliedStageRevision").doesNotExist())
                .andExpect(jsonPath("$.resultAssetId").doesNotExist())
                .andExpect(jsonPath("$.errorCode").doesNotExist())
                .andReturn();
        long secondTaskId = readLong(retried.getResponse().getContentAsString(), "$.generationTaskId");
        assertThat(secondTaskId).isNotEqualTo(firstTaskId);
        assertThat(billingTraceId(jobId)).isNotEqualTo(firstTraceId);
        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from rh_studio_generation_job where generation_task_id = ?",
                        Integer.class,
                        firstTaskId))
                .isZero();
        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from rh_studio_generation_job where generation_task_id = ?",
                        Integer.class,
                        secondTaskId))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                        "select idempotency_key from rh_image_generation_task where id = ?",
                        String.class,
                        secondTaskId))
                .isEqualTo("studio-generation-job-" + jobId + "-attempt-2");
        assertThat(jdbcTemplate.queryForObject(
                        "select idempotency_key from rh_image_generation_task where id = ?",
                        String.class,
                        firstTaskId))
                .isEqualTo("studio-generation-job-" + jobId);
        mockMvc.perform(get(IMAGE_BASE + "/" + firstTaskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));
        mockMvc.perform(get(IMAGE_BASE + "/" + secondTaskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.billingStatus").value("FROZEN"));
        assertThat(jobEventTypes(jobId)).containsExactly("CREATED", "FAILED", "RETRY");
        assertAccount(actor, "75.0000", "25.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(3);
        assertThat(countLedgerEntries(actor, "STUDIO_GENERATION")).isZero();

        assertThat(imageGenerationDispatcher.dispatchTask(secondTaskId)).isTrue();
        MvcResult completed = mockMvc.perform(get(JOB_BASE + "/" + jobId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("DELEGATED"))
                .andExpect(jsonPath("$.attemptNumber").value(2))
                .andExpect(jsonPath("$.appliedStageRevision").value(1))
                .andExpect(jsonPath("$.generationTaskId").value((int) secondTaskId))
                .andExpect(jsonPath("$.resultAssetId").isNumber())
                .andReturn();
        String resultJson = JsonPath.read(
                completed.getResponse().getContentAsString(), "$.resultJson");
        mockMvc.perform(get(EPISODE_BASE + "/" + episodeId + "/stages/STORYBOARD_SCRIPT").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.contentJson").value(resultJson));
        assertThat(jobEventTypes(jobId)).containsExactly("CREATED", "FAILED", "RETRY", "SUCCEEDED");
        assertThat(jobEventStatuses(jobId)).containsExactly("PENDING", "FAILED", "PENDING", "SUCCEEDED");
        assertThat(lifecycleImageProviderClient.callCount(model.modelCode())).isEqualTo(2);
        assertAccount(actor, "75.0000", "0.0000");
        String ledger = ledgerBody(actor);
        assertThat(jsonInt(ledger, "$.total")).isEqualTo(4);
        assertThat((String) JsonPath.read(ledger, "$.items[0].changeType")).isEqualTo("SETTLE");
        assertThat(((Number) JsonPath.read(ledger, "$.items[0].bizId")).longValue()).isEqualTo(secondTaskId);
        assertThat((String) JsonPath.read(ledger, "$.items[1].changeType")).isEqualTo("FREEZE");
        assertThat(((Number) JsonPath.read(ledger, "$.items[1].bizId")).longValue()).isEqualTo(secondTaskId);
        assertThat((String) JsonPath.read(ledger, "$.items[2].changeType")).isEqualTo("REFUND");
        assertThat(((Number) JsonPath.read(ledger, "$.items[2].bizId")).longValue()).isEqualTo(firstTaskId);
        assertThat((String) JsonPath.read(ledger, "$.items[3].changeType")).isEqualTo("FREEZE");
        assertThat(((Number) JsonPath.read(ledger, "$.items[3].bizId")).longValue()).isEqualTo(firstTaskId);

        mockMvc.perform(post(JOB_BASE + "/" + jobId + "/retry").with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STUDIO_GENERATION_JOB_NOT_RETRYABLE"));
        assertThat(lifecycleImageProviderClient.callCount(model.modelCode())).isEqualTo(2);
        assertAccount(actor, "75.0000", "0.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(4);
    }

    @Test
    void retryPendingImageJobIsRejectedWithoutChangingTask() throws Exception {
        TestActor actor = createActor("lifecycle-image-retry-pending");
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel("IMAGE", IMAGE_PROTOCOL, "25.0000", true, true);
        long workId = createWork(actor.caller(), "Lifecycle pending retry work");
        long episodeId = createEpisode(actor.caller(), workId, "{\"title\":\"Episode\"}");
        MvcResult created = mockMvc.perform(post(EPISODE_BASE + "/" + episodeId + "/generation-jobs")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jobBody(
                                "STORYBOARD_SCRIPT", "IMAGE", model.modelCode(), "Pending lighthouse",
                                "1024x1024", null, null, "lifecycle-image-pending-" + uniqueSuffix())))
                .andExpect(status().isCreated())
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long jobId = readLong(createdBody, "$.id");
        long taskId = readLong(createdBody, "$.generationTaskId");

        mockMvc.perform(post(JOB_BASE + "/" + jobId + "/retry").with(actor.caller()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STUDIO_GENERATION_JOB_NOT_RETRYABLE"));
        mockMvc.perform(get(JOB_BASE + "/" + jobId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.attemptNumber").value(1))
                .andExpect(jsonPath("$.generationTaskId").value((int) taskId));
        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from rh_image_generation_task where owner_user_id = ?",
                        Integer.class,
                        actor.userId()))
                .isEqualTo(1);
        assertThat(jobEventTypes(jobId)).containsExactly("CREATED");
        assertAccount(actor, "75.0000", "25.0000");
        assertThat(jsonInt(ledgerBody(actor), "$.total")).isEqualTo(1);
    }

    private TestActor createActor(String prefix) throws Exception {
        String subject = prefix + "-" + UUID.randomUUID();
        JwtRequestPostProcessor caller = auth(
                subject,
                "studio:read",
                "studio:write",
                "billing:read",
                "generation:read",
                "generation:submit");
        MvcResult me = mockMvc.perform(get("/api/v1/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        long userId = readLong(me.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(get("/api/v1/billing/account").with(caller)).andExpect(status().isOk());
        return new TestActor(subject, userId, caller);
    }

    private TestActor adminActor() throws Exception {
        JwtRequestPostProcessor caller = auth(
                "admin-subject",
                "studio:read",
                "studio:write",
                "billing:read",
                "generation:read",
                "generation:submit");
        MvcResult me = mockMvc.perform(get("/api/v1/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        return new TestActor("admin-subject", readLong(me.getResponse().getContentAsString(), "$.id"), caller);
    }

    private static LocalPrincipal principal(TestActor actor, String... permissions) {
        return new LocalPrincipal(
                actor.userId(),
                TestJwt.ISSUER,
                actor.subject(),
                actor.subject(),
                null,
                Set.of("USER"),
                Set.of(permissions));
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

    private int countLedgerEntries(TestActor actor, String bizType) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from rh_balance_log where user_id = ? and biz_type = ?",
                Integer.class,
                actor.userId(),
                bizType);
        assertThat(count).isNotNull();
        return count;
    }

    private List<String> jobEventTypes(long jobId) {
        return jdbcTemplate.queryForList(
                "select event_type from rh_studio_generation_job_event where job_id = ? order by seq",
                String.class,
                jobId);
    }

    private List<String> jobEventStatuses(long jobId) {
        return jdbcTemplate.queryForList(
                "select job_status from rh_studio_generation_job_event where job_id = ? order by seq",
                String.class,
                jobId);
    }

    private List<Long> jobEventSeqs(long jobId) {
        return jdbcTemplate.queryForList(
                "select seq from rh_studio_generation_job_event where job_id = ? order by seq",
                Long.class,
                jobId);
    }

    private List<String> imageTaskEventTypes(long taskId) {
        return jdbcTemplate.queryForList(
                "select event_type from rh_generation_task_event where task_id = ? order by seq",
                String.class,
                taskId);
    }

    private String billingTraceId(long jobId) {
        return jdbcTemplate.queryForObject(
                "select billing_trace_id from rh_studio_generation_job where id = ?",
                String.class,
                jobId);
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
                "lifecycle-model-" + suffix,
                "Test lifecycle model",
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

    private MvcResult openStream(
            long jobId, JwtRequestPostProcessor caller, String afterSeq, String lastEventId) throws Exception {
        MockHttpServletRequestBuilder request = get(JOB_BASE + "/" + jobId + "/events/stream")
                .with(caller)
                .accept(MediaType.TEXT_EVENT_STREAM);
        if (afterSeq != null) {
            request.param("afterSeq", afterSeq);
        }
        if (lastEventId != null) {
            request.header("Last-Event-ID", lastEventId);
        }
        return mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andReturn();
    }

    private static void completeAsync(MvcResult result) {
        if (result != null && result.getRequest().isAsyncStarted()) {
            result.getRequest().getAsyncContext().complete();
        }
    }

    private List<SseFrame> awaitJobFrames(MvcResult result, int expectedCount) {
        AtomicReference<List<SseFrame>> captured = new AtomicReference<>();
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            List<SseFrame> frames = sseFrames(result);
            assertThat(frames).hasSize(expectedCount);
            captured.set(frames);
        });
        return captured.get();
    }

    private void awaitStreamClosed(long jobId) {
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertThat(eventBroker.subscriberCount(jobId)).isZero());
    }

    private static List<SseFrame> sseFrames(MvcResult result) {
        String content = new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        List<SseFrame> frames = new ArrayList<>();
        String[] blocks = content.split("\n\n", -1);
        int completeBlocks = content.endsWith("\n\n") ? blocks.length : blocks.length - 1;
        for (int index = 0; index < completeBlocks; index++) {
            String block = blocks[index];
            if (block.isEmpty()) {
                continue;
            }
            String id = null;
            String event = null;
            StringBuilder data = new StringBuilder();
            for (String line : block.split("\n")) {
                if (line.startsWith("id:")) {
                    id = line.substring("id:".length()).trim();
                } else if (line.startsWith("event:")) {
                    event = line.substring("event:".length()).trim();
                } else if (line.startsWith("data:")) {
                    String value = line.substring("data:".length());
                    if (value.startsWith(" ")) {
                        value = value.substring(1);
                    }
                    if (data.length() > 0) {
                        data.append('\n');
                    }
                    data.append(value);
                }
            }
            if (event != null || data.length() > 0) {
                frames.add(new SseFrame(id, event, data.toString()));
            }
        }
        return frames;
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

    private record SseFrame(String id, String event, String data) {
    }

    @TestConfiguration
    static class TestProviderConfiguration {
        @Bean
        LifecycleTextProviderClient lifecycleTextProviderClient() {
            return new LifecycleTextProviderClient();
        }

        @Bean
        LifecycleImageProviderClient lifecycleImageProviderClient() {
            return new LifecycleImageProviderClient();
        }
    }

    static final class LifecycleTextProviderClient implements TextProviderClient {
        private final Map<String, AtomicInteger> callsByModel = new ConcurrentHashMap<>();
        private final AtomicReference<CountDownLatch> blockStarted =
                new AtomicReference<>(new CountDownLatch(1));
        private final AtomicReference<CountDownLatch> blockRelease =
                new AtomicReference<>(new CountDownLatch(1));

        @Override
        public String protocol() {
            return TEXT_PROTOCOL;
        }

        void armBlock() {
            blockStarted.set(new CountDownLatch(1));
            blockRelease.set(new CountDownLatch(1));
        }

        boolean awaitBlockStarted() throws InterruptedException {
            return blockStarted.get().await(10, TimeUnit.SECONDS);
        }

        void releaseBlock() {
            blockRelease.get().countDown();
        }

        int callCount(String modelCode) {
            AtomicInteger count = callsByModel.get(modelCode);
            return count == null ? 0 : count.get();
        }

        @Override
        public TextProviderResult complete(TextProviderRequest request) {
            String input = request.messages().getLast().content();
            int callNumber = callsByModel
                    .computeIfAbsent(request.modelCode(), key -> new AtomicInteger())
                    .incrementAndGet();
            if (input.contains("block")) {
                blockStarted.get().countDown();
                try {
                    if (!blockRelease.get().await(20, TimeUnit.SECONDS)) {
                        throw new TextProviderException(
                                "LIFECYCLE_TEST_TIMEOUT", "Lifecycle provider block timed out.");
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new TextProviderException(
                            "LIFECYCLE_TEST_INTERRUPTED", "Lifecycle provider was interrupted.");
                }
                return new TextProviderResult("Blocked " + input);
            }
            if (input.contains("always-fail")) {
                throw new TextProviderException(
                        "LIFECYCLE_TEXT_FAILED", "Lifecycle text provider failed.");
            }
            if (input.contains("flaky") && callNumber == 1) {
                throw new TextProviderException(
                        "LIFECYCLE_TEXT_FAILED", "Lifecycle text provider failed.");
            }
            return new TextProviderResult("Echo " + input);
        }
    }

    static final class LifecycleImageProviderClient implements ImageProviderClient {
        private final Map<String, AtomicInteger> callsByModel = new ConcurrentHashMap<>();

        @Override
        public String protocol() {
            return IMAGE_PROTOCOL;
        }

        int callCount(String modelCode) {
            AtomicInteger count = callsByModel.get(modelCode);
            return count == null ? 0 : count.get();
        }

        @Override
        public ImageProviderResult generate(ImageProviderRequest request) {
            int callNumber = callsByModel
                    .computeIfAbsent(request.modelCode(), key -> new AtomicInteger())
                    .incrementAndGet();
            if (request.prompt().contains("fail-once") && callNumber == 1) {
                throw new ImageProviderException(
                        "TEST_LIFECYCLE_IMAGE_FAILED", "Test lifecycle image provider failed.");
            }
            return new ImageProviderResult(IMAGE_URL);
        }
    }
}
