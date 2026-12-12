package cn.tolim.righthand.task.submission;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskQueue;
import cn.tolim.righthand.domain.task.TaskRepository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class TaskSubmissionService {

    public static final int MAX_BATCH_SIZE = 50;

    private final TaskRepository repository;
    private final TaskQueue queue;

    public TaskSubmissionService(TaskRepository repository, TaskQueue queue) {
        this.repository = Validate.notNull(repository, "repository");
        this.queue = Validate.notNull(queue, "queue");
    }

    public Task submit(TaskSubmission submission) {
        requireNoActiveTask(submission.canvasId());
        Task task = pendingTask(submission);
        try {
            repository.save(task);
            queue.enqueue(task.taskId());
        } catch (RuntimeException failure) {
            // A saved task without a queue entry would block the canvas forever, so it is cancelled instead.
            cancel(task, failure);
            throw failure;
        }
        return task;
    }

    public List<Task> submitBatch(List<TaskSubmission> submissions) {
        Validate.notNull(submissions, "submissions");
        Validate.range(submissions.size(), "submissions", 1, MAX_BATCH_SIZE);
        Set<Id> canvasIds = requireDistinctCanvases(submissions);
        requireNoActiveTasks(canvasIds);
        List<Task> created = new ArrayList<>(submissions.size());
        try {
            for (TaskSubmission submission : submissions) {
                Task task = pendingTask(submission);
                repository.save(task);
                created.add(task);
                queue.enqueue(task.taskId());
            }
        } catch (RuntimeException failure) {
            // A batch is all-or-nothing: the tasks it already created are cancelled before the failure escapes.
            cancelAll(created, failure);
            throw failure;
        }
        return List.copyOf(created);
    }

    private static Task pendingTask(TaskSubmission submission) {
        return new Task(Id.generate(), submission.canvasId(), submission.canvasVersion(), submission.prompt(),
                submission.providerId(), submission.modelId(), submission.options(), TaskStatus.PENDING, null, null,
                0, Instant.now());
    }

    private void cancelAll(List<Task> created, RuntimeException cause) {
        for (int index = created.size() - 1; index >= 0; index--) {
            cancel(created.get(index), cause);
        }
    }

    private void cancel(Task task, RuntimeException cause) {
        try {
            repository.save(task.withStatus(TaskStatus.CANCELLED));
        } catch (RuntimeException compensation) {
            // The original failure stays the reported outcome; the unsuccessful rollback is attached to it.
            cause.addSuppressed(compensation);
        }
    }

    private void requireNoActiveTask(Id canvasId) {
        requireNoActive(repository.findActiveByCanvas(canvasId));
    }

    private void requireNoActiveTasks(Set<Id> canvasIds) {
        requireNoActive(repository.findActiveByCanvases(canvasIds));
    }

    private static void requireNoActive(List<Task> active) {
        if (!active.isEmpty()) {
            // Ported from novanova (MIT): one active task per partition, which is the canvas here.
            throw new BizException(CommunalErrorCode.CONFLICT, active.get(0).taskId().value());
        }
    }

    private static Set<Id> requireDistinctCanvases(List<TaskSubmission> submissions) {
        Set<Id> canvases = new LinkedHashSet<>();
        for (TaskSubmission submission : submissions) {
            if (!canvases.add(submission.canvasId())) {
                throw new BizException(CommunalErrorCode.CONFLICT, submission.canvasId().value());
            }
        }
        return canvases;
    }
}
