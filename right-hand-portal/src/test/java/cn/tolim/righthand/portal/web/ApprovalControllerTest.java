package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.approval.ApprovalRepository;
import cn.tolim.righthand.domain.approval.ApprovalSearchCriteria;
import cn.tolim.righthand.domain.approval.ApprovalStatus;
import cn.tolim.righthand.domain.approval.OperationApproval;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.domain.canvas.ApplyResult;
import cn.tolim.righthand.domain.canvas.CanvasOperationApplier;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.AgentDeltaChannel;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;
import cn.tolim.righthand.task.approval.ApprovalExecutionService;
import cn.tolim.righthand.task.approval.ApprovalService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cn.tolim.righthand.portal.testing.RecordingTransactionManager;

class ApprovalControllerTest {

    private static final String HASH = "d".repeat(64);
    private static final Instant CREATED_AT = Instant.parse("2026-12-12T00:00:00Z");

    private final InMemoryApprovalRepository approvals = new InMemoryApprovalRepository();
    private final InMemoryTaskRepository tasks = new InMemoryTaskRepository();
    private final RecordingApplier applier = new RecordingApplier();
    private final RecordingBilling billing = new RecordingBilling();
    private final RecordingPublisher publisher = new RecordingPublisher();
    private final ApprovalService approvalService = new ApprovalService(tasks, approvals,
            Clock.fixed(CREATED_AT, ZoneOffset.UTC));
    private final ApprovalExecutionService executionService = new ApprovalExecutionService(tasks, approvals, applier,
            billing, publisher);
    private final RecordingTransactionManager transactions = new RecordingTransactionManager();

    {
        executionService.useTransactions(transactions);
    }
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new ApprovalController(approvals, approvalService, executionService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void createStoresAPendingApprovalAndReturns201() throws Exception {
        Task task = runningTask();
        Id operationId = Id.generate();

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals")
                        .contentType(APPLICATION_JSON)
                        .content(createBody(task, operationId)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.taskId").value(task.taskId().value()))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.operationsHash").value(matchesPattern("[0-9a-f]{64}")))
                .andExpect(jsonPath("$.operations.length()").value(1))
                .andExpect(jsonPath("$.operations[0].operationId").value(operationId.value()))
                .andExpect(jsonPath("$.decidedAt").value(nullValue()))
                .andExpect(jsonPath("$.decidedBy").value(nullValue()));

        assertEquals(1, approvals.store.size());
        OperationApproval saved = approvals.store.values().iterator().next();
        assertEquals(ApprovalStatus.PENDING, saved.status());
        assertEquals(task.taskId(), saved.taskId());
        assertEquals(1, saved.operations().size());
        assertEquals(operationId, saved.operations().get(0).operationId());
    }

