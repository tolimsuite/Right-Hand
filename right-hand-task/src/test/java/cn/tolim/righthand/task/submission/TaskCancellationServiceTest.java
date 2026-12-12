package cn.tolim.righthand.task.submission;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.error.ErrorCode;
import cn.tolim.righthand.communal.error.ErrorCodeDomain;
import cn.tolim.righthand.communal.error.HttpStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.approval.ApprovalRepository;
import cn.tolim.righthand.domain.approval.ApprovalSearchCriteria;
import cn.tolim.righthand.domain.approval.ApprovalStatus;
import cn.tolim.righthand.domain.approval.OperationApproval;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.AgentDeltaChannel;
import cn.tolim.righthand.domain.task.AgentGateway;
import cn.tolim.righthand.domain.task.AgentRunResult;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskCheckpoint;
import cn.tolim.righthand.domain.task.TaskFailure;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.domain.task.TaskSearchCriteria;
import cn.tolim.righthand.domain.task.TaskStatusSummary;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import cn.tolim.righthand.task.error.TaskErrorCode;

class TaskCancellationServiceTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");
    private static final int AGENT_UNAVAILABLE = 5002;
    private static final int AGENT_REQUEST_FAILED = 5003;
    private static final int AGENT_CANCELLATION_REJECTED = 5004;

    private final InMemoryTaskRepository repository = new InMemoryTaskRepository();
    private final RecordingAgentGateway agent = new RecordingAgentGateway();
    private final RecordingBilling billing = new RecordingBilling();
    private final RecordingPublisher publisher = new RecordingPublisher();
    private final RecordingApprovalRepository approvals = new RecordingApprovalRepository();
    private final TaskCancellationService service =
            new TaskCancellationService(repository, agent, billing, publisher, approvals);

    @Test
    void cancelsANonTerminalTaskAndReleasesItsReservation() {
        Id taskId = Id.generate();
        Task running = task(taskId, TaskStatus.RUNNING, 1);
        repository.put(running);

        Task cancelled = service.cancel(taskId);

        assertEquals(TaskStatus.CANCELLED, cancelled.status());
        assertNull(cancelled.failure());
        assertEquals(running.taskId(), cancelled.taskId());
        assertEquals(1, cancelled.attemptCount());
        assertEquals(cancelled, repository.get(taskId));
        assertEquals(List.of(taskId), agent.cancelled);
        assertEquals(List.of(taskId), billing.released);
        assertEquals(List.of(TaskStatus.CANCELLED), publisher.statuses);
    }

    @Test
    void closesPendingApprovalsWhenCancellingATask() {
        Id taskId = Id.generate();
        repository.put(task(taskId, TaskStatus.RUNNING, 1));

        service.cancel(taskId);

        assertEquals(List.of(taskId), approvals.closedTaskIds);
    }

    @Test
    void forfeitsTheReservationWhenCancellationIsCharged() {
        Id taskId = Id.generate();
        repository.put(task(taskId, TaskStatus.RUNNING, 1));

        Task cancelled = service.cancel(taskId, true);

        assertEquals(TaskStatus.CANCELLED, cancelled.status());
        assertEquals(cancelled, repository.get(taskId));
        assertEquals(List.of(taskId), agent.cancelled);
        assertEquals(List.of(taskId), billing.forfeited);
        assertEquals(List.of(), billing.released);
        assertEquals(List.of(TaskStatus.CANCELLED), publisher.statuses);
        assertEquals(List.of(taskId), approvals.closedTaskIds);
    }

    @Test
    void doesNotForfeitAnAlreadyCancelledTask() {
        Id taskId = Id.generate();
        Task cancelled = task(taskId, TaskStatus.CANCELLED, 1);
        repository.put(cancelled);

        assertEquals(cancelled, service.cancel(taskId, true));
        assertEquals(List.of(), billing.forfeited);
        assertEquals(List.of(), billing.released);
        assertEquals(List.of(), agent.cancelled);
    }

    @Test
    void returnsAnAlreadyCancelledTaskWithoutCallingTheAgentAgain() {
        Id taskId = Id.generate();
        Task cancelled = task(taskId, TaskStatus.CANCELLED, 1);
        repository.put(cancelled);

        Task result = service.cancel(taskId);

        assertEquals(cancelled, result);
        assertEquals(List.of(), agent.cancelled);
        assertEquals(List.of(), billing.released);
        assertEquals(List.of(), publisher.statuses);
        assertEquals(List.of(), approvals.closedTaskIds);
    }

    @Test
    void rejectsCancellationOfATerminalTask() {
        for (TaskStatus terminal : List.of(TaskStatus.SUCCEEDED, TaskStatus.FAILED)) {
            Id taskId = Id.generate();
            repository.put(task(taskId, terminal, 1));

            BizException exception = assertThrows(BizException.class, () -> service.cancel(taskId));

            assertEquals(TaskErrorCode.CANCEL_CONFLICT, exception.errorCode());
            assertEquals(List.of(terminal.code()), exception.arguments());
            assertEquals(terminal, repository.get(taskId).status());
        }
        assertEquals(List.of(), agent.cancelled);
        assertEquals(List.of(), billing.released);
        assertEquals(List.of(), publisher.statuses);
    }

    @Test
    void rejectsUnknownTasks() {
        Id taskId = Id.generate();

        BizException exception = assertThrows(BizException.class, () -> service.cancel(taskId));

        assertEquals(TaskErrorCode.TASK_NOT_FOUND, exception.errorCode());
        assertEquals(List.of(taskId.value()), exception.arguments());
        assertEquals(List.of(), agent.cancelled);
    }

    @Test
    void rejectsANullTaskId() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> service.cancel(null)).errorCode());
        assertEquals(List.of(), agent.cancelled);
    }

    @Test
    void completesLocalCancellationWhenTheAgentIsUnreachable() {
        List<Id> taskIds = new ArrayList<>();
        for (int code : List.of(AGENT_UNAVAILABLE, AGENT_REQUEST_FAILED)) {
            Id taskId = Id.generate();
            taskIds.add(taskId);
            repository.put(task(taskId, TaskStatus.RUNNING, 1));
            agent.failure = agentFailure(code);

            assertEquals(TaskStatus.CANCELLED, service.cancel(taskId).status());
        }

        for (Id taskId : taskIds) {
            assertEquals(TaskStatus.CANCELLED, repository.get(taskId).status());
        }
        assertEquals(taskIds, agent.cancelled);
        assertEquals(taskIds, billing.released);
        assertEquals(List.of(TaskStatus.CANCELLED, TaskStatus.CANCELLED), publisher.statuses);
    }

    @Test
    void propagatesAnAgentCancellationConflict() {
        Id taskId = Id.generate();
        repository.put(task(taskId, TaskStatus.RUNNING, 1));
        agent.failure = agentFailure(AGENT_CANCELLATION_REJECTED);

        BizException exception = assertThrows(BizException.class, () -> service.cancel(taskId));

        assertEquals("AGENT_5004", exception.code());
        assertEquals(TaskStatus.RUNNING, repository.get(taskId).status());
        assertEquals(List.of(), billing.released);
        assertEquals(List.of(), publisher.statuses);
        assertEquals(List.of(), approvals.closedTaskIds);
    }

    private static Task task(Id taskId, TaskStatus status, int attemptCount) {
        TaskFailure failure = status == TaskStatus.FAILED
                ? new TaskFailure("AGENT_FAILED", "Agent run failed")
                : null;
        return new Task(taskId, Id.generate(), 1, "draw a cat", "openai", "gpt-image-1", Map.of(), status,
                failure, null, attemptCount, CREATED_AT);
    }

    private static BizException agentFailure(int number) {
        return new BizException(new StubAgentErrorCode(number));
    }

    private record StubAgentErrorCode(int number) implements ErrorCode {

        @Override
        public ErrorCodeDomain domain() {
            return ErrorCodeDomain.AGENT;
        }

        @Override
        public String messageKey() {
            return "agent.stub";
        }

        @Override
        public HttpStatus httpStatus() {
            return HttpStatus.CONFLICT;
        }
    }

    private static final class InMemoryTaskRepository implements TaskRepository {

        private final Map<Id, Task> tasks = new HashMap<>();

        void put(Task task) {
            tasks.put(task.taskId(), task);
        }

        Task get(Id taskId) {
            return tasks.get(taskId);
        }

        @Override
        public Optional<Task> findById(Id taskId) {
            return Optional.ofNullable(tasks.get(taskId));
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
            tasks.put(task.taskId(), task);
        }
    }

    private static final class RecordingAgentGateway implements AgentGateway {

        private final List<Id> cancelled = new ArrayList<>();
        private BizException failure;

        @Override
        public AgentRunResult run(Task task, TaskCheckpoint resumeFrom) {
            throw new AssertionError("run must not be called");
        }

        @Override
        public void cancel(Id taskId) {
            cancelled.add(taskId);
            if (failure != null) {
                throw failure;
            }
        }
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

        private final List<Id> closedTaskIds = new ArrayList<>();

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
            closedTaskIds.add(taskId);
            return 1;
        }

        @Override
        public boolean decide(Id approvalId, ApprovalStatus status, String decidedBy) {
            throw new AssertionError("decide must not be called");
        }
    }
}
