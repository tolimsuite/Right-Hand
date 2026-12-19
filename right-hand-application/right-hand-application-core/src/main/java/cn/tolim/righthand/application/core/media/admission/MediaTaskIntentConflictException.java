package cn.tolim.righthand.application.core.media.admission;

public class MediaTaskIntentConflictException extends RuntimeException {
    public MediaTaskIntentConflictException() {
        super("MEDIA_TASK_INTENT_RECONCILIATION_REQUIRED");
    }
}