    @Test
    void createRejectsAnEmptyOperationBatch() throws Exception {
        Task task = runningTask();

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"taskId":"%s","operations":[]}
                                """.formatted(task.taskId().value())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertTrue(approvals.store.isEmpty());
    }

    @Test
    void createRejectsAMissingOperationBatch() throws Exception {
        Task task = runningTask();

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"taskId":"%s"}
                                """.formatted(task.taskId().value())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertTrue(approvals.store.isEmpty());
    }

    @Test
    void createRejectsAnUnknownTask() throws Exception {
        Id taskId = Id.generate();

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals")
                        .contentType(APPLICATION_JSON)
                        .content(createBody(taskId, taskId, Id.generate())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TASK_3000"));

        assertTrue(approvals.store.isEmpty());
    }

    @Test
    void createRejectsATaskThatIsNotRunning() throws Exception {
        Task task = runningTask();
        tasks.save(task.withStatus(TaskStatus.CANCELLED));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals")
                        .contentType(APPLICATION_JSON)
                        .content(createBody(task, Id.generate())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TASK_3005"));

        assertTrue(approvals.store.isEmpty());
    }

    @Test
    void createRejectsASecondPendingApprovalForTheSameTask() throws Exception {
        Task task = runningTask();
        approvals.pending(task.taskId());

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals")
                        .contentType(APPLICATION_JSON)
                        .content(createBody(task, Id.generate())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TASK_3005"));

        assertEquals(1, approvals.store.size());
    }

    @Test
    void createRejectsOperationsThatBelongToAnotherTask() throws Exception {
        Task task = runningTask();

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals")
                        .contentType(APPLICATION_JSON)
                        .content(createBody(task.taskId(), Id.generate(), task.canvasId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertTrue(approvals.store.isEmpty());
    }

    @Test
    void createRejectsOperationsTargetingAnotherCanvas() throws Exception {
        Task task = runningTask();

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals")
                        .contentType(APPLICATION_JSON)
                        .content(createBody(task.taskId(), task.taskId(), Id.generate())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertTrue(approvals.store.isEmpty());
    }

    @Test
    void createRejectsANonUuidTaskId() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"taskId":"not-a-uuid","operations":[{"operationId":"%s"}]}
                                """.formatted(Id.generate().value())))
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
        OperationApproval approval = approvals.pending(task.taskId(), List.of(operation(task.taskId())));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals/{approvalId}/approve", approval.approvalId().value())
                        .principal(principal("reviewer-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.decidedBy").value("reviewer-1"))
                .andExpect(jsonPath("$.decidedAt").isNotEmpty());

        assertEquals(TaskStatus.SUCCEEDED, tasks.findById(task.taskId()).orElseThrow().status());
        assertEquals(List.of(Money.of("0.20", "CNY")), billing.settled);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals/{approvalId}/approve", approval.approvalId().value())
                        .principal(principal("reviewer-2")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TASK_3005"));

        assertEquals("reviewer-1", approvals.store.get(approval.approvalId()).decidedBy());
        assertEquals(1, billing.settled.size());
    }

    @Test
    void approveTakesTheActorFromTheSessionAndIgnoresABodyDecider() throws Exception {
        Task task = runningTask();
        OperationApproval approval = approvals.pending(task.taskId());

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals/{approvalId}/approve", approval.approvalId().value())
                        .principal(principal("reviewer-1"))
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"decidedBy":"attacker"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.decidedBy").value("reviewer-1"));

        assertEquals("reviewer-1", approvals.store.get(approval.approvalId()).decidedBy());
    }

    @Test
    void decisionRequiresAnAuthenticatedActor() throws Exception {
        OperationApproval approval = approvals.pending(Id.generate());

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals/{approvalId}/approve", approval.approvalId().value()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1006"));

        assertEquals(ApprovalStatus.PENDING, approvals.store.get(approval.approvalId()).status());
    }

    @Test
    void rejectFailsTheParkedTaskAndReleasesTheReservation() throws Exception {
        Task task = runningTask();
        OperationApproval approval = approvals.pending(task.taskId());

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals/{approvalId}/reject", approval.approvalId().value())
                        .principal(principal("reviewer-1")))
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
    void decisionConflictsAfterTheApprovalWasCancelled() throws Exception {
        Task task = runningTask();
        OperationApproval approval = approvals.pending(task.taskId());
        approvals.cancelPendingByTask(task.taskId());

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals/{approvalId}/reject", approval.approvalId().value())
                        .principal(principal("reviewer-1")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TASK_3005"));

        assertEquals(ApprovalStatus.CANCELLED, approvals.store.get(approval.approvalId()).status());
        assertEquals(List.of(), billing.released);
    }

    @Test
    void decisionConflictsWhenTheTaskIsNotRunning() throws Exception {
        Task task = runningTask();
        OperationApproval approval = approvals.pending(task.taskId());
        tasks.save(task.withStatus(TaskStatus.CANCELLED));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/approvals/{approvalId}/approve", approval.approvalId().value())
                        .principal(principal("reviewer-1")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TASK_3005"));

        assertEquals(ApprovalStatus.PENDING, approvals.store.get(approval.approvalId()).status());
        assertEquals(List.of(), applier.batches);
    }

    @Test
    void listReturnsAPageFilteredByStatus() throws Exception {
        Id taskId = Id.generate();
        approvals.pendingAt(taskId, CREATED_AT.plusSeconds(1));
        approvals.pendingAt(taskId, CREATED_AT.plusSeconds(2));
        approvals.pendingAt(taskId, CREATED_AT.plusSeconds(3));
        approvals.decidedAt(taskId, CREATED_AT.plusSeconds(4), ApprovalStatus.APPROVED);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/approvals")
                        .param("status", "PENDING")
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].status").value("PENDING"))
                .andExpect(jsonPath("$.items[0].requestedAt").value(CREATED_AT.plusSeconds(3).toString()));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/approvals")
                        .param("status", "pending")
                        .param("page", "1")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.hasNext").value(false))
                .andExpect(jsonPath("$.items.length()").value(1));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/approvals")
                        .param("status", "APPROVED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].status").value("APPROVED"));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/approvals"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4));
    }

    @Test
    void listRejectsAnUnknownStatus() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/approvals").param("status", "DRAFT"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void listRejectsANonNumericPage() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/approvals").param("page", "first"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    private Task runningTask() {
        Task task = new Task(Id.generate(), Id.generate(), 1, "draw a cat", "openai", "gpt-image-1",
                Map.of("estimatedCost", "0.20"), TaskStatus.RUNNING, null, null, 1, CREATED_AT);
        tasks.save(task);
        return task;
    }

    private static String createBody(Task task, Id operationId) {
        return createBody(task.taskId(), task.taskId(), task.canvasId(), operationId);
    }

    private static String createBody(Id taskId, Id operationTaskId, Id canvasId) {
        return createBody(taskId, operationTaskId, canvasId, Id.generate());
    }

    private static String createBody(Id taskId, Id operationTaskId, Id canvasId, Id operationId) {
        return """
                {"taskId":"%s","operations":[{"operationId":"%s","taskId":"%s","type":"element.add",
                "target":{"canvasId":"%s"},"params":{"shape":"rect"},"idempotencyKey":"task-1-op-1",
                "canvasVersion":3}]}
                """.formatted(taskId.value(), operationId.value(), operationTaskId.value(), canvasId.value());
    }

    private static Operation operation(Id taskId) {
        return new Operation(Id.generate(), taskId, "element.add",
                new cn.tolim.righthand.domain.canvas.OperationTarget(Id.generate(), null), Map.of("shape", "rect"),
                null, cn.tolim.righthand.communal.web.MutationId.of("task-1-op-1"), 3);
    }

    private static UsernamePasswordAuthenticationToken principal(String name) {
        return UsernamePasswordAuthenticationToken.authenticated(name, "n/a", List.of());
    }

    private static final class InMemoryApprovalRepository implements ApprovalRepository {

        private final Map<Id, OperationApproval> store = new LinkedHashMap<>();

        OperationApproval pending(Id taskId) {
            return pending(taskId, List.of());
        }

        OperationApproval pending(Id taskId, List<Operation> operations) {
            return pendingAt(taskId, operations, CREATED_AT);
        }

        OperationApproval pendingAt(Id taskId, Instant requestedAt) {
            return pendingAt(taskId, List.of(), requestedAt);
        }

        OperationApproval pendingAt(Id taskId, List<Operation> operations, Instant requestedAt) {
            OperationApproval approval = new OperationApproval(Id.generate(), taskId, HASH, operations,
                    ApprovalStatus.PENDING, requestedAt, null, null);
            store.put(approval.approvalId(), approval);
            return approval;
        }

        OperationApproval decidedAt(Id taskId, Instant decidedAt, ApprovalStatus status) {
            OperationApproval approval = new OperationApproval(Id.generate(), taskId, HASH, List.of(), status,
                    CREATED_AT, decidedAt, "reviewer-1");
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
        public PageResponse<OperationApproval> search(ApprovalSearchCriteria criteria, PageRequest page) {
            List<OperationApproval> matches = store.values().stream()
                    .filter(approval -> criteria.status() == null || approval.status() == criteria.status())
                    .sorted(Comparator.comparing(OperationApproval::requestedAt).reversed()
                            .thenComparing(approval -> approval.approvalId().value(), Comparator.reverseOrder()))
                    .toList();
            List<OperationApproval> items = matches.stream().skip(page.offset()).limit(page.size()).toList();
            return PageResponse.of(items, matches.size(), page);
        }

        @Override
        public int cancelPendingByTask(Id taskId) {
            int cancelled = 0;
            for (OperationApproval approval : List.copyOf(store.values())) {
                if (approval.taskId().equals(taskId) && approval.status() == ApprovalStatus.PENDING) {
                    store.put(approval.approvalId(), new OperationApproval(approval.approvalId(), approval.taskId(),
                            approval.operationsHash(), approval.operations(), ApprovalStatus.CANCELLED,
                            approval.requestedAt(), CREATED_AT.plusSeconds(60), OperationApproval.SYSTEM_DECIDER));
                    cancelled++;
                }
            }
            return cancelled;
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
