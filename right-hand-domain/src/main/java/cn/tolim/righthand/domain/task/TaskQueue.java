package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.id.Id;

import java.util.Optional;

public interface TaskQueue {

    void enqueue(Id taskId);

    Optional<TaskMessage> poll();

    void acknowledge(TaskMessage message);
}
