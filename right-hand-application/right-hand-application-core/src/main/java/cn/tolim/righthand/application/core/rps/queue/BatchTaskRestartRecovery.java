package cn.tolim.righthand.application.core.rps.queue;

public interface BatchTaskRestartRecovery {
    boolean supports(String taskType);

    boolean recover(Long taskId);
}
