package cn.tolim.righthand.domain.task;

public interface AgentGateway {

    AgentRunResult run(Task task, TaskCheckpoint resumeFrom);
}
