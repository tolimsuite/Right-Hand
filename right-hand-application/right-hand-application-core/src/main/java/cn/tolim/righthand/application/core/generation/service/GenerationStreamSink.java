package cn.tolim.righthand.application.core.generation.service;

public interface GenerationStreamSink {
    void onPrepared(long taskId, Long sessionId, Long messageId);

    void onDelta(String content);

    default void onPublicReasoningSummaryDelta(String content) {}

    void onDone(String fullText);

    void onDetached(long taskId);

    void onFailed(String message);
}
