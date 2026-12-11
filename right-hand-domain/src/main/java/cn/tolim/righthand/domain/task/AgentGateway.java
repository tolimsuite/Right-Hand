package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.id.Id;

public interface AgentGateway {

    AgentRunResult run(Task task, TaskCheckpoint resumeFrom);

    default AgentRunResult runStreaming(Task task, TaskCheckpoint resumeFrom, AgentDeltaListener listener) {
        return run(task, resumeFrom);
    }

    void cancel(Id taskId);
}
