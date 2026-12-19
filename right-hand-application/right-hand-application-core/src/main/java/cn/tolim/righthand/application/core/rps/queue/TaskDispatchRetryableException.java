package cn.tolim.righthand.application.core.rps.queue;

public class TaskDispatchRetryableException extends RuntimeException {
    public TaskDispatchRetryableException(String message) {
        super(message);
    }
}
