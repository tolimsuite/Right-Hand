package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.domain.task.Task;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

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

class MediaTaskControllerTest {

    private static final String CANVAS_ID = "11111111-1111-1111-1111-111111111111";

    private final InMemoryTaskRepository repository = new InMemoryTaskRepository();
    private final RecordingTaskQueue queue = new RecordingTaskQueue();
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new MediaTaskController(repository, queue))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void createStoresAQueuedMediaTaskAndAcceptsIt() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/media/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","capability":"image","prompt":"a red fox",
                                 "modelId":"flux-1","options":{"estimatedCost":{"minor":120,"currency":"USD"}}}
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
        assertEquals(Map.of("minor", 120, "currency", "USD"), saved.options().get("estimatedCost"));
        assertEquals(List.of(saved.taskId()), queue.enqueued());
    }

    @Test
    void createKeepsTheRoutingKeysAuthoritativeOverCallerOptions() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/media/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","capability":"video","prompt":"a wave",
                                 "options":{"kind":"agent","capability":"llm","duration":5}}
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
                                {"canvasId":"%s","capability":"embedding","prompt":"a paragraph"}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isAccepted());

        Task saved = repository.saved();
        assertEquals("embedding", saved.options().get("capability"));
        assertNull(saved.modelId());
        assertEquals(Map.of("kind", "media", "capability", "embedding"), saved.options());
    }

    @Test
    void createRoutesAnAsyncRequestToTheProviderHostedMediaKind() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/media/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","capability":"video","prompt":"a wave",
                                 "async":true,"options":{"durationSeconds":5}}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isAccepted());

        Task saved = repository.saved();
        assertEquals("media-async", saved.options().get("kind"));
        assertEquals("video", saved.options().get("capability"));
        assertEquals(5, saved.options().get("durationSeconds"));
        assertEquals(List.of(saved.taskId()), queue.enqueued());
    }

    @Test
    void createRejectsTheLlmCapability() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/media/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","capability":"llm","prompt":"a chat"}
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
                                {"canvasId":"%s","capability":"audio","prompt":"a tone"}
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
                                {"canvasId":"%s","capability":"image","prompt":"  "}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertNull(repository.saved());
    }
}
