package cn.tolim.righthand.application.core.media.event;

import org.springframework.context.ApplicationEvent;

public class MediaParentReconcileEvent extends ApplicationEvent {

    private final Long parentTaskId;
    private final String taskType;

    public MediaParentReconcileEvent(Object source, Long parentTaskId, String taskType) {
        super(source);
        this.parentTaskId = parentTaskId;
        this.taskType = taskType;
    }

    public Long getParentTaskId() {
        return parentTaskId;
    }

    public String getTaskType() {
        return taskType;
    }
}
