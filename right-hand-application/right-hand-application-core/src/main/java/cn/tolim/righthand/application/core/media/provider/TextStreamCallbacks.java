package cn.tolim.righthand.application.core.media.provider;

public interface TextStreamCallbacks {

    default void onResponseBody(AutoCloseable responseBody) {}

    default void onProtocolFrame(com.fasterxml.jackson.databind.JsonNode frame) {}

    default void onProtocolEndMarker() {}

    default String projectPublicTextPreview(String eventJson) {
        return "";
    }

    default void onPublicTextPreviewDelta(String delta) {}

    default void onProviderReasoningDelta(String content) {}

    void onDelta(String textDelta);

    default void onPublicReasoningSummaryDelta(String summaryDelta) {}

    default void onToolMessage(
            cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest.TextMessageItem message) {}

    void onSseDataLine(String dataLine);

    void onError(String message, Throwable cause);

    default void onFailure(TextProviderFailureEvidence failure) {
        if (failure == null) {
            onError("上游请求失败", null);
            return;
        }
        if (ProviderUsageSupport.hasAnyProviderUsage(failure.usage())) {
            onUsage(failure.usage());
        }
        onError(failure.message(), failure.asException());
    }

    void onComplete();

    default void onUsage(java.util.Map<String, Object> usage) {}
}
