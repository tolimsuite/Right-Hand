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
        return create(submission);
    }

    public List<Task> submitBatch(List<TaskSubmission> submissions) {
        Validate.notNull(submissions, "submissions");
        Validate.range(submissions.size(), "submissions", 1, MAX_BATCH_SIZE);
        Set<Id> canvasIds = requireDistinctCanvases(submissions);
        requireNoActiveTasks(canvasIds);
        List<Task> created = new ArrayList<>(submissions.size());
        for (TaskSubmission submission : submissions) {
            created.add(create(submission));
        }
        return List.copyOf(created);
    }

    private Task create(TaskSubmission submission) {
        Task task = new Task(Id.generate(), submission.canvasId(), submission.canvasVersion(), submission.prompt(),
                submission.providerId(), submission.modelId(), submission.options(), TaskStatus.PENDING, null, null,
                0, Instant.now());
        repository.save(task);
        queue.enqueue(task.taskId());
        return task;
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
