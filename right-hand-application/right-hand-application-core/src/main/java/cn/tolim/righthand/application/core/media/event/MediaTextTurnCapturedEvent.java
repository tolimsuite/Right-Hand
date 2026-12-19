package cn.tolim.righthand.application.core.media.event;

public record MediaTextTurnCapturedEvent(
        Long taskId, Long userId, String bizTaskType, Long bizTaskId, String protocol, String turnJson) {
    @Override
    public String toString() {
        return "MediaTextTurnCapturedEvent[taskId=" + taskId + ", body=redacted]";
    }
}
