package com.righthand.provider.core.text;

public interface StreamingTextProviderClient {
    String protocol();

    TextProviderResult stream(TextProviderRequest request, DeltaListener deltaListener);

    default TextProviderResult stream(
            TextProviderRequest request,
            DeltaListener deltaListener,
            StreamCancellationToken cancellationToken) {
        return stream(request, deltaListener);
    }

    default TextProviderResult streamWithRetry(
            TextProviderRequest request,
            DeltaListener deltaListener,
            TextProviderRetryPolicy policy) {
        return streamWithRetry(request, deltaListener, StreamCancellationToken.NONE, policy);
    }

    default TextProviderResult streamWithRetry(
            TextProviderRequest request,
            DeltaListener deltaListener,
            StreamCancellationToken cancellationToken,
            TextProviderRetryPolicy policy) {
        return TextProviderRetrySupport.stream(this, request, deltaListener, cancellationToken, policy);
    }

    @FunctionalInterface
    interface DeltaListener {
        void onDelta(String delta);

        default void onReasoningDelta(String delta) {
        }

        default void onToolCallDelta(TextProviderToolCallDelta delta) {
        }

        default void onUsage(TextProviderUsage usage) {
        }
    }
}
