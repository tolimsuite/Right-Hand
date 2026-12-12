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

class TaskSummaryControllerTest {

    private static final String CANVAS_ID = "11111111-1111-1111-1111-111111111111";
    private static final String OTHER_CANVAS_ID = "22222222-2222-2222-2222-222222222222";

    private final InMemoryTaskRepository repository = new InMemoryTaskRepository();
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new TaskSummaryController(repository))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void countsTasksPerStatusForTheRequestedCanvas() throws Exception {
        repository.save(task(CANVAS_ID, TaskStatus.PENDING));
        repository.save(task(CANVAS_ID, TaskStatus.RUNNING));
        repository.save(task(CANVAS_ID, TaskStatus.RETRYING));
        repository.save(task(CANVAS_ID, TaskStatus.SUCCEEDED));
        repository.save(task(CANVAS_ID, TaskStatus.FAILED));
        repository.save(task(CANVAS_ID, TaskStatus.CANCELLED));
        repository.save(task(OTHER_CANVAS_ID, TaskStatus.RUNNING));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks/summary").param("canvasId", CANVAS_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pending").value(1))
                .andExpect(jsonPath("$.running").value(1))
                .andExpect(jsonPath("$.retrying").value(1))
                .andExpect(jsonPath("$.succeeded").value(1))
                .andExpect(jsonPath("$.failed").value(1))
                .andExpect(jsonPath("$.cancelled").value(1))
                .andExpect(jsonPath("$.total").value(6));
    }

    @Test
    void countsEveryCanvasWhenNoCanvasIsRequested() throws Exception {
        repository.save(task(CANVAS_ID, TaskStatus.SUCCEEDED));
        repository.save(task(OTHER_CANVAS_ID, TaskStatus.FAILED));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.succeeded").value(1))
                .andExpect(jsonPath("$.failed").value(1))
                .andExpect(jsonPath("$.total").value(2));
    }

    @Test
    void returnsZerosForAnIdleCanvas() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks/summary").param("canvasId", CANVAS_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.pending").value(0));
    }

    @Test
    void rejectsANonUuidCanvasId() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks/summary").param("canvasId", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    private static Task task(String canvasId, TaskStatus status) {
        TaskFailure failure = status == TaskStatus.FAILED
                ? new TaskFailure("AGENT_FAILED", "Agent run failed")
                : null;
        return new Task(Id.generate(), Id.of(canvasId), 2, "draw", "openai", "gpt-image-1", Map.of(), status,
                failure, null, 1, Instant.parse("2026-12-11T00:00:00Z"));
    }
}
