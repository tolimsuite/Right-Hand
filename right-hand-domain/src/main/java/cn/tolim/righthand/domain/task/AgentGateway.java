package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.id.Id;

public interface AgentGateway {

    AgentRunResult run(Task task, TaskCheckpoint resumeFrom);

    void cancel(Id taskId);
}
