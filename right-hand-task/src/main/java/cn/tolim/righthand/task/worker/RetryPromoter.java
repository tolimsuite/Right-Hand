package cn.tolim.righthand.task.worker;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.task.DelayedTaskScheduler;
import cn.tolim.righthand.domain.task.TaskQueue;

import java.util.List;

public final class RetryPromoter {

    private final DelayedTaskScheduler scheduler;
    private final TaskQueue queue;

    public RetryPromoter(DelayedTaskScheduler scheduler, TaskQueue queue) {
        this.scheduler = Validate.notNull(scheduler, "scheduler");
        this.queue = Validate.notNull(queue, "queue");
    }

    public List<Id> promote(int limit) {
        List<Id> due = scheduler.pollDue(limit);
        for (Id taskId : due) {
            queue.enqueue(taskId);
        }
        return due;
    }
}
