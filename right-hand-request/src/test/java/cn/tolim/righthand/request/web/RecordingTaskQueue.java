package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.task.TaskMessage;
import cn.tolim.righthand.domain.task.TaskQueue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

final class RecordingTaskQueue implements TaskQueue {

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

    List<Id> enqueued() {
        return enqueued;
    }
}
