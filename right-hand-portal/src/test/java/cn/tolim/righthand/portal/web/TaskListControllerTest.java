package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskFailure;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class TaskListControllerTest {

    private static final String CANVAS_ID = "11111111-1111-1111-1111-111111111111";
    private static final String OTHER_CANVAS_ID = "22222222-2222-2222-2222-222222222222";

    private final InMemoryTaskRepository repository = new InMemoryTaskRepository();
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new TaskListController(repository))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void listsCanvasTasksNewestFirstWithPageMetadata() throws Exception {
        Task oldest = task(TaskStatus.SUCCEEDED, "2026-12-11T00:00:00Z");
        Task middle = task(TaskStatus.RUNNING, "2026-12-11T01:00:00Z");
        Task newest = task(TaskStatus.RETRYING, "2026-12-11T02:00:00Z");
        repository.save(oldest);
        repository.save(middle);
        repository.save(newest);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks").param("canvasId", CANVAS_ID).param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].taskId").value(newest.taskId().value()))
                .andExpect(jsonPath("$.items[0].status").value("RETRYING"))
                .andExpect(jsonPath("$.items[1].taskId").value(middle.taskId().value()));
    }

    @Test
    void defaultsToTheFirstPageOfTwenty() throws Exception {
        Task task = task(TaskStatus.PENDING, "2026-12-11T00:00:00Z");
        repository.save(task);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks").param("canvasId", CANVAS_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.hasNext").value(false))
                .andExpect(jsonPath("$.items[0].canvasId").value(CANVAS_ID));
    }

    @Test
    void filtersByCommaSeparatedStatuses() throws Exception {
        Task running = task(TaskStatus.RUNNING, "2026-12-11T00:00:00Z");
        Task failed = task(TaskStatus.FAILED, "2026-12-11T01:00:00Z");
        repository.save(running);
        repository.save(failed);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks").param("canvasId", CANVAS_ID).param("status", "RUNNING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].taskId").value(running.taskId().value()));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks").param("canvasId", CANVAS_ID).param("status", "RUNNING,FAILED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.hasNext").value(false))
                .andExpect(jsonPath("$.items[0].taskId").value(failed.taskId().value()))
                .andExpect(jsonPath("$.items[0].failureCode").value("AGENT_FAILED"))
                .andExpect(jsonPath("$.items[1].taskId").value(running.taskId().value()));
    }

    @Test
    void filtersByProviderAndModel() throws Exception {
        Task openai = task(TaskStatus.SUCCEEDED, "2026-12-11T00:00:00Z", "openai", "gpt-image-1");
        Task stability = task(TaskStatus.SUCCEEDED, "2026-12-11T01:00:00Z", "stability", "sdxl");
        repository.save(openai);
        repository.save(stability);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks").param("canvasId", CANVAS_ID).param("providerId", "openai"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].taskId").value(openai.taskId().value()));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks").param("canvasId", CANVAS_ID).param("modelId", "sdxl"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].taskId").value(stability.taskId().value()));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks").param("canvasId", CANVAS_ID).param("providerId", "openai")
                        .param("modelId", "sdxl").param("status", "SUCCEEDED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void rejectsABlankProviderFilter() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks").param("canvasId", CANVAS_ID).param("providerId", " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void listsOnlyTasksOfTheRequestedCanvas() throws Exception {
        repository.save(task(TaskStatus.RUNNING, "2026-12-11T00:00:00Z"));
        repository.save(new Task(Id.generate(), Id.of(OTHER_CANVAS_ID), 2, "draw", "openai", "gpt-image-1",
                Map.of(), TaskStatus.RUNNING, null, null, 1, Instant.parse("2026-12-11T01:00:00Z")));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks").param("canvasId", CANVAS_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].canvasId").value(CANVAS_ID));
    }

    @Test
    void returnsAnEmptyPageForAnIdleCanvas() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks").param("canvasId", CANVAS_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    void rejectsAMissingCanvasId() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void rejectsANonUuidCanvasId() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks").param("canvasId", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void rejectsAnUnknownStatus() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks").param("canvasId", CANVAS_ID).param("status", "PAUSED"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1002"));
    }

    @Test
    void rejectsANonNumericPage() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks").param("canvasId", CANVAS_ID).param("page", "first"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void rejectsANegativePage() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks").param("canvasId", CANVAS_ID).param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void rejectsAnOversizedPageSize() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks").param("canvasId", CANVAS_ID).param("size", "201"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    private static Task task(TaskStatus status, String createdAt) {
        return task(status, createdAt, "openai", "gpt-image-1");
    }

    private static Task task(TaskStatus status, String createdAt, String providerId, String modelId) {
        TaskFailure failure = status == TaskStatus.FAILED
                ? new TaskFailure("AGENT_FAILED", "Agent run failed")
                : null;
        return new Task(Id.generate(), Id.of(CANVAS_ID), 2, "draw", providerId, modelId, Map.of(), status,
                failure, null, 1, Instant.parse(createdAt));
    }
}
