package cn.tolim.righthand.application.core.media.provider;

import cn.tolim.righthand.support.i18n.Messages;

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
            onError(Messages.get("error.application_core.media.provider.provider_error_sanitizer.1"), null);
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
