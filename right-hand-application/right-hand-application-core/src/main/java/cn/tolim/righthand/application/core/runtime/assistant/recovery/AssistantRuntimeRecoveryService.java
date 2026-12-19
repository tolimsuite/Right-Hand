package cn.tolim.righthand.application.core.runtime.assistant.recovery;

public interface AssistantRuntimeRecoveryService {
    int reconcileDueRuns(int limit);

    boolean reconcileDueRun(Long runId);
}
