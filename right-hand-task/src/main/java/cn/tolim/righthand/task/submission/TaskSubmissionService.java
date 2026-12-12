package cn.tolim.righthand.task.submission;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskQueue;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.task.worker.TaskRequestHash;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public final class TaskSubmissionService {

    public static final int MAX_BATCH_SIZE = 50;

    private final TaskRepository repository;
    private final TaskQueue queue;
    private TransactionOperations transactions;

    public TaskSubmissionService(TaskRepository repository, TaskQueue queue) {
        this.repository = Validate.notNull(repository, "repository");
        this.queue = Validate.notNull(queue, "queue");
    }

    @Autowired
    public void useTransactions(PlatformTransactionManager transactionManager) {
        this.transactions = new TransactionTemplate(Validate.notNull(transactionManager, "transactionManager"));
    }

    public Task submit(TaskSubmission submission) {
        Validate.notNull(submission, "submission");
        return transactions().execute(status -> {
            PlannedTask planned = plan(submission);
            if (!planned.created()) {
                return planned.task();
            }
            requireNoActiveTask(planned.task().canvasId());
            persist(planned);
            enqueueAfterCommit(List.of(planned.task().taskId()));
            return planned.task();
        });
    }

    public List<Task> submitBatch(List<TaskSubmission> submissions) {
        Validate.notNull(submissions, "submissions");
        Validate.range(submissions.size(), "submissions", 1, MAX_BATCH_SIZE);
        return transactions().execute(status -> {
            requireDistinctCanvases(submissions);
            List<PlannedTask> planned = submissions.stream().map(this::plan).toList();
            requireNoActiveTasks(planned);
            List<Id> created = new ArrayList<>();
            for (PlannedTask entry : planned) {
                if (!entry.created()) {
                    continue;
                }
                persist(entry);
                created.add(entry.task().taskId());
            }
            enqueueAfterCommit(created);
            return planned.stream().map(PlannedTask::task).toList();
        });
    }

    private PlannedTask plan(TaskSubmission submission) {
        Task task = pendingTask(submission);
        String requestHash = TaskRequestHash.of(task);
        // A replayed submission returns the task its request already created instead of preempting billing again.
        Optional<Task> existing = repository.findActiveByRequestHash(task.canvasId(), requestHash);
        return existing.map(found -> new PlannedTask(found, requestHash, false))
                .orElseGet(() -> new PlannedTask(task, requestHash, true));
    }

    private void persist(PlannedTask planned) {
        repository.save(planned.task());
        repository.recordRequestHash(planned.task().taskId(), planned.requestHash());
    }

    private void enqueueAfterCommit(List<Id> taskIds) {
        if (taskIds.isEmpty()) {
            return;
        }
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            // No managed transaction to wait for (direct invocation), so enqueue inline.
            enqueueAll(taskIds);
            return;
        }
        // The queue must never see a task whose transaction rolls back, so every enqueue waits for the commit.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                enqueueAll(taskIds);
            }
        });
    }

    private void enqueueAll(List<Id> taskIds) {
        for (int index = 0; index < taskIds.size(); index++) {
            try {
                queue.enqueue(taskIds.get(index));
            } catch (RuntimeException failure) {
                cancelUnqueued(taskIds.subList(index, taskIds.size()), failure);
                throw failure;
            }
        }
    }

    private void cancelUnqueued(List<Id> taskIds, RuntimeException cause) {
        for (Id taskId : taskIds) {
            try {
                // A committed task without a queue entry would block its canvas forever.
                repository.cancelIfActive(taskId);
            } catch (RuntimeException compensation) {
                cause.addSuppressed(compensation);
            }
        }
    }

    private static Task pendingTask(TaskSubmission submission) {
        return new Task(Id.generate(), submission.canvasId(), submission.canvasVersion(), submission.prompt(),
                submission.providerId(), submission.modelId(), submission.options(), TaskStatus.PENDING, null, null,
                0, Instant.now());
    }

    private void requireNoActiveTask(Id canvasId) {
        requireNoActive(repository.findActiveByCanvas(canvasId));
    }

    private void requireNoActiveTasks(List<PlannedTask> planned) {
        Set<Id> canvases = new LinkedHashSet<>();
        for (PlannedTask entry : planned) {
            if (entry.created()) {
                canvases.add(entry.task().canvasId());
            }
        }
        if (!canvases.isEmpty()) {
            requireNoActive(repository.findActiveByCanvases(canvases));
        }
    }

    private static void requireNoActive(List<Task> active) {
        if (!active.isEmpty()) {
            // Ported from novanova (MIT): one active task per partition, which is the canvas here.
            throw new BizException(CommunalErrorCode.CONFLICT, active.get(0).taskId().value());
        }
    }

    private static void requireDistinctCanvases(List<TaskSubmission> submissions) {
        Set<Id> canvases = new LinkedHashSet<>();
        for (TaskSubmission submission : submissions) {
            if (!canvases.add(submission.canvasId())) {
                throw new BizException(CommunalErrorCode.CONFLICT, submission.canvasId().value());
            }
        }
    }

    private TransactionOperations transactions() {
        if (transactions == null) {
            throw new IllegalStateException("TaskSubmissionService requires a PlatformTransactionManager");
        }
        return transactions;
    }

    private record PlannedTask(Task task, String requestHash, boolean created) {
    }
}
