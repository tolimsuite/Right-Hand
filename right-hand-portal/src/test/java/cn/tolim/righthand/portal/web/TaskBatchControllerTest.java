package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.portal.testing.RecordingTransactionManager;
import cn.tolim.righthand.task.submission.TaskSubmissionService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class TaskBatchControllerTest {

    private static final String CANVAS_A = "11111111-1111-1111-1111-111111111111";
    private static final String CANVAS_B = "22222222-2222-2222-2222-222222222222";
    private static final String UUID_PATTERN = "[0-9a-f-]{36}";

    private final InMemoryTaskRepository repository = new InMemoryTaskRepository();
    private final RecordingTaskQueue queue = new RecordingTaskQueue();
    private final TaskSubmissionService submissionService = new TaskSubmissionService(repository, queue);
    private final RecordingTransactionManager transactions = new RecordingTransactionManager();

    {
        submissionService.useTransactions(transactions);
    }
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new TaskBatchController(submissionService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void createBatchReturnsCreatedWithLocationCountAndPerTaskViews() throws Exception {
        MvcResult result = mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/tasks/batch")
                        .contentType(APPLICATION_JSON)
                        .content(batchBody(CANVAS_A, CANVAS_B)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/apis/right-hand.tolim.cn/v1/tasks"))
                .andExpect(jsonPath("$.count").value(2))
                .andExpect(jsonPath("$.tasks", hasSize(2)))
                .andExpect(jsonPath("$.tasks[0].taskId").value(matchesPattern(UUID_PATTERN)))
                .andExpect(jsonPath("$.tasks[0].status").value("PENDING"))
                .andExpect(jsonPath("$.tasks[1].status").value("PENDING"))
                .andReturn();

        List<Task> saved = repository.savedTasks();
        assertEquals(2, saved.size());
        assertEquals(List.of(CANVAS_A, CANVAS_B), saved.stream().map(task -> task.canvasId().value()).toList());
        assertEquals(List.of("draw", "draw"), saved.stream().map(Task::prompt).toList());
        assertEquals(saved.stream().map(Task::taskId).toList(), queue.enqueued());
        List<String> bodyTaskIds = JsonPath.read(result.getResponse().getContentAsString(), "$.tasks[*].taskId");
        assertEquals(saved.stream().map(task -> task.taskId().value()).toList(), bodyTaskIds);
    }

    @Test
    void createBatchAcceptsTheMaximumBatchSize() throws Exception {
        List<String> canvases = canvasIds(TaskSubmissionService.MAX_BATCH_SIZE);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/tasks/batch")
                        .contentType(APPLICATION_JSON)
                        .content(batchBody(canvases.toArray(String[]::new))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.count").value(TaskSubmissionService.MAX_BATCH_SIZE))
                .andExpect(jsonPath("$.tasks", hasSize(TaskSubmissionService.MAX_BATCH_SIZE)));

        assertEquals(TaskSubmissionService.MAX_BATCH_SIZE, repository.savedTasks().size());
        assertEquals(TaskSubmissionService.MAX_BATCH_SIZE, queue.enqueued().size());
    }

    @Test
    void createBatchRejectsAnEmptyList() throws Exception {
        assertRejectedWithoutCreatingTasks("{\"tasks\":[]}", 400);
    }

    @Test
    void createBatchRejectsMoreThanTheMaximumBatchSize() throws Exception {
        List<String> canvases = canvasIds(TaskSubmissionService.MAX_BATCH_SIZE + 1);

        assertRejectedWithoutCreatingTasks(batchBody(canvases.toArray(String[]::new)), 400);
    }

    @Test
    void createBatchRejectsAMissingTasksField() throws Exception {
        assertRejectedWithoutCreatingTasks("{}", 400);
    }

    @Test
    void createBatchRejectsAnInvalidItem() throws Exception {
        String body = """
                {"tasks":[
                  {"canvasId":"%s","prompt":"draw","canvasVersion":0},
                  {"canvasId":"%s","canvasVersion":0}
                ]}
                """.formatted(CANVAS_A, CANVAS_B);

        assertRejectedWithoutCreatingTasks(body, 400);
    }

    @Test
    void createBatchRejectsANullItem() throws Exception {
        assertRejectedWithoutCreatingTasks("{\"tasks\":[null]}", 400);
    }

    @Test
    void createBatchRejectsACanvasWithAnActiveTask() throws Exception {
        Task active = new Task(Id.generate(), Id.of(CANVAS_B), 1, "draw", null, null, Map.of(), TaskStatus.RUNNING,
                null, null, 1, Instant.parse("2026-12-11T00:00:00Z"));
        repository.save(active);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/tasks/batch")
                        .contentType(APPLICATION_JSON)
                        .content(batchBody(CANVAS_A, CANVAS_B)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1009"))
                .andExpect(jsonPath("$.data").isEmpty());

        assertEquals(List.of(active), repository.savedTasks());
        assertEquals(List.of(), queue.enqueued());
    }

    @Test
    void createBatchRejectsDuplicateCanvases() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/tasks/batch")
                        .contentType(APPLICATION_JSON)
                        .content(batchBody(CANVAS_A, CANVAS_B, CANVAS_A)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1009"))
                .andExpect(jsonPath("$.data").isEmpty());

        assertEquals(List.of(), repository.savedTasks());
        assertEquals(List.of(), queue.enqueued());
    }

    private void assertRejectedWithoutCreatingTasks(String body, int expectedStatus) throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/tasks/batch")
                        .contentType(APPLICATION_JSON)
                        .content(body))
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertEquals(List.of(), repository.savedTasks());
        assertEquals(List.of(), queue.enqueued());
    }

    private static String batchBody(String... canvasIds) {
        return Arrays.stream(canvasIds)
                .map(canvasId -> """
                        {"canvasId":"%s","prompt":"draw","canvasVersion":0}
                        """.formatted(canvasId))
                .collect(Collectors.joining(",", "{\"tasks\":[", "]}"));
    }

    private static List<String> canvasIds(int size) {
        return IntStream.range(0, size)
                .mapToObj(index -> "00000000-0000-0000-0000-%012d".formatted(index + 1))
                .toList();
    }
}
