package cn.tolim.righthand.application.core.rps.queue;

public class BatchTaskExecutionRejectedException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public BatchTaskExecutionRejectedException() {
        super("任务已停止");
    }
}
