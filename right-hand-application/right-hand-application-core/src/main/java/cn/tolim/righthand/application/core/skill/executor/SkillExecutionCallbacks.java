package cn.tolim.righthand.application.core.skill.executor;

public interface SkillExecutionCallbacks {
    void onTaskPrepared(long taskId);

    default void onProviderReasoningDelta(String content) {}

    default void onDetached(long taskId) {}

    void onPublicReasoningSummaryDelta(String content);

    void onDelta(String content);

    void onDone(String fullText);

    void onFailed(String message);
}
