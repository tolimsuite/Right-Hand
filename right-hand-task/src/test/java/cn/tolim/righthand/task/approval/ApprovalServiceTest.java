package cn.tolim.righthand.task.approval;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.approval.ApprovalRepository;
import cn.tolim.righthand.domain.approval.ApprovalSearchCriteria;
import cn.tolim.righthand.domain.approval.ApprovalStatus;
import cn.tolim.righthand.domain.approval.OperationApproval;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationTarget;
import cn.tolim.righthand.domain.identity.PermissionCodes;
import cn.tolim.righthand.domain.notification.NotificationType;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskFailure;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.domain.task.TaskSearchCriteria;
import cn.tolim.righthand.domain.task.TaskStatusSummary;
import cn.tolim.righthand.task.error.TaskErrorCode;
import cn.tolim.righthand.task.worker.ApprovalOperationsHash;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ApprovalServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");

    private final InMemoryTaskRepository tasks = new InMemoryTaskRepository();
    private final InMemoryApprovalRepository approvals = new InMemoryApprovalRepository();
    private final RecordingNotificationPublisher notifications = new RecordingNotificationPublisher();
    private final ApprovalService service = new ApprovalService(tasks, approvals,
            Clock.fixed(NOW, ZoneOffset.UTC), notifications);

    @Test
    void createsAPendingApprovalWithAServerComputedHash() {
        Task task = tasks.task(TaskStatus.RUNNING);
        List<Operation> operations = List.of(operation(task));

        OperationApproval approval = service.create(task.taskId(), operations);

        assertEquals(ApprovalStatus.PENDING, approval.status());
        assertEquals(task.taskId(), approval.taskId());
        assertEquals(NOW, approval.requestedAt());
        assertEquals(ApprovalOperationsHash.of(operations), approval.operationsHash());
        assertEquals(operations, approval.operations());
        assertEquals(approval, approvals.store.get(approval.approvalId()));
    }

    @Test
    void notifiesEveryApprovalAdministratorWhenAnApprovalIsCreated() {
        Task task = tasks.task(TaskStatus.RUNNING);

        OperationApproval approval = service.create(task.taskId(), List.of(operation(task)));

        assertEquals(1, notifications.permissionNotifications.size());
        RecordingNotificationPublisher.PermissionNotification notification =
                notifications.permissionNotifications.get(0);
        assertEquals(PermissionCodes.APPROVAL_ADMIN, notification.permissionCode());
        assertEquals(NotificationType.APPROVAL_REQUESTED, notification.draft().type());
        assertEquals("task", notification.draft().refType());
        assertEquals(approval.taskId().value(), notification.draft().refId());
        assertEquals(List.of(), notifications.broadcasts);
    }

    @Test
    void rejectsAnEmptyOperationBatch() {
        Task task = tasks.task(TaskStatus.RUNNING);

        BizException exception = assertThrows(BizException.class,
                () -> service.create(task.taskId(), List.of()));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        assertEquals(List.of("operations"), exception.arguments());
        assertEquals(0, approvals.store.size());
    }

    @Test
    void rejectsANullOperationBatch() {
        Task task = tasks.task(TaskStatus.RUNNING);

        BizException exception = assertThrows(BizException.class,
                () -> service.create(task.taskId(), null));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        assertEquals(0, approvals.store.size());
    }

    @Test
    void rejectsOperationsOfAnotherTask() {
        Task task = tasks.task(TaskStatus.RUNNING);

        BizException exception = assertThrows(BizException.class,
                () -> service.create(task.taskId(), List.of(operation(Id.generate(), task.canvasId()))));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        assertEquals(0, approvals.store.size());
    }

    @Test
    void rejectsOperationsTargetingAnotherCanvas() {
        Task task = tasks.task(TaskStatus.RUNNING);

        BizException exception = assertThrows(BizException.class,
                () -> service.create(task.taskId(), List.of(operation(task.taskId(), Id.generate()))));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        assertEquals(0, approvals.store.size());
    }

    @Test
    void rejectsAnUnknownTask() {
        Id taskId = Id.generate();

        BizException exception = assertThrows(BizException.class,
                () -> service.create(taskId, List.of(operation(taskId, Id.generate()))));

        assertEquals(TaskErrorCode.TASK_NOT_FOUND, exception.errorCode());
        assertEquals(List.of(taskId.value()), exception.arguments());
        assertEquals(0, approvals.store.size());
    }

    @Test
    void rejectsATaskThatIsNotRunning() {
        for (TaskStatus status : List.of(TaskStatus.PENDING, TaskStatus.RETRYING, TaskStatus.SUCCEEDED,
                TaskStatus.FAILED, TaskStatus.CANCELLED)) {
            Task task = tasks.task(status);

            BizException exception = assertThrows(BizException.class,
                    () -> service.create(task.taskId(), List.of(operation(task))));

            assertEquals(TaskErrorCode.APPROVAL_CONFLICT, exception.errorCode());
            assertEquals(List.of(status.code()), exception.arguments());
        }
        assertEquals(0, approvals.store.size());
    }

    @Test
    void rejectsASecondPendingApprovalForTheSameTask() {
        Task task = tasks.task(TaskStatus.RUNNING);
        OperationApproval pending = approvals.pending(task.taskId());

        BizException exception = assertThrows(BizException.class,
                () -> service.create(task.taskId(), List.of(operation(task))));

        assertEquals(TaskErrorCode.APPROVAL_CONFLICT, exception.errorCode());
        assertEquals(List.of(task.taskId().value()), exception.arguments());
        assertEquals(List.of(pending), List.copyOf(approvals.store.values()));
    }

    @Test
    void rejectsInvalidConstruction() {
        assertThrows(BizException.class, () -> new ApprovalService(null, approvals, Clock.systemUTC()));
        assertThrows(BizException.class, () -> new ApprovalService(tasks, null, Clock.systemUTC()));
        assertThrows(BizException.class, () -> new ApprovalService(tasks, approvals, null));
        assertThrows(BizException.class, () -> new ApprovalService(tasks, approvals, Clock.systemUTC(), null));
    }

    private static Operation operation(Task task) {
        return operation(task.taskId(), task.canvasId());
    }

    private static Operation operation(Id taskId, Id canvasId) {
        return new Operation(Id.generate(), taskId, "element.add", new OperationTarget(canvasId, null),
                Map.of("shape", "rect"), null, MutationId.of("task-1-op-1"), 3);
    }

    private static final class InMemoryTaskRepository implements TaskRepository {

        private final Map<Id, Task> store = new HashMap<>();

        Task task(TaskStatus status) {
            TaskFailure failure = status == TaskStatus.FAILED
                    ? new TaskFailure("AGENT_FAILED", "Agent run failed")
                    : null;
            Task task = new Task(Id.generate(), Id.generate(), 1, "draw a cat", "openai", "gpt-image-1", Map.of(),
                    status, failure, null, 1, NOW);
            store.put(task.taskId(), task);
            return task;
        }

        @Override
        public Optional<Task> findById(Id taskId) {
            return Optional.ofNullable(store.get(taskId));
        }

        @Override
        public List<Task> findActiveByCanvas(Id canvasId) {
            throw new AssertionError("findActiveByCanvas must not be called");
        }

        @Override
        public PageResponse<Task> search(TaskSearchCriteria criteria, PageRequest page) {
            throw new AssertionError("search must not be called");
        }

        @Override
        public TaskStatusSummary summarize(Id canvasId) {
            throw new AssertionError("summarize must not be called");
        }

        @Override
        public void save(Task task) {
            throw new AssertionError("save must not be called");
        }
    }

    private static final class InMemoryApprovalRepository implements ApprovalRepository {

        private final Map<Id, OperationApproval> store = new LinkedHashMap<>();

        OperationApproval pending(Id taskId) {
            OperationApproval approval = new OperationApproval(Id.generate(), taskId, "a".repeat(64), List.of(),
                    ApprovalStatus.PENDING, NOW, null, null);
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
            throw new AssertionError("search must not be called");
        }

        @Override
        public int cancelPendingByTask(Id taskId) {
            throw new AssertionError("cancelPendingByTask must not be called");
        }

        @Override
        public boolean decide(Id approvalId, ApprovalStatus status, String decidedBy) {
            throw new AssertionError("decide must not be called");
        }
    }
}
