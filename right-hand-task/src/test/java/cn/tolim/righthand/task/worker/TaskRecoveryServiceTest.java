package cn.tolim.righthand.task.worker;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.AgentDeltaChannel;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskFailure;
import cn.tolim.righthand.domain.task.TaskMessage;
import cn.tolim.righthand.domain.task.TaskQueue;
import cn.tolim.righthand.domain.task.TaskReclaimer;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.domain.task.TaskSearchCriteria;
import cn.tolim.righthand.domain.task.TaskStatusSummary;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TaskRecoveryServiceTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");
    private static final Duration MIN_IDLE = Duration.ofMinutes(10);

    private final RecordingReclaimer reclaimer = new RecordingReclaimer();
    private final InMemoryTaskRepository repository = new InMemoryTaskRepository();
    private final RecordingQueue queue = new RecordingQueue();
    private final RecordingPublisher publisher = new RecordingPublisher();

    @Test
    void resumesRunningTasksAsRetrying() {
        Id taskId = Id.generate();
        TaskMessage stale = new TaskMessage("1700000000000-0", taskId);
        repository.put(task(taskId, TaskStatus.RUNNING));
        reclaimer.stale.add(stale);
        TaskRecoveryService service = service();

        List<Task> resumed = service.recoverStale();

        assertEquals(List.of(taskId), resumed.stream().map(Task::taskId).toList());
        assertEquals(TaskStatus.RETRYING, resumed.get(0).status());
        assertEquals(TaskStatus.RETRYING, repository.get(taskId).status());
        assertEquals(List.of(TaskStatus.RETRYING), publisher.statuses);
        assertEquals(List.of(taskId), queue.enqueued);
        assertEquals(List.of(stale), reclaimer.acknowledged);
    }

    @Test
    void requeuesPendingTasksWithoutATransition() {
        Id taskId = Id.generate();
        TaskMessage stale = new TaskMessage("1700000000000-1", taskId);
        Task pending = task(taskId, TaskStatus.PENDING);
        repository.put(pending);
        reclaimer.stale.add(stale);

        List<Task> resumed = service().recoverStale();

        assertEquals(List.of(pending), resumed);
        assertEquals(List.of(), repository.saves);
        assertEquals(List.of(), publisher.statuses);
        assertEquals(List.of(taskId), queue.enqueued);
        assertEquals(List.of(stale), reclaimer.acknowledged);
    }

    @Test
    void requeuesRetryingTasksWithoutATransition() {
        Id taskId = Id.generate();
        TaskMessage stale = new TaskMessage("1700000000000-2", taskId);
        repository.put(task(taskId, TaskStatus.RETRYING));
        reclaimer.stale.add(stale);

        TaskRecoveryService service = service();
        service.recoverStale();

        assertEquals(List.of(), repository.saves);
        assertEquals(List.of(), publisher.statuses);
        assertEquals(List.of(taskId), queue.enqueued);
        assertEquals(List.of(stale), reclaimer.acknowledged);
    }

    @Test
    void acknowledgesTerminalTasksWithoutRequeueing() {
        Id succeededId = Id.generate();
        Id failedId = Id.generate();
        Id cancelledId = Id.generate();
        TaskMessage succeeded = new TaskMessage("1700000000000-3", succeededId);
        TaskMessage failed = new TaskMessage("1700000000000-4", failedId);
        TaskMessage cancelled = new TaskMessage("1700000000000-6", cancelledId);
        repository.put(task(succeededId, TaskStatus.SUCCEEDED));
        repository.put(task(failedId, TaskStatus.FAILED));
        repository.put(task(cancelledId, TaskStatus.CANCELLED));
        reclaimer.stale.add(succeeded);
        reclaimer.stale.add(failed);
        reclaimer.stale.add(cancelled);

        List<Task> resumed = service().recoverStale();

        assertEquals(List.of(), resumed);
        assertEquals(List.of(), repository.saves);
        assertEquals(List.of(), queue.enqueued);
        assertEquals(List.of(succeeded, failed, cancelled), reclaimer.acknowledged);
    }

    @Test
    void acknowledgesMessagesForUnknownTasks() {
        TaskMessage stale = new TaskMessage("1700000000000-5", Id.generate());
        reclaimer.stale.add(stale);

        assertTrue(service().recoverStale().isEmpty());
        assertEquals(List.of(stale), reclaimer.acknowledged);
        assertEquals(List.of(), queue.enqueued);
    }

    @Test
    void reclaimsWithTheConfiguredIdleTimeoutAndBatchSize() {
        service().recoverStale();

        assertEquals(MIN_IDLE, reclaimer.lastMinIdle);
        assertEquals(7, reclaimer.lastCount);
    }

    @Test
    void rejectsInvalidConfiguration() {
        assertThrows(BizException.class,
                () -> new TaskRecoveryService(null, repository, queue, publisher, MIN_IDLE, 7));
        assertThrows(BizException.class,
                () -> new TaskRecoveryService(reclaimer, repository, queue, null, MIN_IDLE, 7));
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> new TaskRecoveryService(reclaimer, repository, queue, publisher,
                                Duration.ofSeconds(-1), 7)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> new TaskRecoveryService(reclaimer, repository, queue, publisher, MIN_IDLE, 0))
                        .errorCode());
    }

    private TaskRecoveryService service() {
        return new TaskRecoveryService(reclaimer, repository, queue, publisher, MIN_IDLE, 7);
    }

    private static Task task(Id taskId, TaskStatus status) {
        TaskFailure failure = status == TaskStatus.FAILED
                ? new TaskFailure("AGENT_FAILED", "Agent run failed")
                : null;
        return new Task(taskId, Id.generate(), 1, "draw a cat", "openai", "gpt-image-1", Map.of(), status,
                failure, null, 1, CREATED_AT);
    }

    private static final class RecordingReclaimer implements TaskReclaimer {

        private final List<TaskMessage> stale = new ArrayList<>();
        private final List<TaskMessage> acknowledged = new ArrayList<>();
        private Duration lastMinIdle;
        private int lastCount;

        @Override
        public List<TaskMessage> reclaimStale(Duration minIdle, int count) {
            lastMinIdle = minIdle;
            lastCount = count;
            return List.copyOf(stale);
        }

        @Override
        public void acknowledge(TaskMessage message) {
            acknowledged.add(message);
        }
    }

    private static final class RecordingQueue implements TaskQueue {

        private final List<Id> enqueued = new ArrayList<>();

        @Override
        public void enqueue(Id taskId) {
            enqueued.add(taskId);
        }

        @Override
        public Optional<TaskMessage> poll() {
            return Optional.empty();
        }

        @Override
        public void acknowledge(TaskMessage message) {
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

    private static final class InMemoryTaskRepository implements TaskRepository {

        private final Map<Id, Task> tasks = new HashMap<>();
        private final List<Task> saves = new ArrayList<>();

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
            return tasks.values().stream()
                    .filter(task -> task.canvasId().equals(canvasId))
                    .filter(task -> !isTerminal(task.status()))
                    .toList();
        }

        @Override
        public PageResponse<Task> search(TaskSearchCriteria criteria, PageRequest page) {
            List<Task> matches = tasks.values().stream()
                    .filter(task -> task.canvasId().equals(criteria.canvasId()))
                    .filter(task -> criteria.statuses().isEmpty() || criteria.statuses().contains(task.status()))
                    .toList();
            return PageResponse.of(matches, matches.size(), page);
        }

        @Override
        public TaskStatusSummary summarize(Id canvasId) {
            throw new AssertionError("summarize must not be called");
        }

        @Override
        public void save(Task task) {
            saves.add(task);
            tasks.put(task.taskId(), task);
        }

        private static boolean isTerminal(TaskStatus status) {
            return status == TaskStatus.SUCCEEDED || status == TaskStatus.FAILED;
        }
    }
}
