package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskFailure;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.matchesPattern;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TaskControllerTest {

    private static final String CANVAS_ID = "11111111-1111-1111-1111-111111111111";
    private static final String CREATED_AT = "2026-12-11T00:00:00Z";

    private final InMemoryTaskRepository repository = new InMemoryTaskRepository();
    private final RecordingTaskQueue queue = new RecordingTaskQueue();
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new TaskController(repository, queue))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void createStoresAndEnqueuesAPendingTask() throws Exception {
        MvcResult result = mockMvc.perform(post("/v1/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","prompt":"draw a cat","canvasVersion":3,
                                 "providerId":"openai","modelId":"gpt-image-1","options":{"model":"gpt"}}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern("/v1/tasks/[0-9a-f-]{36}")))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.taskId").value(matchesPattern("[0-9a-f-]{36}")))
                .andReturn();

        Task saved = repository.saved();
        assertNotNull(saved);
        assertEquals(TaskStatus.PENDING, saved.status());
        assertEquals(0, saved.attemptCount());
        assertEquals(CANVAS_ID, saved.canvasId().value());
        assertEquals(3, saved.canvasVersion());
        assertEquals("draw a cat", saved.prompt());
        assertEquals("openai", saved.providerId());
        assertEquals("gpt-image-1", saved.modelId());
        assertEquals(Map.of("model", "gpt"), saved.options());
        assertEquals(List.of(saved.taskId()), queue.enqueued());
        assertNotNull(result.getResponse().getHeader(RequestContextFilter.TRACE_ID_HEADER));
    }

    @Test
    void createWithoutOptionsStoresAnEmptyMapAndAbsentProviderAndModel() throws Exception {
        mockMvc.perform(post("/v1/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","prompt":"draw","canvasVersion":0}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isCreated());

        Task saved = repository.saved();
        assertEquals(Map.of(), saved.options());
        assertNull(saved.providerId());
        assertNull(saved.modelId());
    }

    @Test
    void createRejectsASecondActiveTaskOnTheSameCanvas() throws Exception {
        Task active = task(TaskStatus.RUNNING, null);
        repository.save(active);

        mockMvc.perform(post("/v1/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","prompt":"draw again","canvasVersion":3}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1009"))
                .andExpect(jsonPath("$.data").isEmpty());

        assertEquals(active, repository.saved());
        assertEquals(List.of(), queue.enqueued());
    }

    @Test
    void createSucceedsOnceThePreviousTaskIsTerminal() throws Exception {
        repository.save(task(TaskStatus.SUCCEEDED, null));

        mockMvc.perform(post("/v1/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","prompt":"draw again","canvasVersion":4}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isCreated());

        assertEquals("draw again", repository.saved().prompt());
        assertEquals(List.of(repository.saved().taskId()), queue.enqueued());
    }

    @Test
    void createRejectsAMissingPrompt() throws Exception {
        mockMvc.perform(post("/v1/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","canvasVersion":1}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"))
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void createRejectsAMissingCanvasVersion() throws Exception {
        mockMvc.perform(post("/v1/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","prompt":"draw"}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void createRejectsABlankProviderId() throws Exception {
        mockMvc.perform(post("/v1/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","prompt":"draw","canvasVersion":1,"providerId":" "}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void createRejectsMalformedJson() throws Exception {
        mockMvc.perform(post("/v1/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void createRejectsANonUuidCanvasId() throws Exception {
        mockMvc.perform(post("/v1/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"not-a-uuid","prompt":"draw","canvasVersion":1}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void findReturnsTheTaskView() throws Exception {
        Task task = task(TaskStatus.RUNNING, null);
        repository.save(task);

        mockMvc.perform(get("/v1/tasks/{taskId}", task.taskId().value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskId").value(task.taskId().value()))
                .andExpect(jsonPath("$.canvasId").value(CANVAS_ID))
                .andExpect(jsonPath("$.status").value("RUNNING"))
                .andExpect(jsonPath("$.providerId").value("openai"))
                .andExpect(jsonPath("$.modelId").value("gpt-image-1"))
                .andExpect(jsonPath("$.failureCode").isEmpty())
                .andExpect(jsonPath("$.attemptCount").value(1))
                .andExpect(jsonPath("$.createdAt").value(CREATED_AT));
    }

    @Test
    void findReturnsFailureDetailsOfAFailedTask() throws Exception {
        Task task = task(TaskStatus.FAILED, new TaskFailure("AGENT_FAILED", "Agent run failed"));
        repository.save(task);

        mockMvc.perform(get("/v1/tasks/{taskId}", task.taskId().value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.failureCode").value("AGENT_FAILED"))
                .andExpect(jsonPath("$.failureMessage").value("Agent run failed"));
    }

    @Test
    void findUnknownTaskReturns404() throws Exception {
        mockMvc.perform(get("/v1/tasks/{taskId}", Id.generate().value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(header().exists(RequestContextFilter.TRACE_ID_HEADER));
    }

    @Test
    void findInvalidTaskIdReturns400() throws Exception {
        mockMvc.perform(get("/v1/tasks/{taskId}", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    private static Task task(TaskStatus status, TaskFailure failure) {
        return new Task(Id.generate(), Id.of(CANVAS_ID), 2, "draw", "openai", "gpt-image-1", Map.of(), status,
                failure, null, 1, Instant.parse(CREATED_AT));
    }
}
