package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.id.Id;

import java.time.Duration;
import java.util.List;

public interface DelayedTaskScheduler {

    void schedule(Id taskId, Duration delay);

    List<Id> pollDue(int limit);

    void clear(Id taskId);
}
