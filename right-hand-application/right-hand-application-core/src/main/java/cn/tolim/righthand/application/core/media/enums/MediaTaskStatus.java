package cn.tolim.righthand.application.core.media.enums;

public enum MediaTaskStatus {
    PENDING,
    QUEUED,
    PROCESSING,
    RUNNING,
    WAIT_CALLBACK,
    WAIT_POLL,
    SUCCEEDED,
    FAILED,
    CANCELLED
}
