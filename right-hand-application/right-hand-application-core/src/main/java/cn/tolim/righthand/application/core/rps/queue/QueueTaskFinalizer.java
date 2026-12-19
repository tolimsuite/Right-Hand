package cn.tolim.righthand.application.core.rps.queue;

public interface QueueTaskFinalizer {
    void onQueueTaskTerminated(Long taskId, String dispatchToken);
}
