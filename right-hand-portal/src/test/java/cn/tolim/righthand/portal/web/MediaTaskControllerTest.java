package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.media.VoiceProfile;
import cn.tolim.righthand.domain.media.VoiceProfileRepository;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.task.media.MediaTaskSubmissionService;
import cn.tolim.righthand.task.submission.TaskSubmissionService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.hamcrest.Matchers.matchesPattern;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

import cn.tolim.righthand.portal.testing.RecordingTransactionManager;

class MediaTaskControllerTest {

    private static final class EmptyVoiceProfiles implements VoiceProfileRepository {

        @Override
        public void save(VoiceProfile profile) {
        }

        @Override
        public Optional<VoiceProfile> findById(Id voiceProfileId) {
            return Optional.empty();
        }

        @Override
        public List<VoiceProfile> findAll(int limit, int offset) {
            return List.of();
        }

        @Override
        public long count() {
            return 0;
        }

        @Override
        public boolean delete(Id voiceProfileId) {
            return false;
        }
    }


    private static final String CANVAS_ID = "11111111-1111-1111-1111-111111111111";

    private final InMemoryTaskRepository repository = new InMemoryTaskRepository();
    private final RecordingTaskQueue queue = new RecordingTaskQueue();
    private final RecordingTransactionManager transactions = new RecordingTransactionManager();
    private final TaskSubmissionService submissionService = submissionService();

    private TaskSubmissionService submissionService() {
        TaskSubmissionService service = new TaskSubmissionService(repository, queue);
        service.useTransactions(transactions);
        return service;
    }

    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new MediaTaskController(
                    new MediaTaskSubmissionService(submissionService, new EmptyVoiceProfiles())))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void createStoresAQueuedMediaTaskAndAcceptsIt() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/media/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","capability":"image","prompt":"a red fox",
                                 "modelId":"flux-1","options":{"estimatedCost":"1.20","currency":"USD",
                                 "width":1024}}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Location", matchesPattern("/apis/right-hand.tolim.cn/v1/media/tasks/[0-9a-f-]{36}")))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.taskId").value(matchesPattern("[0-9a-f-]{36}")));

        Task saved = repository.saved();
        assertNotNull(saved);
        assertEquals(TaskStatus.PENDING, saved.status());
        assertEquals(0, saved.attemptCount());
        assertEquals(CANVAS_ID, saved.canvasId().value());
        assertEquals(0, saved.canvasVersion());
        assertEquals("a red fox", saved.prompt());
        assertNull(saved.providerId());
        assertEquals("flux-1", saved.modelId());
        assertEquals("media", saved.options().get("kind"));
        assertEquals("image", saved.options().get("capability"));
        assertEquals("1.20", saved.options().get("estimatedCost"));
        assertEquals("USD", saved.options().get("currency"));
        assertEquals(1024, saved.options().get("width"));
        assertEquals(List.of(saved.taskId()), queue.enqueued());
    }

    @Test
    void createKeepsTheRoutingKeysAuthoritativeOverCallerOptions() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/media/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","capability":"video","prompt":"a wave",
                                 "options":{"kind":"agent","capability":"llm","duration":5,
                                 "estimatedCost":"2.00"}}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isAccepted());

        Task saved = repository.saved();
        assertEquals("media", saved.options().get("kind"));
        assertEquals("video", saved.options().get("capability"));
        assertEquals(5, saved.options().get("duration"));
    }

    @Test
    void createAcceptsEmbeddingTasksWithoutAModel() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/media/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","capability":"embedding","prompt":"a paragraph",
                                 "options":{"estimatedCost":"0.00"}}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isAccepted());

        Task saved = repository.saved();
        assertEquals("embedding", saved.options().get("capability"));
        assertNull(saved.modelId());
        assertEquals(Map.of("kind", "media", "capability", "embedding", "estimatedCost", "0.00"),
                saved.options());
    }

    @Test
    void createRoutesAnAsyncRequestToTheProviderHostedMediaKind() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/media/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","capability":"video","prompt":"a wave",
                                 "async":true,"options":{"durationSeconds":5,"estimatedCost":"2.00"}}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isAccepted());

        Task saved = repository.saved();
        assertEquals("media-async", saved.options().get("kind"));
        assertEquals("video", saved.options().get("capability"));
        assertEquals(5, saved.options().get("durationSeconds"));
        assertEquals(List.of(saved.taskId()), queue.enqueued());
    }

    @Test
    void createRejectsAsyncForACapabilityWithoutProviderHostedJobs() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/media/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","capability":"image","prompt":"a wave","async":true,
                                 "options":{"estimatedCost":"1.00"}}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertNull(repository.saved());
        assertEquals(List.of(), queue.enqueued());
    }

    @Test
    void createRejectsAMissingEstimate() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/media/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","capability":"image","prompt":"a red fox"}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TASK_3003"));

        assertNull(repository.saved());
        assertEquals(List.of(), queue.enqueued());
    }

    @Test
    void createRejectsAnUnparsableEstimate() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/media/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","capability":"image","prompt":"a red fox",
                                 "options":{"estimatedCost":{"minor":120,"currency":"USD"}}}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TASK_3003"));

        assertNull(repository.saved());
    }

    @Test
    void createRejectsAConcurrentTaskOnTheSameCanvas() throws Exception {
        repository.save(new Task(Id.generate(), Id.of(CANVAS_ID), 0L, "already running", null, null,
                Map.of("estimatedCost", "1.00"), TaskStatus.RUNNING, null, null, 0, Instant.now()));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/media/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","capability":"image","prompt":"a red fox",
                                 "options":{"estimatedCost":"1.00"}}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1009"));

        assertEquals(List.of(), queue.enqueued());
    }

    @Test
    void createRejectsTheLlmCapability() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/media/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","capability":"llm","prompt":"a chat",
                                 "options":{"estimatedCost":"0.10"}}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertNull(repository.saved());
        assertEquals(List.of(), queue.enqueued());
    }

    @Test
    void createRejectsAnUnknownCapability() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/media/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","capability":"hologram","prompt":"a tone",
                                 "options":{"estimatedCost":"0.10"}}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1002"));

        assertNull(repository.saved());
    }

    @Test
    void createRejectsABlankPrompt() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/media/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","capability":"image","prompt":"  ",
                                 "options":{"estimatedCost":"0.10"}}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertNull(repository.saved());
    }
}
