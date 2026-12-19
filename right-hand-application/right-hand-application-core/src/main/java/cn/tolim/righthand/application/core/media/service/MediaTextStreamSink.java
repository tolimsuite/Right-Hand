package cn.tolim.righthand.application.core.media.service;

public interface MediaTextStreamSink {

    void onTaskPrepared(long taskId);

    default void onDetached(long taskId) {}

    void onDelta(String content);

    default void onPublicReasoningSummaryDelta(String content) {}

    default void onProviderReasoningDelta(String content) {}

    default boolean supportsToolMessages() {
        return false;
    }

    default void onToolMessage(
            cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest.TextMessageItem message) {}

    void onDone(String fullText, String truncatedRawSnapshot);

    void onFailed(String userMessage);
}
