package cn.tolim.righthand.application.core.media.event;

import org.springframework.context.ApplicationEvent;

/** In-process signal that a media task entered RUNNING at the upstream gateway. */
public class MediaTaskProgressEvent extends ApplicationEvent {
    private final Long taskId;
    private final String status;

    public MediaTaskProgressEvent(Object source, Long taskId, String status) {
        super(source);
        this.taskId = taskId;
        this.status = status;
    }

    public Long getTaskId() {
        return taskId;
    }

    public String getStatus() {
        return status;
    }
}
