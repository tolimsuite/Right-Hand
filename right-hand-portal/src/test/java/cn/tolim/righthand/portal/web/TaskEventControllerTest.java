package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.sse.store.InMemorySseEventStore;
import cn.tolim.righthand.sse.stream.SseBroadcastService;
import cn.tolim.righthand.sse.stream.SseEmitterRegistry;
import cn.tolim.righthand.sse.event.SseEventType;
import cn.tolim.righthand.sse.event.TaskProgressData;
import cn.tolim.righthand.sse.event.TaskResultData;
import cn.tolim.righthand.sse.event.TaskStatusData;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class TaskEventControllerTest {

    private static final String CANVAS_ID = "11111111-1111-1111-1111-111111111111";
    // The store retains 512 events per task, so a cursor gap only exists once the window has evicted.
    private static final int EVENTS_BEYOND_THE_REPLAY_WINDOW = 600;
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private final InMemoryTaskRepository repository = new InMemoryTaskRepository();
    private final InMemorySseEventStore store = new InMemorySseEventStore();
    private final SseEmitterRegistry registry = new SseEmitterRegistry(MAPPER, Duration.ofMinutes(1));
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new TaskEventController(repository,
                    new SseBroadcastService(store, registry)))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void streamStartsWithASnapshotThenReplaysStoredEvents() throws Exception {
        Task task = task(TaskStatus.RUNNING);
        repository.save(task);
        store.append(task.taskId(), SseEventType.TASK_PROGRESS, new TaskProgressData(task.taskId(), 10, "first"));
        store.append(task.taskId(), SseEventType.TASK_PROGRESS, new TaskProgressData(task.taskId(), 20, "second"));

        MvcResult result = mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks/{taskId}/events", task.taskId().value()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertTrue(body.startsWith("event: task.snapshot\ndata: {"), body);
        assertTrue(body.contains("\"status\":\"RUNNING\""), body);
        assertTrue(body.contains("\"percent\":null"), body);
        assertTrue(body.contains("id: 1\nevent: task.progress\ndata: "), body);
        assertTrue(body.contains("id: 2\nevent: task.progress\ndata: "), body);
    }

    @Test
    void streamResumesAfterTheLastEventIdHeader() throws Exception {
        Task task = task(TaskStatus.RUNNING);
        repository.save(task);
        appendTwoProgressEvents(task.taskId());

        MvcResult result = mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks/{taskId}/events", task.taskId().value())
                        .header("Last-Event-ID", "1"))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertFalse(body.contains("id: 1\n"), body);
        assertTrue(body.contains("id: 2\nevent: task.progress\ndata: "), body);
    }

    @Test
    void streamResumesAfterTheLastEventIdQueryParameter() throws Exception {
        Task task = task(TaskStatus.RUNNING);
        repository.save(task);
        appendTwoProgressEvents(task.taskId());

        MvcResult result = mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks/{taskId}/events", task.taskId().value())
                        .param("after", "1"))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertFalse(body.contains("id: 1\n"), body);
        assertTrue(body.contains("id: 2\nevent: task.progress\ndata: "), body);
    }

    @Test
    void streamRejectsAnInvalidLastEventId() throws Exception {
        Task task = task(TaskStatus.RUNNING);
        repository.save(task);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks/{taskId}/events", task.taskId().value())
                        .header("Last-Event-ID", "not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void streamOfAnUnknownTaskReturns404() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks/{taskId}/events", Id.generate().value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    @Test
    void streamReturnsGoneWhenTheCursorFellOutOfTheRetentionWindow() throws Exception {
        Task task = task(TaskStatus.RUNNING);
        repository.save(task);
        appendProgressEvents(task.taskId(), EVENTS_BEYOND_THE_REPLAY_WINDOW);
        long earliestSeq = store.earliestSeq(task.taskId());

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks/{taskId}/events", task.taskId().value())
                        .param("after", String.valueOf(earliestSeq - 2)))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.code").value("SSE_CURSOR_GONE"))
                .andExpect(jsonPath("$.message")
                        .value("Events before sequence " + earliestSeq + " are no longer retained"));
    }

    @Test
    void streamResumesAtTheOldestRetainedEventForACursorAtTheWindowBoundary() throws Exception {
        Task task = task(TaskStatus.RUNNING);
        repository.save(task);
        appendProgressEvents(task.taskId(), EVENTS_BEYOND_THE_REPLAY_WINDOW);
        long earliestSeq = store.earliestSeq(task.taskId());

        MvcResult result = mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks/{taskId}/events", task.taskId().value())
                        .header("Last-Event-ID", String.valueOf(earliestSeq - 1)))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertTrue(body.contains("id: " + earliestSeq + "\nevent: task.progress\ndata: "), body);
        assertFalse(body.contains("id: " + (earliestSeq - 1) + "\n"), body);
    }

    @Test
    void streamWithoutACursorReplaysTheRetainedWindowInsteadOfGone() throws Exception {
        Task task = task(TaskStatus.RUNNING);
        repository.save(task);
        appendProgressEvents(task.taskId(), EVENTS_BEYOND_THE_REPLAY_WINDOW);
        long earliestSeq = store.earliestSeq(task.taskId());

        MvcResult result = mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks/{taskId}/events", task.taskId().value()))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertFalse(body.contains("id: 1\n"), body);
        assertTrue(body.contains("id: " + earliestSeq + "\nevent: task.progress\ndata: "), body);
    }

    @Test
    void streamOfACancelledTaskClosesAfterTheSnapshot() throws Exception {
        Task task = task(TaskStatus.CANCELLED);
        repository.save(task);

        MvcResult result = mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks/{taskId}/events", task.taskId().value()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertTrue(body.startsWith("event: task.snapshot\ndata: {"), body);
        assertTrue(body.contains("\"status\":\"CANCELLED\""), body);
        mockMvc.perform(asyncDispatch(result)).andExpect(status().isOk());
    }

    @Test
    void streamClosesAfterReplayingATerminalStatusEvent() throws Exception {
        Task task = task(TaskStatus.SUCCEEDED);
        repository.save(task);
        store.append(task.taskId(), SseEventType.TASK_RESULT,
                new TaskResultData(task.taskId(), List.of()));
        store.append(task.taskId(), SseEventType.TASK_STATUS,
                new TaskStatusData(task.taskId(), TaskStatus.SUCCEEDED, Instant.parse("2026-12-11T00:00:01Z")));

        MvcResult result = mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks/{taskId}/events", task.taskId().value()))
                .andExpect(status().isOk())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertTrue(body.contains("id: 1\nevent: task.result\ndata: "), body);
        assertTrue(body.contains("id: 2\nevent: task.status\ndata: "), body);
        mockMvc.perform(asyncDispatch(result)).andExpect(status().isOk());
    }

    private void appendTwoProgressEvents(Id taskId) {
        store.append(taskId, SseEventType.TASK_PROGRESS, new TaskProgressData(taskId, 10, "first"));
        store.append(taskId, SseEventType.TASK_PROGRESS, new TaskProgressData(taskId, 20, "second"));
    }

    private void appendProgressEvents(Id taskId, int count) {
        for (int index = 0; index < count; index++) {
            store.append(taskId, SseEventType.TASK_PROGRESS, new TaskProgressData(taskId, 10, "step"));
        }
    }

    private static Task task(TaskStatus status) {
        return new Task(Id.generate(), Id.of(CANVAS_ID), 1, "draw", null, null, Map.of(), status, null, null, 0,
                Instant.parse("2026-12-11T00:00:00Z"));
    }
}
