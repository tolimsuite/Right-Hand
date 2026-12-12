package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.domain.approval.ApprovalRepository;
import cn.tolim.righthand.domain.approval.ApprovalStatus;
import cn.tolim.righthand.domain.approval.OperationApproval;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.domain.canvas.ApplyResult;
import cn.tolim.righthand.domain.canvas.CanvasOperationApplier;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.AgentDeltaChannel;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.task.approval.ApprovalExecutionService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class ApprovalControllerTest {

    private static final String HASH = "d".repeat(64);
    private static final Instant CREATED_AT = Instant.parse("2026-12-12T00:00:00Z");

    private final InMemoryApprovalRepository approvals = new InMemoryApprovalRepository();
    private final InMemoryTaskRepository tasks = new InMemoryTaskRepository();
    private final RecordingApplier applier = new RecordingApplier();
    private final RecordingBilling billing = new RecordingBilling();
    private final RecordingPublisher publisher = new RecordingPublisher();
    private final ApprovalExecutionService executionService = new ApprovalExecutionService(tasks, approvals, applier,
            billing, publisher);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new ApprovalController(approvals, executionService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void createStoresAPendingApprovalAndReturns201() throws Exception {
        Id taskId = Id.generate();

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"taskId":"%s","operationsHash":"%s"}
                                """.formatted(taskId.value(), HASH)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.taskId").value(taskId.value()))
                .andExpect(jsonPath("$.operationsHash").value(HASH))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.decidedAt").doesNotExist())
                .andExpect(jsonPath("$.decidedBy").doesNotExist());

        assertEquals(1, approvals.store.size());
        OperationApproval saved = approvals.store.values().iterator().next();
        assertEquals(ApprovalStatus.PENDING, saved.status());
        assertEquals(taskId, saved.taskId());
        assertEquals(List.of(), saved.operations());
    }

    @Test
    void createRejectsAMalformedOperationsHash() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"taskId":"%s","operationsHash":"short"}
                                """.formatted(Id.generate().value())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertTrue(approvals.store.isEmpty());
    }

    @Test
    void createRejectsANonUuidTaskId() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"taskId":"not-a-uuid","operationsHash":"%s"}
                                """.formatted(HASH)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertTrue(approvals.store.isEmpty());
    }

    @Test
    void findReturnsTheStoredApproval() throws Exception {
        OperationApproval approval = approvals.pending(Id.generate());

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/approvals/{approvalId}", approval.approvalId().value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalId").value(approval.approvalId().value()))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void findReturns404ForAnUnknownApproval() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/approvals/{approvalId}", Id.generate().value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    @Test
    void approveSucceedsTheParkedTaskOnce() throws Exception {
        Task task = runningTask();
        OperationApproval approval = approvals.pending(task.taskId());

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals/{approvalId}/approve", approval.approvalId().value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"decidedBy":"reviewer-1"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.decidedBy").value("reviewer-1"))
                .andExpect(jsonPath("$.decidedAt").isNotEmpty());

        assertEquals(TaskStatus.SUCCEEDED, tasks.findById(task.taskId()).orElseThrow().status());
        assertEquals(List.of(Money.of("0.20", "CNY")), billing.settled);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals/{approvalId}/approve", approval.approvalId().value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"decidedBy":"reviewer-2"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TASK_3005"));

        assertEquals("reviewer-1", approvals.store.get(approval.approvalId()).decidedBy());
        assertEquals(1, billing.settled.size());
    }

    @Test
    void rejectFailsTheParkedTaskAndReleasesTheReservation() throws Exception {
        Task task = runningTask();
        OperationApproval approval = approvals.pending(task.taskId());

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals/{approvalId}/reject", approval.approvalId().value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"decidedBy":"reviewer-1"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.decidedBy").value("reviewer-1"));

        Task failed = tasks.findById(task.taskId()).orElseThrow();
        assertEquals(TaskStatus.FAILED, failed.status());
        assertEquals("APPROVAL_REJECTED", failed.failure().code());
        assertEquals(List.of(task.taskId()), billing.released);
        assertEquals(List.of(), billing.settled);
    }

    @Test
    void decisionRequiresADecider() throws Exception {
        OperationApproval approval = approvals.pending(Id.generate());

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals/{approvalId}/approve", approval.approvalId().value())
                        .contentType(APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertEquals(ApprovalStatus.PENDING, approvals.store.get(approval.approvalId()).status());
    }

    @Test
    void decideOfAnUnknownApprovalReturns404() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals/{approvalId}/approve", Id.generate().value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"decidedBy":"reviewer-1"}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    private Task runningTask() {
        Task task = new Task(Id.generate(), Id.generate(), 1, "draw a cat", "openai", "gpt-image-1",
                Map.of("estimatedCost", "0.20"), TaskStatus.RUNNING, null, null, 1, CREATED_AT);
        tasks.save(task);
        return task;
    }

    private static final class InMemoryApprovalRepository implements ApprovalRepository {

        private final Map<Id, OperationApproval> store = new LinkedHashMap<>();

        OperationApproval pending(Id taskId) {
            OperationApproval approval = new OperationApproval(Id.generate(), taskId, HASH, List.of(),
                    ApprovalStatus.PENDING, CREATED_AT, null, null);
            store.put(approval.approvalId(), approval);
            return approval;
        }

        @Override
        public void save(OperationApproval approval) {
            store.put(approval.approvalId(), approval);
        }

        @Override
        public Optional<OperationApproval> findById(Id approvalId) {
            return Optional.ofNullable(store.get(approvalId));
        }

        @Override
        public Optional<OperationApproval> findPendingByTask(Id taskId) {
            return store.values().stream()
                    .filter(approval -> approval.taskId().equals(taskId)
                            && approval.status() == ApprovalStatus.PENDING)
                    .findFirst();
        }

        @Override
        public boolean decide(Id approvalId, ApprovalStatus status, String decidedBy) {
            OperationApproval current = store.get(approvalId);
            if (current == null || current.status() != ApprovalStatus.PENDING) {
                return false;
            }
            assertNotNull(decidedBy);
            store.put(approvalId, new OperationApproval(current.approvalId(), current.taskId(),
                    current.operationsHash(), current.operations(), status, current.requestedAt(), Instant.now(),
                    decidedBy));
            return true;
        }
    }

    private static final class RecordingApplier implements CanvasOperationApplier {

        private final List<List<Operation>> batches = new ArrayList<>();

        @Override
        public ApplyResult apply(List<Operation> operations) {
            batches.add(operations);
            return new ApplyResult(false, List.of());
        }
    }

    private static final class RecordingBilling implements BillingGateway {

        private final List<Money> settled = new ArrayList<>();
        private final List<Id> released = new ArrayList<>();

        @Override
        public Money balance() {
            return Money.zero("CNY");
        }

        @Override
        public void reserve(Id taskId, Money estimatedCost, String requestHash) {
            throw new AssertionError("reserve must not be called");
        }

        @Override
        public void settle(Id taskId, Money actualCost) {
            settled.add(actualCost);
        }

        @Override
        public void release(Id taskId) {
            released.add(taskId);
        }

        @Override
        public void forfeit(Id taskId) {
            throw new AssertionError("forfeit must not be called");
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
        }

        @Override
        public void error(Id taskId, String code, String message) {
        }
    }
}
