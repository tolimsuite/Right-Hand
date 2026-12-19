package cn.tolim.righthand.application.core.rps.queue;

import java.util.List;
import org.springframework.context.ApplicationEvent;

public class BatchPromptTerminalEvent extends ApplicationEvent {
    private final Long taskId;
    private final String taskType;
    private final String status;

    private Long chainChildTaskId;
    private List<Long> chainChildTaskIds;
    private String chainChildTaskType;

    private boolean chainRequested;

    private boolean chainFailed;

    private String chainMessage;

    public BatchPromptTerminalEvent(Object source, Long taskId, String taskType, String status) {
        super(source);
        this.taskId = taskId;
        this.taskType = taskType;
        this.status = status;
    }

    public Long getTaskId() {
        return taskId;
    }

    public String getTaskType() {
        return taskType;
    }

    public String getStatus() {
        return status;
    }

    public Long getChainChildTaskId() {
        return chainChildTaskId;
    }

    public void setChainChildTaskId(Long chainChildTaskId) {
        this.chainChildTaskId = chainChildTaskId;
    }

    public List<Long> getChainChildTaskIds() {
        return chainChildTaskIds;
    }

    public void setChainChildTaskIds(List<Long> chainChildTaskIds) {
        this.chainChildTaskIds = chainChildTaskIds;
    }

    public String getChainChildTaskType() {
        return chainChildTaskType;
    }

    public void setChainChildTaskType(String chainChildTaskType) {
        this.chainChildTaskType = chainChildTaskType;
    }

    public boolean isChainRequested() {
        return chainRequested;
    }

    public void setChainRequested(boolean chainRequested) {
        this.chainRequested = chainRequested;
    }

    public boolean isChainFailed() {
        return chainFailed;
    }

    public void setChainFailed(boolean chainFailed) {
        this.chainFailed = chainFailed;
    }

    public String getChainMessage() {
        return chainMessage;
    }

    public void setChainMessage(String chainMessage) {
        this.chainMessage = chainMessage;
    }
}
