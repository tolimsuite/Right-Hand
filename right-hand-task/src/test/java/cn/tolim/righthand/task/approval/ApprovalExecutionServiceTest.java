package cn.tolim.righthand.task.approval;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.approval.ApprovalRepository;
import cn.tolim.righthand.domain.approval.ApprovalSearchCriteria;
import cn.tolim.righthand.domain.approval.ApprovalStatus;
import cn.tolim.righthand.domain.approval.OperationApproval;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.domain.canvas.ApplyResult;
import cn.tolim.righthand.domain.canvas.CanvasOperationApplier;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationTarget;
import cn.tolim.righthand.domain.canvas.SystemActor;
import cn.tolim.righthand.domain.identity.PermissionCodes;
import cn.tolim.righthand.domain.notification.NotificationType;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.AgentDeltaChannel;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.domain.task.TaskSearchCriteria;
import cn.tolim.righthand.domain.task.TaskStatusSummary;
import cn.tolim.righthand.task.worker.RecordingTransactionManager;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import cn.tolim.righthand.task.error.TaskErrorCode;

class ApprovalExecutionServiceTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-12T00:00:00Z");
    private static final String HASH = "e".repeat(64);

    private final InMemoryTaskRepository tasks = new InMemoryTaskRepository();
    private final InMemoryApprovalRepository approvals = new InMemoryApprovalRepository();
    private final RecordingApplier applier = new RecordingApplier();
    private final RecordingPublisher publisher = new RecordingPublisher();
    private final RecordingBilling billing = new RecordingBilling();
    private final RecordingNotificationPublisher notifications = new RecordingNotificationPublisher();
    private final RecordingTransactionManager transactionManager = new RecordingTransactionManager();
    private final ApprovalExecutionService service = service();

    private ApprovalExecutionService service() {
        ApprovalExecutionService created = new ApprovalExecutionService(tasks, approvals, applier, billing,
                publisher, notifications);
        created.useTransactions(transactionManager);
        return created;
    }

    @Test
    void approveAppliesOperationsSettlesAndPublishes() {
        Operation operation = operation();
        Task task = tasks.runningTask(Map.of("estimatedCost", "0.25"));
        OperationApproval approval = approvals.pending(task.taskId(), List.of(operation));

        OperationApproval decided = service.approve(approval.approvalId(), "reviewer-1");

        assertEquals(ApprovalStatus.APPROVED, decided.status());
        assertEquals("reviewer-1", decided.decidedBy());
        assertEquals(List.of(operation), decided.operations());
        assertEquals(TaskStatus.SUCCEEDED, tasks.get(task.taskId()).status());
        assertEquals(List.of(List.of(operation)), applier.batches);
        assertEquals(List.of(SystemActor.TASK_WORKER), applier.actors);
        assertEquals(List.of(Money.of("0.25", "CNY")), billing.settled);
        assertEquals(List.of(), billing.released);
        assertEquals(List.of(List.of(operation)), publisher.results);
        assertEquals(List.of(TaskStatus.SUCCEEDED), publisher.statuses);
        assertEquals(List.of(), publisher.errors);
        assertEquals(1, transactionManager.committed());
        assertEquals(0, transactionManager.rolledBack());
    }

    @Test
    void approveNotifiesEveryApprovalAdministrator() {
        Task task = tasks.runningTask(Map.of("estimatedCost", "0.25"));
        OperationApproval approval = approvals.pending(task.taskId(), List.of(operation()));

        service.approve(approval.approvalId(), "reviewer-1");

        assertEquals(1, notifications.permissionNotifications.size());
        RecordingNotificationPublisher.PermissionNotification notification =
                notifications.permissionNotifications.get(0);
        assertEquals(PermissionCodes.APPROVAL_ADMIN, notification.permissionCode());
        assertEquals(NotificationType.APPROVAL_DECIDED, notification.draft().type());
        assertEquals("task", notification.draft().refType());
        assertEquals(task.taskId().value(), notification.draft().refId());
        assertTrue(notification.draft().title().contains("approved"));
    }

    @Test
    void rejectNotifiesEveryApprovalAdministrator() {
        Task task = tasks.runningTask(Map.of("estimatedCost", "0.25"));
        OperationApproval approval = approvals.pending(task.taskId(), List.of(operation()));

        service.reject(approval.approvalId(), "reviewer-1");

        assertEquals(1, notifications.permissionNotifications.size());
        RecordingNotificationPublisher.PermissionNotification notification =
                notifications.permissionNotifications.get(0);
        assertEquals(PermissionCodes.APPROVAL_ADMIN, notification.permissionCode());
        assertEquals(NotificationType.APPROVAL_DECIDED, notification.draft().type());
        assertTrue(notification.draft().title().contains("rejected"));
        assertTrue(notification.draft().body().contains("reviewer-1"));
    }

    @Test
    void rejectFailsTheTaskReleasesTheReservationAndPublishesAnError() {
        Task task = tasks.runningTask(Map.of("estimatedCost", "0.25"));
        OperationApproval approval = approvals.pending(task.taskId(), List.of(operation()));

        OperationApproval decided = service.reject(approval.approvalId(), "reviewer-1");

        assertEquals(ApprovalStatus.REJECTED, decided.status());
        assertEquals("reviewer-1", decided.decidedBy());
        Task failed = tasks.get(task.taskId());
        assertEquals(TaskStatus.FAILED, failed.status());
        assertEquals("APPROVAL_REJECTED", failed.failure().code());
        assertEquals("rejected by reviewer-1", failed.failure().message());
        assertEquals(List.of(task.taskId()), billing.released);
        assertEquals(List.of(), billing.settled);
        assertEquals(List.of("APPROVAL_REJECTED:rejected by reviewer-1"), publisher.errors);
        assertEquals(List.of(TaskStatus.FAILED), publisher.statuses);
        assertEquals(List.of(), applier.batches);
        assertEquals(List.of(), publisher.results);
    }

    @Test
    void decideOfAnAlreadyDecidedApprovalConflicts() {
        Task task = tasks.runningTask(Map.of("estimatedCost", "0.25"));
        OperationApproval approval = approvals.pending(task.taskId(), List.of(operation()));
        service.approve(approval.approvalId(), "reviewer-1");

        BizException exception = assertThrows(BizException.class,
                () -> service.approve(approval.approvalId(), "reviewer-2"));

        assertEquals(TaskErrorCode.APPROVAL_CONFLICT, exception.errorCode());
        assertEquals(TaskStatus.SUCCEEDED, tasks.get(task.taskId()).status());
        assertEquals(1, applier.batches.size());
        assertEquals(1, billing.settled.size());
    }

    @Test
    void decideOfACancelledApprovalConflicts() {
        Task task = tasks.runningTask(Map.of("estimatedCost", "0.25"));
        OperationApproval approval = approvals.pending(task.taskId(), List.of(operation()));
        approvals.cancelPendingByTask(task.taskId());

        BizException exception = assertThrows(BizException.class,
                () -> service.approve(approval.approvalId(), "reviewer-1"));

        assertEquals(TaskErrorCode.APPROVAL_CONFLICT, exception.errorCode());
        assertEquals(List.of(ApprovalStatus.CANCELLED.name()), exception.arguments());
        assertEquals(ApprovalStatus.CANCELLED, approvals.get(approval.approvalId()).status());
        assertEquals(OperationApproval.SYSTEM_DECIDER, approvals.get(approval.approvalId()).decidedBy());
        assertEquals(List.of(), applier.batches);
        assertEquals(List.of(), billing.released);
    }

    @Test
    void approveConflictsWhenTheTaskIsNotRunning() {
        Task task = tasks.runningTask(Map.of("estimatedCost", "0.25"));
        tasks.put(task.withStatus(TaskStatus.SUCCEEDED));
        OperationApproval approval = approvals.pending(task.taskId(), List.of(operation()));

        BizException exception = assertThrows(BizException.class,
                () -> service.approve(approval.approvalId(), "reviewer-1"));

        assertEquals(TaskErrorCode.APPROVAL_CONFLICT, exception.errorCode());
        assertEquals(ApprovalStatus.PENDING, approvals.get(approval.approvalId()).status());
        assertEquals(List.of(), applier.batches);
        assertEquals(List.of(), billing.settled);
        assertEquals(List.of(), publisher.results);
    }

    @Test
    void rejectConflictsWhenTheTaskIsNotRunning() {
        Task task = tasks.runningTask(Map.of("estimatedCost", "0.25"));
        tasks.put(task.withStatus(TaskStatus.CANCELLED));
        OperationApproval approval = approvals.pending(task.taskId(), List.of(operation()));

        BizException exception = assertThrows(BizException.class,
                () -> service.reject(approval.approvalId(), "reviewer-1"));

        assertEquals(TaskErrorCode.APPROVAL_CONFLICT, exception.errorCode());
        assertEquals(ApprovalStatus.PENDING, approvals.get(approval.approvalId()).status());
        assertEquals(List.of(), billing.released);
        assertEquals(List.of(), publisher.errors);
    }

    @Test
    void rollsBackTheDecisionWhenTheApprovedOperationsCannotBeApplied() {
        Task task = tasks.runningTask(Map.of("estimatedCost", "0.25"));
        OperationApproval approval = approvals.pending(task.taskId(), List.of(operation()));
        BizException conflict = new BizException(CommunalErrorCode.CONFLICT, task.canvasId().value());
        applier.failure = conflict;

        BizException thrown = assertThrows(BizException.class,
                () -> service.approve(approval.approvalId(), "reviewer-1"));

        assertEquals(conflict, thrown);
        assertEquals(ApprovalStatus.PENDING, approvals.get(approval.approvalId()).status());
        assertEquals(TaskStatus.RUNNING, tasks.get(task.taskId()).status());
        assertEquals(List.of(), billing.released);
        assertEquals(List.of(), billing.settled);
        assertEquals(List.of(), publisher.errors);
        assertEquals(List.of(), publisher.statuses);
        assertEquals(List.of(), publisher.results);
        assertEquals(1, transactionManager.rolledBack());
        assertEquals(0, transactionManager.committed());
    }

    @Test
    void doesNotApplyOperationsWhenACancellationWinsTheDecisionRace() {
        Task task = tasks.runningTask(Map.of("estimatedCost", "0.25"));
        OperationApproval approval = approvals.pending(task.taskId(), List.of(operation()));
        approvals.onDecide = () -> tasks.put(task.withStatus(TaskStatus.CANCELLED));

        BizException exception = assertThrows(BizException.class,
                () -> service.approve(approval.approvalId(), "reviewer-1"));

        assertEquals(TaskErrorCode.APPROVAL_CONFLICT, exception.errorCode());
        assertEquals(TaskStatus.CANCELLED, tasks.get(task.taskId()).status());
        assertEquals(ApprovalStatus.PENDING, approvals.get(approval.approvalId()).status());
        assertEquals(List.of(), applier.batches);
        assertEquals(List.of(), billing.settled);
        assertEquals(List.of(), billing.released);
        assertEquals(List.of(), publisher.statuses);
    }

    @Test
    void unknownApprovalIsNotFound() {
        BizException exception = assertThrows(BizException.class,
                () -> service.approve(Id.generate(), "reviewer-1"));

        assertEquals(CommunalErrorCode.NOT_FOUND, exception.errorCode());
    }

    @Test
    void approvalsWithoutARunningTaskReportTheTaskAsMissing() {
        OperationApproval approval = approvals.pending(Id.generate(), List.of());

        BizException exception = assertThrows(BizException.class,
                () -> service.approve(approval.approvalId(), "reviewer-1"));

        assertEquals(TaskErrorCode.TASK_NOT_FOUND, exception.errorCode());
    }

    @Test
    void blankDeciderIsRejected() {
        Task task = tasks.runningTask(Map.of("estimatedCost", "0.25"));
        OperationApproval approval = approvals.pending(task.taskId(), List.of());

        BizException exception = assertThrows(BizException.class,
                () -> service.approve(approval.approvalId(), " "));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        assertEquals(ApprovalStatus.PENDING, approvals.get(approval.approvalId()).status());
        assertEquals(TaskStatus.RUNNING, tasks.get(task.taskId()).status());
    }

    @Test
    void rejectsInvalidConstruction() {
        assertThrows(BizException.class,
                () -> new ApprovalExecutionService(null, approvals, applier, billing, publisher));
        assertThrows(BizException.class,
                () -> new ApprovalExecutionService(tasks, null, applier, billing, publisher));
        assertThrows(BizException.class,
                () -> new ApprovalExecutionService(tasks, approvals, null, billing, publisher));
        assertThrows(BizException.class,
                () -> new ApprovalExecutionService(tasks, approvals, applier, null, publisher));
        assertThrows(BizException.class,
                () -> new ApprovalExecutionService(tasks, approvals, applier, billing, null));
        assertThrows(BizException.class,
                () -> new ApprovalExecutionService(tasks, approvals, applier, billing, publisher, null));
    }

    private static Operation operation() {
        return new Operation(Id.generate(), Id.generate(), "element.add",
                new OperationTarget(Id.generate(), null), Map.of(), null, MutationId.of("task-1-op-1"), 1);
    }

    private static final class InMemoryTaskRepository implements TaskRepository {

        private final Map<Id, Task> store = new HashMap<>();

        Task runningTask(Map<String, Object> options) {
            Task task = new Task(Id.generate(), Id.generate(), 1, "draw a cat", "openai", "gpt-image-1", options,
                    TaskStatus.RUNNING, null, null, 1, CREATED_AT);
            store.put(task.taskId(), task);
            return task;
        }

        void put(Task task) {
            store.put(task.taskId(), task);
        }

        Task get(Id taskId) {
            return store.get(taskId);
        }

        @Override
        public Optional<Task> findById(Id taskId) {
            return Optional.ofNullable(store.get(taskId));
        }

        @Override
        public List<Task> findActiveByCanvas(Id canvasId) {
            return store.values().stream()
                    .filter(task -> task.canvasId().equals(canvasId))
                    .toList();
        }

        @Override
        public PageResponse<Task> search(TaskSearchCriteria criteria, PageRequest page) {
            List<Task> matches = store.values().stream()
                    .filter(task -> task.canvasId().equals(criteria.canvasId()))
                    .toList();
            return PageResponse.of(matches, matches.size(), page);
        }

        @Override
        public TaskStatusSummary summarize(Id canvasId) {
            throw new AssertionError("summarize must not be called");
        }

        @Override
        public void save(Task task) {
            Map<Id, Task> snapshot = Map.copyOf(store);
            onRollback(this, () -> {
                store.clear();
                store.putAll(snapshot);
            });
            store.put(task.taskId(), task);
        }
    }

    private static final class InMemoryApprovalRepository implements ApprovalRepository {

        private final Map<Id, OperationApproval> store = new LinkedHashMap<>();
        private Runnable onDecide = () -> {
        };

        OperationApproval pending(Id taskId, List<Operation> operations) {
            OperationApproval approval = new OperationApproval(Id.generate(), taskId, HASH, operations,
                    ApprovalStatus.PENDING, CREATED_AT, null, null);
            store.put(approval.approvalId(), approval);
            return approval;
        }

        OperationApproval get(Id approvalId) {
            return store.get(approvalId);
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
            throw new AssertionError("search must not be called");
        }

        @Override
        public int cancelPendingByTask(Id taskId) {
            int cancelled = 0;
            for (OperationApproval approval : List.copyOf(store.values())) {
                if (approval.taskId().equals(taskId) && approval.status() == ApprovalStatus.PENDING) {
                    store.put(approval.approvalId(), new OperationApproval(approval.approvalId(), approval.taskId(),
                            approval.operationsHash(), approval.operations(), ApprovalStatus.CANCELLED,
                            approval.requestedAt(), Instant.now(), OperationApproval.SYSTEM_DECIDER));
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
            onDecide.run();
            Map<Id, OperationApproval> snapshot = Map.copyOf(store);
            onRollback(this, () -> {
                store.clear();
                store.putAll(snapshot);
            });
            store.put(approvalId, new OperationApproval(current.approvalId(), current.taskId(),
                    current.operationsHash(), current.operations(), status, current.requestedAt(), Instant.now(),
                    decidedBy));
            return true;
        }
    }

    private static void onRollback(Object owner, Runnable restore) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()
                || TransactionSynchronizationManager.hasResource(owner)) {
            return;
        }
        TransactionSynchronizationManager.bindResource(owner, Boolean.TRUE);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                TransactionSynchronizationManager.unbindResource(owner);
                if (status == STATUS_ROLLED_BACK) {
                    restore.run();
                }
            }
        });
    }

    private static final class RecordingApplier implements CanvasOperationApplier {

        private final List<List<Operation>> batches = new ArrayList<>();
        private final List<String> actors = new ArrayList<>();
        private RuntimeException failure;

        @Override
        public ApplyResult apply(List<Operation> operations) {
            batches.add(operations);
            if (failure != null) {
                throw failure;
            }
            return new ApplyResult(false, List.of());
        }

        @Override
        public ApplyResult apply(List<Operation> operations, String editor) {
            actors.add(editor);
            return apply(operations);
        }
    }

    private static final class RecordingPublisher implements TaskProgressPublisher {

        private final List<TaskStatus> statuses = new ArrayList<>();
        private final List<List<Operation>> results = new ArrayList<>();
        private final List<String> errors = new ArrayList<>();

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
            results.add(operations);
        }

        @Override
        public void error(Id taskId, String code, String message) {
            errors.add(code + ":" + message);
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
}
