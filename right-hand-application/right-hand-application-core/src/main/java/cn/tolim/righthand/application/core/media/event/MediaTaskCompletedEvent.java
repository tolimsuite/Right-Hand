package cn.tolim.righthand.application.core.media.event;

import org.springframework.context.ApplicationEvent;

public class MediaTaskCompletedEvent extends ApplicationEvent {

    private final Long taskId;
    private final Long userId;

    public MediaTaskCompletedEvent(Object source, Long taskId, Long userId) {
        super(source);
        this.taskId = taskId;
        this.userId = userId;
    }

    public Long getTaskId() {
        return taskId;
    }

    public Long getUserId() {
        return userId;
    }
}
