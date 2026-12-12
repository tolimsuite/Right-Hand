package cn.tolim.righthand.task.submission;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskMessage;
import cn.tolim.righthand.domain.task.TaskQueue;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.domain.task.TaskSearchCriteria;
import cn.tolim.righthand.domain.task.TaskStatusSummary;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TaskSubmissionServiceTest {

    private static final String CANVAS_A = "11111111-1111-1111-1111-111111111111";
    private static final String CANVAS_B = "22222222-2222-2222-2222-222222222222";
    private static final String CANVAS_C = "33333333-3333-3333-3333-333333333333";

    private final InMemoryTaskRepository repository = new InMemoryTaskRepository();
    private final RecordingTaskQueue queue = new RecordingTaskQueue();
    private final TaskSubmissionService service = new TaskSubmissionService(repository, queue);

    @Test
    void submitsAPendingTaskAndEnqueuesIt() {
        TaskSubmission submission = new TaskSubmission(Id.of(CANVAS_A), 3, "draw a cat", "openai", "gpt-image-1",
                Map.of("model", "gpt"));

        Task task = service.submit(submission);

        assertEquals(TaskStatus.PENDING, task.status());
        assertEquals(0, task.attemptCount());
        assertNull(task.failure());
        assertEquals(submission.canvasId(), task.canvasId());
        assertEquals(3, task.canvasVersion());
        assertEquals("draw a cat", task.prompt());
        assertEquals("openai", task.providerId());
        assertEquals("gpt-image-1", task.modelId());
        assertEquals(Map.of("model", "gpt"), task.options());
        assertNotNull(task.createdAt());
        assertEquals(List.of(task), repository.all());
        assertEquals(List.of(task.taskId()), queue.enqueued);
    }

    @Test
    void submitsOptionalFieldsAsAbsentWithoutOptions() {
        Task task = service.submit(new TaskSubmission(Id.of(CANVAS_A), 0, "draw", null, null, null));

        assertNull(task.providerId());
        assertNull(task.modelId());
        assertEquals(Map.of(), task.options());
    }

    @Test
    void rejectsASubmissionWhenTheCanvasHasAnActiveTask() {
        Task active = task(Id.of(CANVAS_A), TaskStatus.RUNNING);
        repository.save(active);

        BizException exception = assertThrows(BizException.class,
                () -> service.submit(submission(CANVAS_A)));

        assertEquals(CommunalErrorCode.CONFLICT, exception.errorCode());
        assertEquals(List.of(active.taskId().value()), exception.arguments());
        assertEquals(List.of(active), repository.all());
        assertEquals(List.of(), queue.enqueued);
    }

    @Test
    void submitsABatchCreatingAndEnqueuingTasksInOrder() {
        List<TaskSubmission> submissions = List.of(submission(CANVAS_A), submission(CANVAS_B), submission(CANVAS_C));

        List<Task> created = service.submitBatch(submissions);

        assertEquals(3, created.size());
        assertEquals(List.of(Id.of(CANVAS_A), Id.of(CANVAS_B), Id.of(CANVAS_C)),
                created.stream().map(Task::canvasId).toList());
        assertEquals(created, repository.all());
        assertEquals(created.stream().map(Task::taskId).toList(), queue.enqueued);
        Set<Id> taskIds = created.stream().map(Task::taskId).collect(Collectors.toSet());
        assertEquals(3, taskIds.size());
        created.forEach(task -> assertEquals(TaskStatus.PENDING, task.status()));
    }

    @Test
    void submitsABatchAtTheMaximumSize() {
        List<TaskSubmission> submissions = submissions(TaskSubmissionService.MAX_BATCH_SIZE);

        List<Task> created = service.submitBatch(submissions);

        assertEquals(TaskSubmissionService.MAX_BATCH_SIZE, created.size());
        assertEquals(TaskSubmissionService.MAX_BATCH_SIZE, repository.all().size());
        assertEquals(created.stream().map(Task::taskId).toList(), queue.enqueued);
    }

    @Test
    void rejectsAnEmptyBatch() {
        BizException exception = assertThrows(BizException.class, () -> service.submitBatch(List.of()));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        assertEquals(List.of(), repository.all());
        assertEquals(List.of(), queue.enqueued);
    }

    @Test
    void rejectsABatchAboveTheCap() {
        List<TaskSubmission> submissions = submissions(TaskSubmissionService.MAX_BATCH_SIZE + 1);

        BizException exception = assertThrows(BizException.class, () -> service.submitBatch(submissions));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        assertEquals(List.of(), repository.all());
        assertEquals(List.of(), queue.enqueued);
    }

    @Test
    void rejectsADuplicateCanvasWithoutCreatingTasks() {
        List<TaskSubmission> submissions = List.of(submission(CANVAS_A), submission(CANVAS_B), submission(CANVAS_A));

        BizException exception = assertThrows(BizException.class, () -> service.submitBatch(submissions));

        assertEquals(CommunalErrorCode.CONFLICT, exception.errorCode());
        assertEquals(List.of(CANVAS_A), exception.arguments());
        assertEquals(List.of(), repository.all());
        assertEquals(List.of(), queue.enqueued);
    }

    @Test
    void rejectsABatchWhenAnyCanvasHasAnActiveTaskWithoutCreatingTasks() {
        Task active = task(Id.of(CANVAS_B), TaskStatus.RUNNING);
        repository.save(active);
        List<TaskSubmission> submissions = List.of(submission(CANVAS_A), submission(CANVAS_B));

        BizException exception = assertThrows(BizException.class, () -> service.submitBatch(submissions));

        assertEquals(CommunalErrorCode.CONFLICT, exception.errorCode());
        assertEquals(List.of(active.taskId().value()), exception.arguments());
        assertEquals(List.of(active), repository.all());
        assertEquals(List.of(), queue.enqueued);
        assertEquals(1, repository.activeLookups().size());
    }

    @Test
    void checksTheWholeBatchWithOneActiveTaskLookup() {
        List<TaskSubmission> submissions = List.of(submission(CANVAS_A), submission(CANVAS_B), submission(CANVAS_C));

        service.submitBatch(submissions);

        assertEquals(List.of(List.of(Id.of(CANVAS_A), Id.of(CANVAS_B), Id.of(CANVAS_C))),
                repository.activeLookups());
    }

    @Test
    void cancelsTheTasksCreatedBeforeAnEnqueueFailure() {
        queue.failOnCall(2);
        List<TaskSubmission> submissions = List.of(submission(CANVAS_A), submission(CANVAS_B));

        assertThrows(BizException.class, () -> service.submitBatch(submissions));

        List<Task> saved = repository.all();
        assertEquals(2, saved.size());
        assertEquals(List.of(TaskStatus.CANCELLED, TaskStatus.CANCELLED),
                saved.stream().map(Task::status).toList());
        assertEquals(List.of(saved.get(0).taskId()), queue.enqueued);
    }

    @Test
    void cancelsTheTaskWhenItsOnlyEnqueueFails() {
        queue.failOnCall(1);

        assertThrows(BizException.class, () -> service.submit(submission(CANVAS_A)));

        assertEquals(List.of(TaskStatus.CANCELLED), repository.all().stream().map(Task::status).toList());
        assertEquals(List.of(), queue.enqueued);
    }

    @Test
    void cancelsTheTasksCreatedBeforeASaveFailure() {
        repository.failOnSave(2);
        List<TaskSubmission> submissions = List.of(submission(CANVAS_A), submission(CANVAS_B), submission(CANVAS_C));

        assertThrows(BizException.class, () -> service.submitBatch(submissions));

        List<Task> saved = repository.all();
        assertEquals(1, saved.size());
        assertEquals(TaskStatus.CANCELLED, saved.get(0).status());
        assertEquals(List.of(saved.get(0).taskId()), queue.enqueued);
    }

    private static TaskSubmission submission(String canvasId) {
        return new TaskSubmission(Id.of(canvasId), 1, "draw", "openai", "gpt-image-1", Map.of());
    }

    private static List<TaskSubmission> submissions(int size) {
        List<TaskSubmission> submissions = new ArrayList<>(size);
        for (int index = 0; index < size; index++) {
            submissions.add(submission("00000000-0000-0000-0000-%012d".formatted(index + 1)));
        }
        return submissions;
    }

    private static Task task(Id canvasId, TaskStatus status) {
        return new Task(Id.generate(), canvasId, 1, "draw", "openai", "gpt-image-1", Map.of(), status, null, null,
                1, Instant.parse("2026-12-11T00:00:00Z"));
    }

    private static final class InMemoryTaskRepository implements TaskRepository {

        private final Map<Id, Task> tasks = new LinkedHashMap<>();
        private final List<List<Id>> activeLookups = new ArrayList<>();
        private int saveFailureNumber = -1;
        private int saves;

        List<Task> all() {
            return List.copyOf(tasks.values());
        }

        List<List<Id>> activeLookups() {
            return List.copyOf(activeLookups);
        }

        void failOnSave(int call) {
            saveFailureNumber = call;
        }

        @Override
        public Optional<Task> findById(Id taskId) {
            return Optional.ofNullable(tasks.get(taskId));
        }

        @Override
        public List<Task> findActiveByCanvas(Id canvasId) {
            return tasks.values().stream()
                    .filter(task -> task.canvasId().equals(canvasId))
                    .filter(task -> isActive(task.status()))
                    .toList();
        }

        @Override
        public List<Task> findActiveByCanvases(Collection<Id> canvasIds) {
            List<Id> requested = List.copyOf(canvasIds);
            activeLookups.add(requested);
            return tasks.values().stream()
                    .filter(task -> requested.contains(task.canvasId()))
                    .filter(task -> isActive(task.status()))
                    .sorted(Comparator.comparing(Task::createdAt))
                    .toList();
        }

        private static boolean isActive(TaskStatus status) {
            return status == TaskStatus.PENDING || status == TaskStatus.RUNNING
                    || status == TaskStatus.RETRYING;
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
            saves++;
            if (saves == saveFailureNumber) {
                throw new BizException(CommunalErrorCode.SERVICE_UNAVAILABLE, task.taskId().value());
            }
            tasks.put(task.taskId(), task);
        }
    }

    private static final class RecordingTaskQueue implements TaskQueue {

        private final List<Id> enqueued = new ArrayList<>();
        private int failOnEnqueueNumber = -1;

        void failOnCall(int call) {
            failOnEnqueueNumber = call;
        }

        @Override
        public void enqueue(Id taskId) {
            if (enqueued.size() + 1 == failOnEnqueueNumber) {
                throw new BizException(CommunalErrorCode.SERVICE_UNAVAILABLE, taskId.value());
            }
            enqueued.add(taskId);
        }

        @Override
        public Optional<TaskMessage> poll() {
            throw new AssertionError("poll must not be called");
        }

        @Override
        public void acknowledge(TaskMessage message) {
            throw new AssertionError("acknowledge must not be called");
        }
    }
}
