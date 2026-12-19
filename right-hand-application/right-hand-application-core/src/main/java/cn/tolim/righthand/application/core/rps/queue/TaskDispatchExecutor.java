package cn.tolim.righthand.application.core.rps.queue;

public interface TaskDispatchExecutor {
    String dispatchMode();

    boolean dispatch(QueuedTaskContext ctx);

    default boolean saturated() {
        return false;
    }
}
