package com.righthand.apps;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.apps.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.asset.service.asset.AssetService;
import com.righthand.asset.service.asset.AssetView;
import com.righthand.canvas.service.ApplyOperationCommand;
import com.righthand.canvas.service.CanvasMutation;
import com.righthand.canvas.service.CanvasObjectContent;
import com.righthand.canvas.service.CanvasService;
import com.righthand.canvas.service.MutationAction;
import com.righthand.communal.event.ImageGenerationCompletedEvent;
import com.righthand.generation.service.event.GenerationEventService;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.model.entity.model.AiModelEntity;
import com.righthand.model.repository.model.AiModelRepository;
import com.righthand.model.entity.provider.ModelProviderEntity;
import com.righthand.model.repository.provider.ModelProviderRepository;
import com.righthand.realtime.service.hub.RealtimeChannels;
import com.righthand.realtime.service.hub.RealtimeHub;
import com.righthand.realtime.service.hub.RealtimeSignal;
import com.righthand.realtime.service.hub.RealtimeSubscription;
import com.righthand.support.ApiPaths;
import jakarta.servlet.AsyncEvent;
import jakarta.servlet.AsyncListener;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockAsyncContext;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RealtimeStreamIntegrationTest {
    private static final String PROJECTS = ApiPaths.API_PATH + "/projects";
    private static final String WORKSPACES = ApiPaths.API_PATH + "/workspaces";
    private static final String IMAGE_GENERATIONS = ApiPaths.API_PATH + "/image-generations";
    private static final String[] CANVAS_PERMISSIONS = {
        "project:read", "project:write", "canvas:read", "canvas:write"
    };

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RealtimeHub realtimeHub;

    @Autowired
    private GenerationEventService generationEventService;

    @Autowired
    private CanvasService canvasService;

    @Autowired
    private AssetService assetService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ModelProviderRepository providerRepository;

    @Autowired
    private AiModelRepository modelRepository;

    @Test
    void workspaceStreamReplaysCommittedChangesThenPushesLiveOperations() throws Exception {
        TestActor actor = createActor("stream-workspace", CANVAS_PERMISSIONS);
        Workspace workspace = createProject(actor.caller());
        String firstOperation = applyUpsert(actor.caller(), workspace.workspaceId(), "node-1");
        String channel = RealtimeChannels.workspace(workspace.workspaceId());
        assertThat(realtimeHub.subscriberCount(channel)).isZero();

        MvcResult stream = openStream(streamPath(workspace.workspaceId()), actor.caller(), "0", null);
        try {
            awaitFrames(stream, frames -> {
                assertThat(frames).hasSize(1);
                SseFrame frame = frames.getFirst();
                assertThat(frame.id()).isEqualTo("1");
                assertThat((String) JsonPath.read(frame.data(), "$.operationId")).isEqualTo(firstOperation);
                assertThat(readLong(frame.data(), "$.eventSeq")).isEqualTo(1L);
            });
            assertThat(stream.getResponse().getContentType()).startsWith(MediaType.TEXT_EVENT_STREAM_VALUE);
            assertThat(realtimeHub.subscriberCount(channel)).isEqualTo(1);

            String secondOperation = applyUpsert(actor.caller(), workspace.workspaceId(), "node-2");
            awaitFrames(stream, frames -> {
                assertThat(frames).extracting(SseFrame::id).containsExactly("1", "2");
                SseFrame live = frames.get(1);
                assertThat((String) JsonPath.read(live.data(), "$.operationId")).isEqualTo(secondOperation);
                assertThat(readLong(live.data(), "$.eventSeq")).isEqualTo(2L);
                Map<String, Object> payload = JsonPath.read(live.data(), "$");
                assertThat(payload).containsOnlyKeys(
                        "workspaceId", "revision", "eventSeq", "operationId", "objects");
                Map<String, Object> object = JsonPath.read(live.data(), "$.objects[0]");
                assertThat(object).containsOnlyKeys(
                        "objectId", "objectType", "title", "text", "prompt", "assetId",
                        "x", "y", "width", "height", "version", "deleted");
            });
        } finally {
            completeStream(stream);
        }
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(realtimeHub.subscriberCount(channel)).isZero());
    }

    @Test
    void workspaceStreamResumesFromAfterSeqAndLastEventId() throws Exception {
        TestActor actor = createActor("stream-resume", CANVAS_PERMISSIONS);
        Workspace workspace = createProject(actor.caller());
        applyUpsert(actor.caller(), workspace.workspaceId(), "node-1");
        applyUpsert(actor.caller(), workspace.workspaceId(), "node-2");
        String path = streamPath(workspace.workspaceId());

        MvcResult queryResumed = openStream(path, actor.caller(), "1", null);
        try {
            awaitFrames(queryResumed, frames -> {
                assertThat(frames).extracting(SseFrame::id).containsExactly("2");
                assertThat(readLong(frames.getFirst().data(), "$.eventSeq")).isEqualTo(2L);
            });
        } finally {
            completeStream(queryResumed);
        }

        MvcResult headerResumed = openStream(path, actor.caller(), "0", "1");
        try {
            awaitFrames(headerResumed, frames ->
                    assertThat(frames).extracting(SseFrame::id).containsExactly("2"));
            applyUpsert(actor.caller(), workspace.workspaceId(), "node-3");
            awaitFrames(headerResumed, frames ->
                    assertThat(frames).extracting(SseFrame::id).containsExactly("2", "3"));
        } finally {
            completeStream(headerResumed);
        }

        mockMvc.perform(get(path).with(actor.caller()).header("Last-Event-ID", "invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LAST_EVENT_ID"));
        mockMvc.perform(get(path).with(actor.caller()).header("Last-Event-ID", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LAST_EVENT_ID"));
        mockMvc.perform(get(path).with(actor.caller()).param("afterSeq", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_AFTER_SEQ"));
    }

    @Test
    void generationStreamReplaysEventsThenPushesCommittedAppends() throws Exception {
        TestActor actor = createActor("stream-generation", "generation:submit", "generation:read");
        String modelCode = createZeroCostImageModel();
        long taskId = submitGeneration(actor.caller(), modelCode);
        String channel = RealtimeChannels.imageGeneration(taskId);
        String path = IMAGE_GENERATIONS + "/" + taskId + "/events/stream";
        TransactionTemplate transactions = new TransactionTemplate(transactionManager);

        MvcResult stream = openStream(path, actor.caller(), "0", null);
        try {
            awaitFrames(stream, frames -> {
                assertThat(frames).hasSize(1);
                SseFrame frame = frames.getFirst();
                assertThat(frame.id()).isEqualTo("1");
                assertThat((String) JsonPath.read(frame.data(), "$.eventType")).isEqualTo("CREATED");
                Map<String, Object> payload = JsonPath.read(frame.data(), "$");
                assertThat(payload).containsOnlyKeys("seq", "eventType", "createdAt");
            });
            assertThat(realtimeHub.subscriberCount(channel)).isEqualTo(1);

            transactions.executeWithoutResult(status ->
                    generationEventService.append(taskId, "PROCESSING", Instant.now()));
            awaitFrames(stream, frames -> {
                assertThat(frames).extracting(SseFrame::id).containsExactly("1", "2");
                assertThat((String) JsonPath.read(frames.get(1).data(), "$.eventType"))
                        .isEqualTo("PROCESSING");
            });
        } finally {
            completeStream(stream);
        }
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(realtimeHub.subscriberCount(channel)).isZero());

        MvcResult resumed = openStream(path, actor.caller(), "0", "1");
        try {
            awaitFrames(resumed, frames ->
                    assertThat(frames).extracting(SseFrame::id).containsExactly("2"));
            transactions.executeWithoutResult(status ->
                    generationEventService.append(taskId, "SUCCEEDED", Instant.now()));
            awaitFrames(resumed, frames -> {
                assertThat(frames).extracting(SseFrame::id).containsExactly("2", "3");
                assertThat((String) JsonPath.read(frames.get(1).data(), "$.eventType"))
                        .isEqualTo("SUCCEEDED");
            });
        } finally {
            completeStream(resumed);
        }
    }

    @Test
    void streamEndpointsReuseExistingAuthorizationChecks() throws Exception {
        TestActor owner = createActor(
                "stream-owner", "project:read", "project:write", "canvas:read", "canvas:write",
                "generation:submit", "generation:read");
        Workspace workspace = createProject(owner.caller());
        String modelCode = createZeroCostImageModel();
        long taskId = submitGeneration(owner.caller(), modelCode);
        TestActor foreign = createActor("stream-foreign", "canvas:read", "generation:read");
        TestActor canvasOnly = createActor("stream-canvas-only", "canvas:read");
        TestActor generationOnly = createActor("stream-generation-only", "generation:read");
        String generationPath = IMAGE_GENERATIONS + "/" + taskId + "/events/stream";
        String workspacePath = streamPath(workspace.workspaceId());

        mockMvc.perform(get(generationPath))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(get(workspacePath))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(get(generationPath).with(canvasOnly.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(workspacePath).with(generationOnly.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(generationPath).with(foreign.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GENERATION_ACCESS_DENIED"));
        mockMvc.perform(get(workspacePath).with(foreign.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("WORKSPACE_ACCESS_DENIED"));
        mockMvc.perform(get(IMAGE_GENERATIONS + "/" + Long.MAX_VALUE + "/events/stream")
                        .with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("GENERATION_TASK_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/workspaces/" + Long.MAX_VALUE + "/changes/stream")
                        .with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("WORKSPACE_NOT_FOUND"));
        assertThat(realtimeHub.subscriberCount(RealtimeChannels.workspace(workspace.workspaceId()))).isZero();
        assertThat(realtimeHub.subscriberCount(RealtimeChannels.imageGeneration(taskId))).isZero();
    }

    @Test
    void preflightErrorsStayJsonWhenClientAcceptsEventStream() throws Exception {
        TestActor actor = createActor("stream-sse-error", "generation:read");
        mockMvc.perform(get(IMAGE_GENERATIONS + "/" + Long.MAX_VALUE + "/events/stream")
                        .with(actor.caller())
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("GENERATION_TASK_NOT_FOUND"));
    }

    @Test
    void generationEventsPublishAfterCommitAndSkipRollback() throws Exception {
        TestActor actor = createActor("stream-rollback-generation", "generation:submit", "generation:read");
        String modelCode = createZeroCostImageModel();
        long taskId = submitGeneration(actor.caller(), modelCode);
        String channel = RealtimeChannels.imageGeneration(taskId);
        List<RealtimeSignal> signals = new CopyOnWriteArrayList<>();
        RealtimeSubscription subscription = realtimeHub.subscribe(channel, signals::add);
        TransactionTemplate transactions = new TransactionTemplate(transactionManager);
        try {
            transactions.executeWithoutResult(status -> {
                generationEventService.append(taskId, "ROLLED_BACK", Instant.now());
                status.setRollbackOnly();
            });
            assertThat(signals).isEmpty();
            assertThat(jdbcTemplate.queryForObject(
                    "select count(*) from rh_generation_task_event where task_id = ?", Integer.class, taskId))
                    .isEqualTo(1);

            transactions.executeWithoutResult(status ->
                    generationEventService.append(taskId, "PROCESSING", Instant.now()));
            assertThat(signals).containsExactly(new RealtimeSignal(channel, 2L));
        } finally {
            subscription.close();
        }
        assertThat(realtimeHub.subscriberCount(channel)).isZero();
    }

    @Test
    void canvasOperationAndGenerationResultPublishAfterCommitOnly() throws Exception {
        TestActor actor = createActor("stream-rollback-canvas", CANVAS_PERMISSIONS);
        Workspace workspace = createProject(actor.caller());
        LocalPrincipal principal = new LocalPrincipal(
                actor.userId(), TestAuth.ISSUER, actor.subject(), actor.subject(), "",
                Set.of(), Set.of("canvas:read", "canvas:write"));
        String channel = RealtimeChannels.workspace(workspace.workspaceId());
        List<RealtimeSignal> signals = new CopyOnWriteArrayList<>();
        RealtimeSubscription subscription = realtimeHub.subscribe(channel, signals::add);
        TransactionTemplate transactions = new TransactionTemplate(transactionManager);
        try {
            ApplyOperationCommand rolledBack = upsertCommand("node-1", "Rolled back");
            transactions.executeWithoutResult(status -> {
                canvasService.applyOperation(workspace.workspaceId(), rolledBack, principal);
                status.setRollbackOnly();
            });
            assertThat(signals).isEmpty();
            assertWorkspaceSequence(actor, workspace.workspaceId(), 0, 0);

            ApplyOperationCommand committed = upsertCommand("node-1", "Committed");
            transactions.executeWithoutResult(status ->
                    canvasService.applyOperation(workspace.workspaceId(), committed, principal));
            assertThat(signals).containsExactly(new RealtimeSignal(channel, 1L));

            signals.clear();
            transactions.executeWithoutResult(status ->
                    canvasService.applyOperation(workspace.workspaceId(), committed, principal));
            assertThat(signals).isEmpty();
            assertWorkspaceSequence(actor, workspace.workspaceId(), 1, 1);

            String imageUrl = "https://cdn.example.test/stream-result.png";
            AssetView asset = assetService.registerImageAsset(actor.userId(), imageUrl, 9001L);
            ImageGenerationCompletedEvent event = new ImageGenerationCompletedEvent(
                    9001L, actor.userId(), workspace.workspaceId(), "node-1", asset.id(), imageUrl);
            transactions.executeWithoutResult(status -> {
                canvasService.applyGenerationResult(event);
                status.setRollbackOnly();
            });
            assertThat(signals).isEmpty();
            assertThat(jdbcTemplate.queryForObject(
                    "select asset_id from rh_canvas_object where workspace_id = ? and object_id = ?",
                    Long.class, workspace.workspaceId(), "node-1")).isNull();
            assertWorkspaceSequence(actor, workspace.workspaceId(), 1, 1);

            transactions.executeWithoutResult(status -> canvasService.applyGenerationResult(event));
            assertThat(signals).containsExactly(new RealtimeSignal(channel, 2L));
            assertWorkspaceSequence(actor, workspace.workspaceId(), 2, 2);
            assertThat(jdbcTemplate.queryForObject(
                    "select asset_id from rh_canvas_object where workspace_id = ? and object_id = ?",
                    Long.class, workspace.workspaceId(), "node-1")).isEqualTo(asset.id());
        } finally {
            subscription.close();
        }
        assertThat(realtimeHub.subscriberCount(channel)).isZero();
    }

    @Test
    void streamSubscriptionsAreRemovedOnTimeoutAndError() throws Exception {
        TestActor actor = createActor("stream-cleanup", CANVAS_PERMISSIONS);
        Workspace workspace = createProject(actor.caller());
        applyUpsert(actor.caller(), workspace.workspaceId(), "node-1");
        String channel = RealtimeChannels.workspace(workspace.workspaceId());

        MvcResult timedOut = openStream(streamPath(workspace.workspaceId()), actor.caller(), "0", null);
        try {
            awaitFrames(timedOut, frames -> assertThat(frames).extracting(SseFrame::id).containsExactly("1"));
            assertThat(realtimeHub.subscriberCount(channel)).isEqualTo(1);
            MockAsyncContext asyncContext = (MockAsyncContext) timedOut.getRequest().getAsyncContext();
            for (AsyncListener listener : List.copyOf(asyncContext.getListeners())) {
                listener.onTimeout(new AsyncEvent(asyncContext));
            }
            await().atMost(Duration.ofSeconds(10))
                    .untilAsserted(() -> assertThat(realtimeHub.subscriberCount(channel)).isZero());
        } finally {
            completeStream(timedOut);
        }

        MvcResult failed = openStream(streamPath(workspace.workspaceId()), actor.caller(), "0", null);
        try {
            awaitFrames(failed, frames -> assertThat(frames).extracting(SseFrame::id).containsExactly("1"));
            assertThat(realtimeHub.subscriberCount(channel)).isEqualTo(1);
            MockAsyncContext asyncContext = (MockAsyncContext) failed.getRequest().getAsyncContext();
            for (AsyncListener listener : List.copyOf(asyncContext.getListeners())) {
                listener.onError(new AsyncEvent(asyncContext, new IOException("client disconnected")));
            }
            await().atMost(Duration.ofSeconds(10))
                    .untilAsserted(() -> assertThat(realtimeHub.subscriberCount(channel)).isZero());
        } finally {
            completeStream(failed);
        }
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        String subject = prefix + "-" + UUID.randomUUID();
        RequestPostProcessor caller = auth(subject, permissions);
        MvcResult me = mockMvc.perform(get(ApiPaths.API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        long userId = readLong(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(caller, subject, userId);
    }

    private Workspace createProject(RequestPostProcessor caller) throws Exception {
        MvcResult created = mockMvc.perform(post(PROJECTS)
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Realtime stream project\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String body = created.getResponse().getContentAsString();
        return new Workspace(readLong(body, "$.id"), readLong(body, "$.workspaceId"));
    }

    private String applyUpsert(RequestPostProcessor caller, long workspaceId, String objectId) throws Exception {
        String operationId = "op-" + UUID.randomUUID();
        String body = "{\"operationId\":\"" + operationId + "\",\"mutations\":["
                + "{\"action\":\"UPSERT\",\"objectId\":\"" + objectId + "\","
                + "\"objectType\":\"TEXT\",\"content\":{\"title\":\"Node\","
                + "\"text\":\"hello\",\"x\":10,\"y\":20}}]}";
        mockMvc.perform(post(WORKSPACES + "/" + workspaceId + "/operations")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
        return operationId;
    }

    private String createZeroCostImageModel() {
        Instant now = Instant.now();
        String suffix = UUID.randomUUID().toString().replace("-", "");
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix,
                "Realtime stream provider",
                "stream-image",
                "http://provider.invalid",
                null,
                true,
                now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "model-" + suffix,
                "Realtime stream model",
                "IMAGE",
                new BigDecimal("0.0000"),
                true,
                now));
        return model.getModelCode();
    }

    private long submitGeneration(RequestPostProcessor caller, String modelCode) throws Exception {
        String body = "{\"modelCode\":\"" + modelCode + "\",\"prompt\":\"Realtime stream\","
                + "\"size\":\"1024x1024\",\"idempotencyKey\":\"stream-" + UUID.randomUUID() + "\"}";
        MvcResult created = mockMvc.perform(post(IMAGE_GENERATIONS)
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return readLong(created.getResponse().getContentAsString(), "$.id");
    }

    private static String streamPath(long workspaceId) {
        return WORKSPACES + "/" + workspaceId + "/changes/stream";
    }

    private MvcResult openStream(
            String path, RequestPostProcessor caller, String afterSeq, String lastEventId) throws Exception {
        MockHttpServletRequestBuilder request = get(path)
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

    private static void completeStream(MvcResult result) {
        if (result.getRequest().isAsyncStarted()) {
            result.getRequest().getAsyncContext().complete();
        }
    }

    private static void awaitFrames(MvcResult result, Consumer<List<SseFrame>> assertions) {
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertions.accept(sseFrames(result)));
    }

    private static List<SseFrame> sseFrames(MvcResult result) {
        String content = new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        List<SseFrame> frames = new ArrayList<>();
        for (String block : content.split("\n\n")) {
            if (block.isBlank()) {
                continue;
            }
            String id = null;
            StringBuilder data = new StringBuilder();
            for (String line : block.split("\n")) {
                if (line.startsWith("id:")) {
                    id = line.substring(3);
                } else if (line.startsWith("data:")) {
                    String value = line.substring(5);
                    if (value.startsWith(" ")) {
                        value = value.substring(1);
                    }
                    if (data.length() > 0) {
                        data.append('\n');
                    }
                    data.append(value);
                }
            }
            if (id != null || data.length() > 0) {
                frames.add(new SseFrame(id, data.toString()));
            }
        }
        return frames;
    }

    private void assertWorkspaceSequence(TestActor actor, long workspaceId, long revision, long eventSeq) throws Exception {
        MvcResult result = mockMvc.perform(get(WORKSPACES + "/" + workspaceId).with(actor.caller()))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        assertThat(readLong(body, "$.revision")).isEqualTo(revision);
        assertThat(readLong(body, "$.eventSeq")).isEqualTo(eventSeq);
    }

    private static ApplyOperationCommand upsertCommand(String objectId, String title) {
        return new ApplyOperationCommand("op-" + UUID.randomUUID(), List.of(new CanvasMutation(
                MutationAction.UPSERT,
                objectId,
                "TEXT",
                new CanvasObjectContent(title, "hello", null, null, new BigDecimal("10"),
                        new BigDecimal("20"), null, null))));
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private record TestActor(RequestPostProcessor caller, String subject, long userId) {
    }

    private record Workspace(long id, long workspaceId) {
    }

    private record SseFrame(String id, String data) {
    }
}
