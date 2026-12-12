package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.portal.testing.RecordingTransactionManager;
import cn.tolim.righthand.domain.approval.ApprovalRepository;
import cn.tolim.righthand.domain.approval.ApprovalSearchCriteria;
import cn.tolim.righthand.domain.approval.ApprovalStatus;
import cn.tolim.righthand.domain.approval.OperationApproval;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.AgentDeltaChannel;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskFailure;
import cn.tolim.righthand.task.submission.TaskCancellationService;
import cn.tolim.righthand.task.submission.TaskSubmissionService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class TaskControllerTest {

    private static final String CANVAS_ID = "11111111-1111-1111-1111-111111111111";
    private static final String CREATED_AT = "2026-12-11T00:00:00Z";

    private final InMemoryTaskRepository repository = new InMemoryTaskRepository();
    private final RecordingTaskQueue queue = new RecordingTaskQueue();
    private final InMemoryAgentGateway agent = new InMemoryAgentGateway();
    private final RecordingBilling billing = new RecordingBilling();
    private final RecordingPublisher publisher = new RecordingPublisher();
    private final RecordingApprovalRepository approvals = new RecordingApprovalRepository();
    private final TaskCancellationService cancellationService =
            new TaskCancellationService(repository, agent, billing, publisher, approvals);
    private final TaskSubmissionService submissionService = new TaskSubmissionService(repository, queue);
    private final RecordingTransactionManager transactions = new RecordingTransactionManager();

    {
        cancellationService.useTransactions(transactions);
        submissionService.useTransactions(transactions);
    }
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new TaskController(repository, submissionService, cancellationService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void createStoresAndEnqueuesAPendingTask() throws Exception {
        MvcResult result = mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","prompt":"draw a cat","canvasVersion":3,
                                 "providerId":"openai","modelId":"gpt-image-1","options":{"model":"gpt"}}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern("/apis/right-hand.tolim.cn/v1/tasks/[0-9a-f-]{36}")))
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
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/tasks")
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

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/tasks")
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

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/tasks")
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
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/tasks")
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
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","prompt":"draw"}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void createRejectsABlankProviderId() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"canvasId":"%s","prompt":"draw","canvasVersion":1,"providerId":" "}
                                """.formatted(CANVAS_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void createRejectsMalformedJson() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/tasks")
                        .contentType(APPLICATION_JSON)
                        .content("not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void createRejectsANonUuidCanvasId() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/tasks")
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

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks/{taskId}", task.taskId().value()))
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

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks/{taskId}", task.taskId().value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.failureCode").value("AGENT_FAILED"))
                .andExpect(jsonPath("$.failureMessage").value("Agent run failed"));
    }

    @Test
    void findUnknownTaskReturns404() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks/{taskId}", Id.generate().value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(header().exists(RequestContextFilter.TRACE_ID_HEADER));
    }

    @Test
    void findInvalidTaskIdReturns400() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/tasks/{taskId}", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void cancelReturnsTheCancelledTaskAndReleasesTheReservation() throws Exception {
        Task task = task(TaskStatus.RUNNING, null);
        repository.save(task);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/tasks/{taskId}/cancel", task.taskId().value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskId").value(task.taskId().value()))
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertEquals(TaskStatus.CANCELLED, repository.saved().status());
        assertEquals(List.of(task.taskId()), agent.cancelled);
        assertEquals(List.of(task.taskId()), billing.released);
        assertEquals(List.of(), billing.forfeited);
        assertEquals(List.of(TaskStatus.CANCELLED), publisher.statuses);
    }

    @Test
    void cancelWithForfeitChargesTheReservationInsteadOfReleasingIt() throws Exception {
        Task task = task(TaskStatus.RUNNING, null);
        repository.save(task);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/tasks/{taskId}/cancel", task.taskId().value()).param("forfeit", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertEquals(TaskStatus.CANCELLED, repository.saved().status());
        assertEquals(List.of(task.taskId()), billing.forfeited);
        assertEquals(List.of(), billing.released);
    }

    @Test
    void cancelIsIdempotentForAnAlreadyCancelledTask() throws Exception {
        Task cancelled = task(TaskStatus.CANCELLED, null);
        repository.save(cancelled);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/tasks/{taskId}/cancel", cancelled.taskId().value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertEquals(List.of(), agent.cancelled);
        assertEquals(List.of(), billing.released);
        assertEquals(List.of(), publisher.statuses);
    }

    @Test
    void cancelReturns409ForATerminalTask() throws Exception {
        Task succeeded = task(TaskStatus.SUCCEEDED, null);
        repository.save(succeeded);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/tasks/{taskId}/cancel", succeeded.taskId().value()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TASK_3004"));

        assertEquals(TaskStatus.SUCCEEDED, repository.saved().status());
        assertEquals(List.of(), agent.cancelled);
        assertEquals(List.of(), billing.released);
    }

    @Test
    void cancelUnknownTaskReturns404() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/tasks/{taskId}/cancel", Id.generate().value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TASK_3000"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void cancelRejectsANonUuidTaskId() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/tasks/{taskId}/cancel", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertEquals(List.of(), agent.cancelled);
    }

    private static Task task(TaskStatus status, TaskFailure failure) {
        return new Task(Id.generate(), Id.of(CANVAS_ID), 2, "draw", "openai", "gpt-image-1", Map.of(), status,
                failure, null, 1, Instant.parse(CREATED_AT));
    }

    private static final class RecordingBilling implements BillingGateway {

        private final List<Id> released = new ArrayList<>();
        private final List<Id> forfeited = new ArrayList<>();

        @Override
        public Money balance() {
            throw new AssertionError("balance must not be called");
        }

        @Override
        public void reserve(Id taskId, Money estimatedCost, String requestHash) {
            throw new AssertionError("reserve must not be called");
        }

        @Override
        public void settle(Id taskId, Money actualCost) {
            throw new AssertionError("settle must not be called");
        }

        @Override
        public void release(Id taskId) {
            released.add(taskId);
        }

        @Override
        public void forfeit(Id taskId) {
            forfeited.add(taskId);
        }

        @Override
        public void credit(String reference, Money amount) {
            throw new AssertionError("credit must not be called");
        }
    }

    private static final class RecordingPublisher implements TaskProgressPublisher {

        private final List<TaskStatus> statuses = new ArrayList<>();

        @Override
        public void status(Id taskId, TaskStatus status) {
            statuses.add(status);
        }

        @Override
        public void progress(Id taskId, double percent, String message) {
            throw new AssertionError("progress must not be called");
        }

        @Override
        public void delta(Id taskId, AgentDeltaChannel channel, String delta) {
            throw new AssertionError("delta must not be called");
        }

        @Override
        public void result(Id taskId, List<Operation> operations) {
            throw new AssertionError("result must not be called");
        }

        @Override
        public void error(Id taskId, String code, String message) {
            throw new AssertionError("error must not be called");
        }
    }

    private static final class RecordingApprovalRepository implements ApprovalRepository {

        @Override
        public void save(OperationApproval approval) {
            throw new AssertionError("save must not be called");
        }

        @Override
        public Optional<OperationApproval> findById(Id approvalId) {
            throw new AssertionError("findById must not be called");
        }

        @Override
        public Optional<OperationApproval> findPendingByTask(Id taskId) {
            throw new AssertionError("findPendingByTask must not be called");
        }

        @Override
        public PageResponse<OperationApproval> search(ApprovalSearchCriteria criteria, PageRequest page) {
            throw new AssertionError("search must not be called");
        }

        @Override
        public int cancelPendingByTask(Id taskId) {
            return 0;
        }

        @Override
        public boolean decide(Id approvalId, ApprovalStatus status, String decidedBy) {
            throw new AssertionError("decide must not be called");
        }
    }
}
