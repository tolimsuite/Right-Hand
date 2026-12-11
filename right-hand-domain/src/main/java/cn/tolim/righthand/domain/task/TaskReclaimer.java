package cn.tolim.righthand.domain.task;

import java.time.Duration;
import java.util.List;

public interface TaskReclaimer {

    List<TaskMessage> reclaimStale(Duration minIdle, int count);

    void acknowledge(TaskMessage message);
}
