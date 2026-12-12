package cn.tolim.righthand.task.worker;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskMessage;
import cn.tolim.righthand.domain.task.TaskQueue;
import cn.tolim.righthand.domain.task.TaskReclaimer;
import cn.tolim.righthand.domain.task.TaskRepository;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

// Ported from Toonflow (MIT), apps/server/src/utils/media/tasks.ts (interrupted tasks resume instead of staying stuck)
public final class TaskRecoveryService {

    private final TaskReclaimer reclaimer;
    private final TaskRepository repository;
    private final TaskQueue queue;
    private final TaskProgressPublisher progressPublisher;
    private final Duration minIdle;
    private final int batchSize;

    public TaskRecoveryService(TaskReclaimer reclaimer, TaskRepository repository, TaskQueue queue,
                               TaskProgressPublisher progressPublisher, Duration minIdle, int batchSize) {
        this.reclaimer = Validate.notNull(reclaimer, "reclaimer");
        this.repository = Validate.notNull(repository, "repository");
        this.queue = Validate.notNull(queue, "queue");
        this.progressPublisher = Validate.notNull(progressPublisher, "progressPublisher");
        this.minIdle = Validate.notNull(minIdle, "minIdle");
        Validate.isTrue(!minIdle.isNegative(), CommunalErrorCode.INVALID_ARGUMENT, "minIdle");
        this.batchSize = Validate.range(batchSize, "batchSize", 1, Integer.MAX_VALUE);
    }

    public List<Task> recoverStale() {
        List<Task> resumed = new ArrayList<>();
        for (TaskMessage message : reclaimer.reclaimStale(minIdle, batchSize)) {
            Optional<Task> found = repository.findById(message.taskId());
            if (found.isEmpty()) {
                reclaimer.acknowledge(message);
                continue;
            }
            Task task = found.get();
            if (isTerminal(task.status())) {
                reclaimer.acknowledge(message);
                continue;
            }
            if (task.status() == TaskStatus.RUNNING) {
                // The consumer died mid-run: persist the interrupted transition before the task is queued again.
                task = task.withStatus(TaskStatus.RETRYING);
                repository.save(task);
                progressPublisher.status(task.taskId(), TaskStatus.RETRYING);
            }
            queue.enqueue(task.taskId());
            reclaimer.acknowledge(message);
            resumed.add(task);
        }
        return resumed;
    }

    private static boolean isTerminal(TaskStatus status) {
        return status == TaskStatus.SUCCEEDED || status == TaskStatus.FAILED || status == TaskStatus.CANCELLED;
    }
}
