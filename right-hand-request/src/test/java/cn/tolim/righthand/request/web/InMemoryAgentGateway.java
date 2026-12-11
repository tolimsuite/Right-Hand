package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.task.AgentGateway;
import cn.tolim.righthand.domain.task.AgentRunResult;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskCheckpoint;

import java.util.ArrayList;
import java.util.List;

final class InMemoryAgentGateway implements AgentGateway {

    final List<Id> cancelled = new ArrayList<>();

    @Override
    public AgentRunResult run(Task task, TaskCheckpoint resumeFrom) {
        throw new AssertionError("run must not be called");
    }

    @Override
    public void cancel(Id taskId) {
        cancelled.add(taskId);
    }
}
